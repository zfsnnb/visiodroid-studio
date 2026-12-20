package com.zfsn.visiodroidstudio.node

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

object NodePackagingLayout {
    val supportedAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")

    private val nodeNativeLibraryNames = setOf("libnode.so", "libvdsnode.so")
    private val assetNativeLibraryNames = setOf("libnode.so", "libc++_shared.so")
    private const val MIN_LIBNODE_SIZE = 1024L * 1024L
    private const val MIN_WRAPPER_SIZE = 1024L
    private val elfByAbi = mapOf(
        "arm64-v8a" to ElfIdentity(elfClass = 2, machine = 183),
        "armeabi-v7a" to ElfIdentity(elfClass = 1, machine = 40),
        "x86_64" to ElfIdentity(elfClass = 2, machine = 62)
    )

    fun normalizeSelectedAbis(abis: List<String>, fallbackAbi: String): List<String> {
        val normalized = abis.filter { it in supportedAbis }.distinct()
        if (normalized.isNotEmpty()) return normalized
        return listOf(fallbackAbi.takeIf { it in supportedAbis } ?: supportedAbis.first())
    }

    fun requireIdenticalFiles(source: File, target: File) {
        require(source.isFile && target.isFile) {
            "Node native 文件缺失：source=${source.absolutePath}, target=${target.absolutePath}"
        }
        require(source.length() == target.length() && sha256(source).contentEquals(sha256(target))) {
            "Node native 文件复制后内容不一致：${source.name}"
        }
    }

    fun resetRuntimeAssets(runtimeAssets: File) {
        if (runtimeAssets.exists()) {
            require(runtimeAssets.deleteRecursively()) { "无法清理 Node runtime assets：${runtimeAssets.absolutePath}" }
        }
        require(runtimeAssets.mkdirs() || runtimeAssets.isDirectory) { "无法创建 Node runtime assets：${runtimeAssets.absolutePath}" }
    }

    fun removeAssetNativeLibraryCopies(runtimeAssets: File) {
        if (!runtimeAssets.isDirectory) return
        runtimeAssets.walkBottomUp()
            .filter { it.isFile && it.name in assetNativeLibraryNames }
            .forEach { file ->
                require(file.delete()) { "无法移除 assets 内的 Node native 库：${file.absolutePath}" }
            }
    }

    fun pruneNativeNodeLibraries(nativeRoot: File, selectedAbis: List<String>, runtimeEnabled: Boolean) {
        if (!nativeRoot.isDirectory) return
        val selected = selectedAbis.toSet()
        nativeRoot.listFiles().orEmpty()
            .filter { it.isDirectory && (!runtimeEnabled || it.name !in selected) }
            .forEach { abiDir ->
                nodeNativeLibraryNames.forEach { libraryName ->
                    val library = File(abiDir, libraryName)
                    if (library.exists()) {
                        require(library.isFile && library.delete()) { "无法移除 Node native 库：${library.absolutePath}" }
                    }
                }
            }
    }

    fun cleanDisabledRuntime(runtimeAssets: File, nativeRoot: File) {
        if (runtimeAssets.exists()) {
            require(runtimeAssets.deleteRecursively()) { "无法清理已关闭的 Node runtime assets：${runtimeAssets.absolutePath}" }
        }
        pruneNativeNodeLibraries(nativeRoot, emptyList(), runtimeEnabled = false)
    }

