package com.zfsn.visiodroidstudio.node

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object NodeRuntimeManager {
    const val DEFAULT_VERSION = "18.20.4-nodejs-mobile"
    const val PREFS_NAME = "VisioDroid_Node_Runtime"
    const val PREF_MANIFEST_URL = "node_runtime_manifest_url"
    const val DEFAULT_MANIFEST_URL = ""
    // 默认走本仓库 Release 镜像（大陆可直连），失败回退 Node.js Mobile 官方 GitHub Release
    const val NODEJS_MOBILE_ANDROID_ZIP_URL = "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/nodejs-mobile-v18.20.4-android.zip"
    const val NODEJS_MOBILE_ANDROID_ZIP_FALLBACK_URL = "https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip"
    // 本仓库 runtime-v1 Release 托管（可自托管替换，见 docs/RUNTIME_HOSTING.md）
    const val VDS_NATIVE_SO_ARM64_V8A_URL = "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-arm64-v8a.zip"
    const val VDS_NATIVE_SO_ARMEABI_V7A_URL = "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-armeabi-v7a.zip"
    const val VDS_NATIVE_SO_X86_64_URL = "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-native-x86_64.zip"
    private val VDS_NATIVE_SHA256 = mapOf(
        "arm64-v8a" to "1039acae15631c5b93cb3d6196995a578b511eaf07a67ee438e6a88e105e0d83",
        "armeabi-v7a" to "d8aad6035481c4841e5a18686da5cc8ccde11bd64e1cf108419003630ab907f8",
        "x86_64" to "3102d05109fc8bb378628f2058c2d8b3449c54c4d9324e2ba6629258f08b33c9"
    )
    val SUPPORTED_ABIS = NodePackagingLayout.supportedAbis
    private val multiStatusCache = RefreshCache<MultiStatus>()
    private val installLock = Any()

    data class Status(val installed: Boolean, val abi: String, val runtimeFile: File, val version: String?, val runtimeKind: String = RUNTIME_KIND_NODEJS_MOBILE)
    data class MultiStatus(val current: Status, val installed: List<Status>, val missingAbis: List<String>)
    data class RuntimePackage(val version: String, val abi: String, val url: String, val sha256: String, val archiveType: String = "zip")
    const val RUNTIME_KIND_NODEJS_MOBILE = "nodejs-mobile"

    fun abi(): String = Build.SUPPORTED_ABIS.firstOrNull { it in SUPPORTED_ABIS } ?: "arm64-v8a"

    fun installRoot(context: Context, abi: String = abi()): File = File(context.filesDir, "runtimes/node/$abi")
    fun libnodeFile(context: Context, abi: String = abi()): File = File(installRoot(context, abi), "bin/$abi/libnode.so")
    fun bundledLibcxxShared(context: Context, abi: String = abi()): File = File(context.filesDir, "runtimes/node-deps/$abi/libc++_shared.so")
    fun standaloneWrapperFile(context: Context, abi: String = abi()): File = File(context.filesDir, "runtimes/node-deps/$abi/libvdsnode.so")
    private fun nativeTripletMarker(context: Context, abi: String): File = File(context.filesDir, "runtimes/node-deps/$abi/triplet.sha256")
    fun runtimeZip(context: Context, abi: String): File = File(context.cacheDir, "node-runtime-$abi.zip")
    fun nativeSoZip(context: Context, abi: String): File = File(context.cacheDir, "vds-native-so-$abi.zip")

    fun normalizePackagingAbis(abis: List<String>): List<String> =
        NodePackagingLayout.normalizeSelectedAbis(abis, abi())

    fun status(context: Context): Status = statusForAbi(context, abi())

    fun statusForAbi(context: Context, abi: String): Status = synchronized(installLock) {
        val libnode = libnodeFile(context, abi)
        val marker = File(installRoot(context, abi), "vds_node_runtime.json")
        val json = runCatching { JSONObject(marker.readText()) }.getOrNull()
        val version = json?.optString("version")
        val runtimeKind = json?.optString("runtimeKind").orEmpty().ifBlank { RUNTIME_KIND_NODEJS_MOBILE }
        val installed = json?.optString("abi") == abi && isInstalledNativeTripletValid(context, abi)
        Status(installed, abi, libnode, version, runtimeKind)
    }

    suspend fun cachedMultiStatus(context: Context, forceRefresh: Boolean = false): MultiStatus =
        withContext(Dispatchers.IO) {
            multiStatusCache.get(forceRefresh) { loadMultiStatus(context) }
        }

    fun invalidateCachedMultiStatus() {
        multiStatusCache.invalidate()
    }

    private fun updateCachedMultiStatus(status: MultiStatus): MultiStatus {
        return multiStatusCache.update(status)
    }

    private fun loadMultiStatus(context: Context): MultiStatus {
        val all = SUPPORTED_ABIS.map { statusForAbi(context, it) }
        return MultiStatus(
            current = status(context),
            installed = all.filter { it.installed },
            missingAbis = all.filterNot { it.installed }.map { it.abi }
        )
    }

    fun distributionSummary(status: MultiStatus): String {
        return when {
            status.installed.isEmpty() -> "未安装 nodejs-mobile runtime，Node.js 预览和打包不可用。"
            status.missingAbis.isEmpty() -> "已安装主流 ABI，打包 APK 可分发到 arm64、armv7 和 x86_64 设备。"
            status.current.installed -> "当前设备可预览和打包；分发兼容性有限，缺失 ABI：${status.missingAbis.joinToString()}。"
            else -> "当前设备 ABI 缺失，编辑器预览不可用；缺失 ABI：${status.missingAbis.joinToString()}。"
        }
    }

    fun requireRuntimeForPackaging(context: Context) {
        val status = loadMultiStatus(context)
        require(status.installed.isNotEmpty()) { "nodejs-mobile runtime 未安装，请先进入编译环境安装。" }
    }

    fun requireRuntimeForPackaging(context: Context, abis: List<String>) {
        val selected = normalizePackagingAbis(abis)
        val missing = selected.filterNot { statusForAbi(context, it).installed }
        require(missing.isEmpty()) { "nodejs-mobile runtime 缺失 ABI：${missing.joinToString()}。请先进入编译环境安装对应 ABI，或取消勾选。" }
    }

    fun installFromManifest(context: Context, manifestUrl: String, progress: (String) -> Unit): Status {
        val runtime = resolveRuntimePackages(manifestUrl).firstOrNull { it.abi == abi() } ?: error("manifest 未提供当前 ABI 的 Node runtime：${abi()}")
        installRuntime(context, runtime, progress)
        return status(context)
    }

    fun installAllFromManifest(context: Context, manifestUrl: String, progress: (String) -> Unit): MultiStatus {
        require(manifestUrl.isNotBlank()) { "请先填写 nodejs-mobile runtime 下载源。支持 manifest JSON、直接 zip/7z 或模板 URL。" }
        val runtimes = resolveRuntimePackages(manifestUrl).filter { it.abi == abi() }
        require(runtimes.isNotEmpty()) { "manifest 未提供当前 ABI 的 Android Node runtime：${abi()}" }
        runtimes.forEach { installRuntime(context, it, progress) }
        return updateCachedMultiStatus(loadMultiStatus(context))
    }

    fun installAll(context: Context, sourceMode: String, customSourceUrl: String, targetAbis: List<String> = listOf(abi()), progress: (String) -> Unit): MultiStatus {
        val selectedAbis = normalizePackagingAbis(targetAbis)
        val errors = mutableListOf<String>()
        customSourceUrl.trim().takeIf { it.isNotBlank() }?.let { sourceUrl ->
            val customResult = runCatching {
                progress("正在使用自定义 Node.js runtime 下载源：$sourceUrl")
                installPackages(context, runtimePackagesFromSource(sourceUrl).filter { it.abi in selectedAbis }, selectedAbis, progress)
            }
            customResult.getOrNull()?.let { return it }
            errors += "自定义源: ${customResult.exceptionOrNull()?.message ?: "连接失败"}"
        }
        val builtInResult = runCatching {
            progress("正在使用内置 Node.js runtime 源")
            installPackages(context, builtInRuntimePackages(sourceMode, selectedAbis), selectedAbis, progress)
        }
        builtInResult.getOrNull()?.let { return it }
        errors += "内置源: ${builtInResult.exceptionOrNull()?.message ?: "连接失败"}"
        val fallbackResult = runCatching {
            progress("内置源不可用，正在切换官方 GitHub 备用源")
            installPackages(context, builtInFallbackRuntimePackages(selectedAbis), selectedAbis, progress)
        }
        fallbackResult.getOrNull()?.let { return it }
        errors += "官方备用源: ${fallbackResult.exceptionOrNull()?.message ?: "连接失败"}"
        error("Node.js runtime 下载源全部失败：${errors.joinToString("；")}")
    }

    internal fun runtimePackagesFromSource(sourceUrl: String): List<RuntimePackage> {
        val url = sourceUrl.trim()
        require(url.isNotBlank()) { "请填写 Node.js runtime 下载源地址。" }
        return if (url.endsWith(".json", ignoreCase = true)) {
            resolveRuntimePackages(url)
        } else if (isDirectArchiveUrl(url)) {
            runtimePackagesFromDirectArchive(url, SUPPORTED_ABIS)
        } else if (url.contains("{abi}") || url.contains("{arch}")) {
            runtimePackagesFromTemplateUrl(url, SUPPORTED_ABIS)
        } else {
            error("nodejs-mobile runtime 下载源需为 manifest JSON、直接 zip/7z，或包含 {arch}/{abi} 的模板地址。")
        }
    }

    internal fun runtimePackagesFromTemplateUrl(templateUrl: String, targetAbis: List<String>): List<RuntimePackage> {
        val template = templateUrl.trim()
        require(template.startsWith("http://", ignoreCase = true) || template.startsWith("https://", ignoreCase = true)) { "Node.js runtime 下载源必须是 http 或 https 地址。" }
        return targetAbis.filter { it in SUPPORTED_ABIS }.distinct().map { targetAbi ->
            val arch = when (targetAbi) {
                "arm64-v8a" -> "arm64"
                "armeabi-v7a" -> "arm"
                else -> targetAbi
            }
            val url = template.replace("{abi}", targetAbi).replace("{arch}", arch)
            RuntimePackage(
                version = "custom",
                abi = targetAbi,
                url = url,
                sha256 = "",
                archiveType = if (url.endsWith(".7z", true)) "7z" else "zip"
            )
        }
    }

    private fun builtInRuntimePackages(sourceMode: String, targetAbis: List<String> = listOf(abi())): List<RuntimePackage> {
        return runtimePackagesFromDirectArchive(NODEJS_MOBILE_ANDROID_ZIP_URL, targetAbis)
    }

    private fun builtInFallbackRuntimePackages(targetAbis: List<String> = listOf(abi())): List<RuntimePackage> {
        return runtimePackagesFromDirectArchive(NODEJS_MOBILE_ANDROID_ZIP_FALLBACK_URL, targetAbis)
    }

    private fun isDirectArchiveUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#')
        return clean.endsWith(".zip", true) || clean.endsWith(".7z", true)
    }

    private fun archiveTypeFromUrl(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        return if (clean.endsWith(".7z", true)) "7z" else "zip"
    }

    private fun runtimePackagesFromDirectArchive(url: String, targetAbis: List<String>): List<RuntimePackage> {
        require(url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) { "Node.js runtime 下载源必须是 http 或 https 地址。" }
        return targetAbis.filter { it in SUPPORTED_ABIS }.distinct().map { targetAbi ->
            RuntimePackage(
                version = DEFAULT_VERSION,
                abi = targetAbi,
                url = url,
                sha256 = "",
                archiveType = archiveTypeFromUrl(url)
            )
        }
    }

    private fun installPackages(context: Context, runtimes: List<RuntimePackage>, targetAbis: List<String>, progress: (String) -> Unit): MultiStatus {
        val selectedAbis = normalizePackagingAbis(targetAbis)
        val selected = selectedAbis.map { abi ->
            runtimes.firstOrNull { it.abi == abi } ?: error("Node.js runtime 源未提供 ABI：$abi")
        }
        selected.forEach { installRuntime(context, it, progress) }
        return updateCachedMultiStatus(loadMultiStatus(context))
    }

    private fun installRuntime(context: Context, runtime: RuntimePackage, progress: (String) -> Unit) = synchronized(installLock) {
        progress("正在下载 Node.js runtime：${runtime.version} / ${runtime.abi}")
        val zip = runtimeZip(context, runtime.abi)
        download(runtime.url, zip)
        if (runtime.sha256.isNotBlank()) {
            val actual = sha256(zip)
            require(actual.equals(runtime.sha256, ignoreCase = true)) { "Node runtime SHA-256 校验失败：$actual" }
        }
        progress("正在解包 Node.js runtime")
        val root = installRoot(context, runtime.abi)
        val stagingRoot = File(root.parentFile, ".${root.name}.${System.nanoTime()}.install")
        try {
            unpackRuntime(zip, stagingRoot, runtime.archiveType)
            val stagedLibnode = File(stagingRoot, "bin/${runtime.abi}/libnode.so")
            val mobileCore = findNodejsMobileCoreLibrary(stagingRoot, runtime.abi)
                ?: error("nodejs-mobile runtime 包内缺少 bin/${runtime.abi}/libnode.so")
            if (mobileCore.canonicalFile != stagedLibnode.canonicalFile) {
                stagedLibnode.parentFile?.mkdirs()
                mobileCore.copyTo(stagedLibnode, overwrite = true)
            }
            nativeTripletMarker(context, runtime.abi).delete()
            ensureStandaloneNativeDependencies(context, stagingRoot, runtime.abi, progress)
            libnodeFile(context, runtime.abi).copyTo(stagedLibnode, overwrite = true)
            File(stagingRoot, "vds_node_runtime.json").writeText(JSONObject().apply {
                put("version", runtime.version)
                put("abi", runtime.abi)
                put("runtimeKind", RUNTIME_KIND_NODEJS_MOBILE)
                put("libnode", libnodeFile(context, runtime.abi).absolutePath)
            }.toString(2))
            replaceRuntimeDirectory(stagingRoot, root)
        } finally {
            if (stagingRoot.exists()) stagingRoot.deleteRecursively()
        }
        invalidateCachedMultiStatus()
    }

    private fun replaceRuntimeDirectory(stagingRoot: File, targetRoot: File) {
        val backup = File(targetRoot.parentFile, ".${targetRoot.name}.${System.nanoTime()}.backup")
        var previousMoved = false
        var published = false
        var restored = false
        try {
            if (targetRoot.exists()) {
                atomicReplace(targetRoot, backup)
                previousMoved = true
            }
            atomicReplace(stagingRoot, targetRoot)
            published = true
        } catch (error: Throwable) {
            if (previousMoved && !targetRoot.exists() && backup.exists()) {
                atomicReplace(backup, targetRoot)
                restored = true
            }
            throw error
        } finally {
            if (backup.exists() && (published || restored)) backup.deleteRecursively()
        }
    }

    fun copyInstalledRuntimeTo(targetDir: File, context: Context) {
        val source = installRoot(context, abi())
        require(status(context).installed) { "Node.js runtime 未安装，请先进入编译环境安装" }
        if (targetDir.exists()) targetDir.deleteRecursively()
        source.copyRecursively(targetDir, overwrite = true)
    }

    fun copyAllInstalledRuntimesTo(targetRoot: File, context: Context): List<String> {
        val installed = loadMultiStatus(context).installed
        require(installed.isNotEmpty()) { "Node.js runtime 未安装，请先进入编译环境安装" }
        if (targetRoot.exists()) targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        installed.forEach { status ->
            val target = File(targetRoot, status.abi)
            installRoot(context, status.abi).copyRecursively(target, overwrite = true)
        }
        return installed.map { it.abi }
    }

    fun copyInstalledRuntimesTo(targetRoot: File, context: Context, abis: List<String>): List<String> {
        val selected = normalizePackagingAbis(abis)
        requireRuntimeForPackaging(context, selected)
        if (targetRoot.exists()) targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        selected.forEach { abi ->
            val target = File(targetRoot, abi)
            installRoot(context, abi).copyRecursively(target, overwrite = true)
        }
        return selected
    }

    fun runtimeLibcxxFile(context: Context, abi: String = abi()): File = File(installRoot(context, abi), "bin/$abi/libc++_shared.so")

    fun requireStandaloneNativeTriplet(context: Context, abis: List<String>) {
        val selected = normalizePackagingAbis(abis)
        requireRuntimeForPackaging(context, selected)
        selected.forEach { selectedAbi ->
            ensureStandaloneNativeDependencies(context, installRoot(context, selectedAbi), selectedAbi) { }
            val required = listOf(
                libnodeFile(context, selectedAbi) to 1024L * 1024L,
                standaloneWrapperFile(context, selectedAbi) to 1024L,
                bundledLibcxxShared(context, selectedAbi) to 1024L
            )
            val missing = required.filter { (file, minimumSize) -> !file.isFile || file.length() <= minimumSize }.map { it.first.name }
            require(missing.isEmpty()) { "Node native 三件套缺失 ABI $selectedAbi：${missing.joinToString()}" }
        }
    }

    fun copyStandaloneNativeTripletTo(targetRoot: File, context: Context, abis: List<String>): List<String> {
        val selected = normalizePackagingAbis(abis)
        requireStandaloneNativeTriplet(context, selected)
        selected.forEach { selectedAbi ->
            val targetAbiDir = File(targetRoot, selectedAbi).apply { mkdirs() }
            listOf(
                libnodeFile(context, selectedAbi),
                standaloneWrapperFile(context, selectedAbi),
                bundledLibcxxShared(context, selectedAbi)
            ).forEach { source ->
                val packagingSource = NodeNativeLibraryStripper.strippedLibrary(context, source, selectedAbi)
                val target = packagingSource.copyTo(File(targetAbiDir, source.name), overwrite = true)
                target.setExecutable(true, false)
                NodePackagingLayout.requireIdenticalFiles(packagingSource, target)
            }
        }
        return selected
    }

    private fun resolveRuntimePackages(manifestUrl: String): List<RuntimePackage> {
        val text = URL(manifestUrl).openConnection().let { conn ->
            (conn as HttpURLConnection).connectTimeout = 12_000
            conn.readTimeout = 30_000
            conn.inputStream.bufferedReader().use { it.readText() }
        }
        val json = JSONObject(text)
        val packages = json.optJSONArray("packages") ?: error("manifest 缺少 packages 数组")
        val out = mutableListOf<RuntimePackage>()
        for (i in 0 until packages.length()) {
            val item = packages.getJSONObject(i)
            val itemAbi = item.optString("abi")
            if (itemAbi.isNotBlank()) {
                out += RuntimePackage(
                    version = item.optString("version", json.optString("version", DEFAULT_VERSION)),
                    abi = itemAbi,
                    url = item.getString("url"),
                    sha256 = item.optString("sha256", ""),
                    archiveType = item.optString("archiveType", item.optString("type", if (item.getString("url").endsWith(".7z", true)) "7z" else "zip"))
                )
            }
        }
        return out
    }

    private fun download(url: String, output: File) {
        output.parentFile?.mkdirs()
        val temporary = File(output.parentFile, ".${output.name}.${System.nanoTime()}.download")
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 12_000
            conn.readTimeout = 60_000
            conn.inputStream.use { input -> temporary.outputStream().use { input.copyTo(it) } }
            require(temporary.length() > 0L) { "下载文件为空：$url" }
            atomicReplace(temporary, output)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun unpackRuntime(archiveFile: File, targetDir: File, archiveType: String) {
        if (archiveType.equals("7z", ignoreCase = true) || archiveFile.name.endsWith(".7z", ignoreCase = true)) {
            un7zRuntime(archiveFile, targetDir)
        } else {
            unzipRuntime(archiveFile, targetDir)
        }
    }

    private fun unzipRuntime(zipFile: File, targetDir: File) {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            val root = targetDir.canonicalFile
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(targetDir, entry.name.removePrefix("./")).canonicalFile
                if (!out.absolutePath.startsWith(root.absolutePath)) {
                    zip.closeEntry()
                    continue
                }
                if (entry.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                    if (out.name == "node") out.setExecutable(true, false)
                }
                zip.closeEntry()
            }
        }
    }

    private fun findNodejsMobileCoreLibrary(root: File, abi: String): File? {
        val direct = File(root, "bin/$abi/libnode.so")
        if (direct.isFile) return direct
        return root.walkTopDown().firstOrNull { it.isFile && it.name == "libnode.so" && it.path.contains(abi) }
    }

    private fun ensureStandaloneNativeDependencies(context: Context, root: File, abi: String, progress: (String) -> Unit) {
        val libnode = libnodeFile(context, abi)
        val libcxx = bundledLibcxxShared(context, abi)
        val wrapper = standaloneWrapperFile(context, abi)
        if (!isInstalledNativeTripletValid(context, abi)) {
            val zip = nativeSoZip(context, abi)
            var lastFailure: Throwable? = null
            var installed = false
            for (attempt in 0 until 2) {
                if (!isValidNativeArchive(zip, abi)) {
                    if (zip.exists()) zip.delete()
                    progress("正在下载 $abi 的 VDS native so 依赖")
                    download(nativeSoZipUrlForAbi(abi), zip)
                    require(isValidNativeArchive(zip, abi)) { "$abi 的 VDS native so 包 SHA-256 校验失败" }
                }
                val result = runCatching { extractStandaloneLibrariesFromNativeSoZip(zip, abi, context) }
                if (result.isSuccess) {
                    installed = true
                    break
                }
                lastFailure = result.exceptionOrNull()
                if (zip.exists()) zip.delete()
                if (attempt == 1) throw IllegalStateException("$abi 的 VDS native so 包校验失败", lastFailure)
            }
            check(installed) { "$abi 的 VDS native so 安装失败" }
        }
        val runtimeLibcxx = File(root, "bin/$abi/libc++_shared.so")
        runtimeLibcxx.parentFile?.mkdirs()
        libcxx.copyTo(runtimeLibcxx, overwrite = true)
    }

    private fun nativeSoZipUrlForAbi(abi: String): String = when (abi) {
        "arm64-v8a" -> VDS_NATIVE_SO_ARM64_V8A_URL
        "armeabi-v7a" -> VDS_NATIVE_SO_ARMEABI_V7A_URL
        "x86_64" -> VDS_NATIVE_SO_X86_64_URL
        else -> error("不支持的 native so ABI：$abi")
    }

    private fun extractStandaloneLibrariesFromNativeSoZip(zipFile: File, abi: String, context: Context) {
        val temporaryRoot = File(context.cacheDir, "vds-native-extract-$abi-${System.nanoTime()}").apply { mkdirs() }
        val outputs = mapOf(
            "standalone/$abi/libnode.so" to File(temporaryRoot, "libnode.so"),
            "standalone/$abi/libvdsnode.so" to File(temporaryRoot, "libvdsnode.so"),
            "standalone/$abi/libc++_shared.so" to File(temporaryRoot, "libc++_shared.so")
        )
        try {
            val extracted = mutableSetOf<String>()
            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val clean = entry.name.removePrefix("./")
                    outputs.forEach { (archivePath, output) ->
                        if (!entry.isDirectory && clean.endsWith(archivePath)) {
                            output.outputStream().use { zip.copyTo(it) }
                            extracted += archivePath
                        }
                    }
                    zip.closeEntry()
                }
            }
            val missing = outputs.keys - extracted
            require(missing.isEmpty()) { "VDS native so 包缺少：${missing.joinToString()}" }
            require(outputs.values.all { validElfForAbi(it, abi) }) { "VDS native so 包包含无效或 ABI 不匹配的 ELF：$abi" }
            require(File(temporaryRoot, "libnode.so").length() > 1024L * 1024L) { "libnode.so 文件过小" }
            require(File(temporaryRoot, "libvdsnode.so").length() > 1024L) { "libvdsnode.so 文件过小" }
            require(File(temporaryRoot, "libc++_shared.so").length() > 1024L) { "libc++_shared.so 文件过小" }
            mapOf(
                File(temporaryRoot, "libnode.so") to libnodeFile(context, abi),
                File(temporaryRoot, "libvdsnode.so") to standaloneWrapperFile(context, abi),
                File(temporaryRoot, "libc++_shared.so") to bundledLibcxxShared(context, abi)
            ).forEach { (source, target) ->
                target.parentFile?.mkdirs()
                atomicReplace(source, target)
            }
            val marker = nativeTripletMarker(context, abi)
            val temporaryMarker = File(marker.parentFile, ".${marker.name}.${System.nanoTime()}.tmp")
            temporaryMarker.writeText(buildString {
                appendLine("archive=${VDS_NATIVE_SHA256.getValue(abi)}")
                appendLine("libnode.so=${sha256(libnodeFile(context, abi))}")
                appendLine("libvdsnode.so=${sha256(standaloneWrapperFile(context, abi))}")
                appendLine("libc++_shared.so=${sha256(bundledLibcxxShared(context, abi))}")
            })
            atomicReplace(temporaryMarker, marker)
        } finally {
            temporaryRoot.deleteRecursively()
        }
    }

    private fun isValidNativeArchive(file: File, abi: String): Boolean {
        val expected = VDS_NATIVE_SHA256[abi] ?: return false
        return file.isFile && file.length() > 0L && runCatching { sha256(file).equals(expected, ignoreCase = true) }.getOrDefault(false)
    }

    private fun isInstalledNativeTripletValid(context: Context, abi: String): Boolean = runCatching {
        val files = mapOf(
            "libnode.so" to libnodeFile(context, abi),
            "libvdsnode.so" to standaloneWrapperFile(context, abi),
            "libc++_shared.so" to bundledLibcxxShared(context, abi)
        )
        val markerValues = nativeTripletMarker(context, abi).takeIf { it.isFile }
            ?.readLines()
            ?.mapNotNull { line -> line.substringBefore('=', "").takeIf { it.isNotBlank() }?.let { it to line.substringAfter('=', "") } }
            ?.toMap()
            ?: return@runCatching false
        markerValues["archive"] == VDS_NATIVE_SHA256[abi] && files.all { (name, file) ->
            file.isFile && validElfForAbi(file, abi) && markerValues[name]?.equals(sha256(file), ignoreCase = true) == true
        }
    }.getOrDefault(false)

    private fun validElfForAbi(file: File, abi: String): Boolean = runCatching {
        RandomAccessFile(file, "r").use { elf ->
            if (elf.length() < 20L) return@use false
            val header = ByteArray(20).also { elf.readFully(it) }
            if (!header.copyOfRange(0, 4).contentEquals(byteArrayOf(0x7f, 0x45, 0x4c, 0x46))) return@use false
            val littleEndian = header[5].toInt() == 1
            if (!littleEndian) return@use false
            val machine = (header[18].toInt() and 0xff) or ((header[19].toInt() and 0xff) shl 8)
            machine == when (abi) {
                "arm64-v8a" -> 183
                "armeabi-v7a" -> 40
                "x86_64" -> 62
                else -> -1
            }
        }
    }.getOrDefault(false)

    private fun atomicReplace(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun un7zRuntime(archiveFile: File, targetDir: File) {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        val root = targetDir.canonicalFile
        SevenZFile(archiveFile).use { sevenZ ->
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                val out = File(targetDir, entry.name).canonicalFile
                require(out.path.startsWith(root.path)) { "非法 7z 路径：${entry.name}" }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var remaining = entry.size
                        while (remaining > 0) {
                            val read = sevenZ.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            remaining -= read.toLong()
                        }
                    }
                }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