    fun verifyPreparedLayout(runtimeAssets: File, nativeRoot: File, selectedAbis: List<String>) {
        val selected = selectedAbis.toSet()
        require(selected.isNotEmpty()) { "Node runtime 开启时至少需要一个 ABI" }

        val runtimeAbis = runtimeAssets.listFiles().orEmpty()
            .filter(File::isDirectory)
            .map(File::getName)
            .toSet()
        require(runtimeAbis == selected) {
            "Node runtime assets ABI 不精确：expected=$selected, actual=$runtimeAbis"
        }

        val assetNativeLibraries = runtimeAssets.walkTopDown()
            .filter { it.isFile && it.name in assetNativeLibraryNames }
            .map { it.relativeTo(runtimeAssets).invariantSeparatorsPath }
            .toList()
        require(assetNativeLibraries.isEmpty()) {
            "Node runtime assets 下禁止包含 native 库：${assetNativeLibraries.joinToString()}"
        }

        val nativeLibnode = nativeRoot.walkTopDown()
            .filter { it.isFile && it.name == "libnode.so" }
            .map { it.relativeTo(nativeRoot).invariantSeparatorsPath }
            .toList()
        val expectedLibnode = selected.map { "$it/libnode.so" }.toSet()
        require(nativeLibnode.toSet() == expectedLibnode && nativeLibnode.size == expectedLibnode.size) {
            "Node native libnode.so 不精确：expected=$expectedLibnode, actual=$nativeLibnode"
        }
    }

    fun verifyApk(
        apk: File,
        selectedAbis: List<String>,
        runtimeEnabled: Boolean,
        expectedNativeRoot: File? = null
    ): String {
        require(apk.isFile) { "APK 不存在：${apk.absolutePath}" }
        val selected = selectedAbis.toSet()
        require(selected.isNotEmpty() || !runtimeEnabled) { "Node runtime 开启时至少需要一个 ABI" }

        val entries = ZipFile(apk).use { zip ->
            zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toList()
        }
        val runtimePrefix = "assets/node-runtime/"
        val runtimeEntries = entries.filter { it.startsWith(runtimePrefix) }
        val runtimeAbis = runtimeEntries.map { it.removePrefix(runtimePrefix).substringBefore('/') }.filter { it.isNotBlank() }.toSet()
        val assetLibnode = runtimeEntries.filter { it.substringAfterLast('/') == "libnode.so" }
        val assetLibcxx = runtimeEntries.filter { it.substringAfterLast('/') == "libc++_shared.so" }
        val allLibnode = entries.filter { it.substringAfterLast('/') == "libnode.so" }
        val nativeLibnode = allLibnode.filter { it.startsWith("lib/") }
        val nativeWrapper = entries.filter { it.startsWith("lib/") && it.substringAfterLast('/') == "libvdsnode.so" }

        if (!runtimeEnabled) {
            require(runtimeEntries.isEmpty()) { "Node runtime 已关闭，但 APK 仍包含 assets/node-runtime" }
            require(nativeLibnode.isEmpty() && nativeWrapper.isEmpty()) { "Node runtime 已关闭，但 APK 仍包含 Node native 库" }
            return "Node runtime=disabled; assets/node-runtime=empty; Node native=empty"
        }

        require(runtimeAbis == selected) { "assets/node-runtime ABI 不精确：expected=$selected, actual=$runtimeAbis" }
        require(assetLibnode.isEmpty()) { "assets/node-runtime 下禁止包含 libnode.so：${assetLibnode.joinToString()}" }
        require(assetLibcxx.isEmpty()) { "assets/node-runtime 下禁止包含 libc++_shared.so：${assetLibcxx.joinToString()}" }

        val expectedLibnode = selected.map { "lib/$it/libnode.so" }.toSet()
        val expectedWrapper = selected.map { "lib/$it/libvdsnode.so" }.toSet()
        val expectedLibcxx = selected.map { "lib/$it/libc++_shared.so" }.toSet()
        require(allLibnode.toSet() == expectedLibnode && allLibnode.size == expectedLibnode.size) {
            "libnode.so 条目不精确：expected=$expectedLibnode, actual=$allLibnode"
        }
        require(nativeWrapper.toSet() == expectedWrapper && nativeWrapper.size == expectedWrapper.size) {
            "libvdsnode.so 条目不精确：expected=$expectedWrapper, actual=$nativeWrapper"
        }
        require(entries.containsAll(expectedLibcxx)) { "缺少 Node libc++_shared.so：${expectedLibcxx.filterNot(entries::contains)}" }
        ZipFile(apk).use { zip ->
            selected.forEach { abi ->
                validateElfEntry(zip, "lib/$abi/libnode.so", abi, "libnode.so", MIN_LIBNODE_SIZE)
                validateElfEntry(zip, "lib/$abi/libvdsnode.so", abi, "libvdsnode.so", MIN_WRAPPER_SIZE)
                if (expectedNativeRoot != null) {
                    listOf("libnode.so", "libvdsnode.so", "libc++_shared.so").forEach { libraryName ->
                        requireEntryMatchesFile(
                            zip,
                            "lib/$abi/$libraryName",
                            File(expectedNativeRoot, "$abi/$libraryName")
                        )
                    }
                }
            }
        }

        return "assets/node-runtime ABI=${selected.toList()}; assets native libraries=0; libnode.so=${nativeLibnode.joinToString()}; ELF=verified"
    }

    private fun requireEntryMatchesFile(zip: ZipFile, path: String, expected: File) {
        require(expected.isFile) { "Node native 预期文件缺失：${expected.absolutePath}" }
        val entry = zip.getEntry(path) ?: throw IllegalArgumentException("Node native APK 条目缺失：$path")
        require(entry.size == expected.length()) { "Node native 内容不一致：$path 文件大小不同" }
        val expectedHash = sha256(expected)
        val actualHash = zip.getInputStream(entry).use(::sha256)
        require(actualHash.contentEquals(expectedHash)) { "Node native 内容不一致：$path SHA-256 不同" }
    }

    private fun validateElfEntry(zip: ZipFile, path: String, abi: String, libraryName: String, minimumSize: Long) {
        val entry = zip.getEntry(path) ?: throw IllegalArgumentException("缺少 $libraryName ABI $abi 条目：$path")
        require(entry.size >= minimumSize) {
            "$libraryName ABI $abi 文件过小：$path 未压缩大小=${entry.size}，要求至少 $minimumSize 字节"
        }

        val header = ByteArray(20)
        val bytesRead = zip.getInputStream(entry).use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) break
                offset += count
            }
            offset
        }
        require(bytesRead == header.size) { "$libraryName ABI $abi ELF 头不完整：$path，仅读取 $bytesRead 字节" }
        require(
            header[0] == 0x7f.toByte() && header[1] == 69.toByte() &&
                header[2] == 76.toByte() && header[3] == 70.toByte()
        ) {
            "$libraryName ABI $abi 不是有效 ELF：$path，magic=${header.copyOfRange(0, 4).joinToString("") { "%02x".format(it.toInt() and 0xff) }}"
        }

        val expected = elfByAbi.getValue(abi)
        val actualClass = header[4].toInt() and 0xff
        val actualMachine = when (header[5].toInt() and 0xff) {
            1 -> (header[18].toInt() and 0xff) or ((header[19].toInt() and 0xff) shl 8)
            2 -> ((header[18].toInt() and 0xff) shl 8) or (header[19].toInt() and 0xff)
            else -> throw IllegalArgumentException(
                "$libraryName ABI $abi ELF 数据编码无效：$path，EI_DATA=${header[5].toInt() and 0xff}"
            )
        }
        require(actualClass == expected.elfClass && actualMachine == expected.machine) {
            "$libraryName ABI $abi ELF 架构不匹配：$path，期望 ${elfClassName(expected.elfClass)}/e_machine=${expected.machine}，" +
                "实际 ${elfClassName(actualClass)}/e_machine=$actualMachine"
        }
    }

    private fun elfClassName(elfClass: Int): String = when (elfClass) {
        1 -> "ELF32"
        2 -> "ELF64"
        else -> "ELFCLASS($elfClass)"
    }

    private fun sha256(file: File): ByteArray {
        return file.inputStream().use(::sha256)
    }

    private fun sha256(input: java.io.InputStream): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        return digest.digest()
    }

    private data class ElfIdentity(val elfClass: Int, val machine: Int)
}
