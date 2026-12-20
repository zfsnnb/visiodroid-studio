package com.zfsn.visiodroidstudio

import android.content.Context
import android.system.Os
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.TimeUnit

object AcsEnvironmentManager {
    // 必须与 ACS 清单（acs-manifest.json）里的实际版本一致。
    // 之前的 29.0.14206865 在清单中不存在，导致 findAcsPackage 按版本精确匹配失败。
    const val NDK_VERSION = "29.0.14033849"
    const val CMAKE_VERSION = "4.1.2"
    const val BUNDLED_AAPT2_LIBRARY_NAME = "libaapt2.so"
    const val TRUST_STORE_ASSET = "acs-env/certs/cacerts.p12"
    private const val MIN_TRUST_STORE_BYTES = 4096L

    fun prefixDir(context: Context): File = File(context.filesDir, "usr")
    fun buildEnvRoot(context: Context): File = File(context.filesDir, "build-env")
    fun homeDir(context: Context): File = homeDirForRoot(buildEnvRoot(context))
    fun generatedBuildWorkDir(context: Context): File = generatedBuildWorkDirForRoot(buildEnvRoot(context))
    fun tmpDir(context: Context): File = File(prefixDir(context), "tmp")
    fun binDir(context: Context): File = File(prefixDir(context), "bin")
    fun libDir(context: Context): File = File(prefixDir(context), "lib")
    fun androidSdkDir(context: Context): File = File(homeDir(context), "android-sdk")
    fun androidNdkDir(context: Context): File = findAndroidNdkDir(androidSdkDir(context))
    fun androidCmakeDir(context: Context): File = findAndroidCmakeDir(androidSdkDir(context))
    fun androidIdeHomeDir(context: Context): File = File(homeDir(context), ".androidide")
    fun bundledAapt2Library(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, BUNDLED_AAPT2_LIBRARY_NAME)
    fun aapt2Executable(context: Context): File = File(androidIdeHomeDir(context), "aapt2")
    fun bashExecutable(context: Context): File = File(binDir(context), "bash")

    fun javaHomeDir(context: Context): File {
        val jvmDir = File(prefixDir(context), "lib/jvm")
        // 目录名可能随 Termux 包版本变化，按「真的存在 bin/java」来判断，
        // 而不是固定假设 java-17 一定存在。找不到时仍返回 java-17 路径，
        // 供安装器作为目标位置使用。
        val preferred = File(jvmDir, "java-17-openjdk")
        if (File(preferred, "bin/java").isFile) return preferred
        val candidates = listOf(
            File(jvmDir, "openjdk-17"),
            File(jvmDir, "java-21-openjdk")
        )
        return candidates.firstOrNull { File(it, "bin/java").isFile } ?: preferred
    }

    fun javaExecutable(context: Context): File = File(javaHomeDir(context), "bin/java")

    /**
     * 补装 JDK 信任库。
     *
     * Termux 的 openjdk 包不保证携带 lib/security/cacerts。该文件缺失或为空时
     * JVM 的信任锚集合为空，Gradle Wrapper 下载发行版、Gradle 拉取 Maven 依赖
     * 等所有 HTTPS 请求都会抛：
     *   java.security.InvalidAlgorithmParameterException:
     *   the trustAnchors parameter must be non-empty
     * 随包带一份由 cert.pem 生成的标准 PKCS12 信任库，发现不可用时补上，
     * 让已装好的老环境在下次构建前自愈，不必重装环境。
     *
     * @return 是否实际写入了信任库。
     */
    fun ensureJavaTrustStore(context: Context): Boolean {
        val javaHome = javaHomeDir(context)
        if (!File(javaHome, "bin/java").isFile) return false
        val securityDir = File(javaHome, "lib/security")
        val target = File(securityDir, "cacerts")
        // Termux 的 openjdk 包把 cacerts 做成指向 /data/data/com.termux/...
        // 的绝对软链；本 App 的前缀不是 com.termux，链接一定是断的。
        // 断链的 exists()/length() 都是 0，看似“缺失”，但直接 outputStream()
        // 会跟着软链去写一个不存在的 Termux 目录，最终仍然没有信任锚。
        // 所以软链一律视为不可用，先删链本身，再写内置信任库。
        //
        // jssecacerts 的优先级高于 cacerts，且部分发行版会放一个“格式合法但
        // 没有任何 trustedCertEntry”的文件。只看体积/文件头会误判为可用，
        // 于是 Java 继续用空的 jssecacerts，仍然报 trustAnchors non-empty。
        // 这里一律删掉这个可选覆盖文件，保证最终落到内置的 118 个根证书。
        val jssecacerts = File(securityDir, "jssecacerts")
        var changed = false
        if (jssecacerts.exists() || isSymbolicLink(jssecacerts)) {
            changed = jssecacerts.delete() || changed
        }
        if (!isSymbolicLink(target) && isUsableTrustStore(target)) return changed
        return runCatching {
            securityDir.mkdirs()
            if (isSymbolicLink(target) || target.exists()) target.delete()
            context.assets.open(TRUST_STORE_ASSET).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.setReadable(true, false)
            true
        }.getOrDefault(changed)
    }

    /**
     * 判定信任库是否真的可用：必须是 PKCS12（0x30 开头），体积正常，
     * 且能加载出至少一个 trustedCertEntry。
     *
     * 这里不再接受 JKS：构建环境会显式传 -Djavax.net.ssl.trustStoreType=PKCS12，
     * 如果保留一个可用的 JKS，Java 会按 PKCS12 去解析它，反而又变成空信任锚。
     * 只查文件头的旧实现也会把“合法但空”的 cacerts 当成可用。
     */
    private fun isUsableTrustStore(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_TRUST_STORE_BYTES) return false
        val head = ByteArray(4)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 4) return false
        if (head[0] != 0x30.toByte()) return false
        return runCatching {
            val keyStore = KeyStore.getInstance("PKCS12")
            file.inputStream().use { keyStore.load(it, "changeit".toCharArray()) }
            keyStore.aliases().toList().any { keyStore.isCertificateEntry(it) }
        }.getOrDefault(false)
    }

    private fun isSymbolicLink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    fun status(context: Context): AcsEnvironmentStatus {
        ensureManagedAapt2(context)
        val java = javaExecutable(context)
        val sdk = androidSdkDir(context)
        val gradleCandidate = listOf(
            File(binDir(context), "gradle"),
            File(prefixDir(context), "share/gradle/bin/gradle")
        ).firstOrNull { it.isFile }
        return AcsEnvironmentStatus(
            javaReady = isJavaRunnable(context, java),
            androidSdkReady = sdk.isDirectory && (
                File(sdk, "platforms").isDirectory || File(sdk, "platform-tools").isDirectory
            ),
            bashReady = bashExecutable(context).canExecute(),
            ndkReady = bashExecutable(context).canExecute() && isUsableNdkDir(androidNdkDir(context)),
            cmakeReady = File(androidCmakeDir(context), "bin/cmake").canExecute(),
            gradleReady = gradleCandidate?.canExecute() == true,
            javaHome = javaHomeDir(context),
            androidSdk = sdk,
            androidNdk = androidNdkDir(context),
            androidCmake = androidCmakeDir(context),
            gradle = gradleCandidate,
            aapt2 = selectManagedAapt2(aapt2Executable(context))
        )
    }

    private fun selectManagedAapt2(managed: File): File? = managed.takeIf { it.canExecute() }

    internal fun ensureManagedAapt2ForScan(context: Context): Boolean {
        val source = bundledAapt2Library(context)
        val target = aapt2Executable(context)
        if (!source.isFile) return false
        return runCatching {
            target.parentFile?.mkdirs()
            val changed = !target.isFile || target.length() != source.length() || target.lastModified() < source.lastModified()
            if (changed) source.copyTo(target, overwrite = true)
            target.setExecutable(true, false)
            changed
        }.getOrDefault(false)
    }

    private fun ensureManagedAapt2(context: Context) {
        ensureManagedAapt2ForScan(context)
    }

    internal fun selectManagedAapt2ForTest(managed: File, legacy: File): File? = selectManagedAapt2(managed)

    fun isJavaRunnable(context: Context, java: File = javaExecutable(context)): Boolean {
        if (!java.isFile) return false
        val processBuilder = ProcessBuilder(java.absolutePath, "-version").redirectErrorStream(true)
        applyEnvironment(context, processBuilder.environment())
        return runCatching {
            val process = processBuilder.start()
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0
            }
        }.getOrDefault(false)
    }

    fun ensureBaseDirs(context: Context) {
        listOf(prefixDir(context), buildEnvRoot(context), homeDir(context), generatedBuildWorkDir(context), tmpDir(context), binDir(context), libDir(context), androidIdeHomeDir(context)).forEach { it.mkdirs() }
    }

    internal fun homeDirForTest(externalRoot: File): File = homeDirForRoot(File(externalRoot, "build-env"))
    internal fun androidSdkDirForTest(externalRoot: File): File = File(homeDirForTest(externalRoot), "android-sdk")
    internal fun generatedBuildWorkDirForTest(externalRoot: File): File = generatedBuildWorkDirForRoot(File(externalRoot, "build-env"))
    internal fun aapt2ExecutableForTest(filesRoot: File): File = File(File(homeDirForRoot(File(filesRoot, "build-env")), ".androidide"), "aapt2")
    internal fun findAndroidNdkDirForTest(sdk: File): File = findAndroidNdkDir(sdk)
    internal fun findAndroidCmakeDirForTest(sdk: File): File = findAndroidCmakeDir(sdk)

    private fun homeDirForRoot(root: File): File = File(root, "home")
    private fun generatedBuildWorkDirForRoot(root: File): File = File(root, "build-work")

    private fun findAndroidNdkDir(sdk: File): File {
        val exact = File(sdk, "ndk/$NDK_VERSION")
        if (isUsableNdkDir(exact)) return exact
        return File(sdk, "ndk").listFiles().orEmpty()
            .filter { it.isDirectory }
            .firstOrNull(::isUsableNdkDir)
            ?: exact
    }

    private fun findAndroidCmakeDir(sdk: File): File {
        val exact = File(sdk, "cmake/$CMAKE_VERSION")
        if (File(exact, "bin/cmake").canExecute()) return exact
        return File(sdk, "cmake").listFiles().orEmpty()
            .filter { it.isDirectory }
            .firstOrNull { File(it, "bin/cmake").canExecute() }
            ?: exact
    }

    fun isAndroidNdkHealthy(context: Context): Boolean = isUsableNdkDir(androidNdkDir(context))

    fun isAndroidNdkHealthyDir(dir: File): Boolean = isUsableNdkDir(dir)

    internal fun isUsableNdkDirForTest(dir: File): Boolean = isUsableNdkDir(dir)

    private fun isUsableNdkDir(dir: File): Boolean {
        val hasNdkBuild = File(dir, "ndk-build").canExecute() || File(dir, "build/ndk-build").canExecute()
        if (!hasNdkBuild) return false
        val revision = File(dir, "source.properties").takeIf { it.isFile && it.canRead() }
            ?.readLines()
            ?.firstOrNull { it.trim().startsWith("Pkg.Revision") }
            ?.substringAfter('=', "")
            ?.trim()
            ?: return false
        if (revision != dir.name) return false
        return File(dir, "toolchains/llvm/prebuilt").listFiles().orEmpty().any { hostDir ->
            val bin = File(hostDir, "bin")
            File(bin, "clang").canExecute() &&
                File(bin, "clang++").canExecute() &&
                File(hostDir, "sysroot").isDirectory
        }
    }

    fun repairAndroidSdkPermissions(sdk: File) {
        if (!sdk.exists()) return
        sdk.walkTopDown().forEach { file ->
            when {
                file.isDirectory -> {
                    file.setReadable(true, false)
                    file.setWritable(true, true)
                    file.setExecutable(true, false)
                    chmod(file, 493)
                }
                else -> {
                    file.setReadable(true, false)
                    file.setWritable(true, true)
                    chmod(file, if (file.canExecute()) 493 else 420)
                }
            }
        }
    }

    /**
     * 预置 Android SDK 的全部许可文件，使 sdkmanager 完全免交互。
     *
     * 为什么可以这样做：许可文件里存的是许可**文本**的 SHA-1 摘要，属于
     * 公开的固定标识，不含任何签名或授权凭证。用户安装本 App 并使用其内置的
     * Android SDK 工具链，即表示接受 Google 的 Android SDK 许可协议
     * （https://developer.android.com/studio/terms）。这与 Android Studio
     * 首次启动时自动接受许可的行为一致，因此不需要在终端里逐条手输 y。
     *
     * 实测结论（命令行 sdkmanager 36.x）：
     *   1. 许可文件必须放在 $sdkRoot/licenses。放到 ANDROID_USER_HOME/licenses
     *      不生效——仍会提示 Accept? 并把所有包静默跳过。
     *   2. 8 份许可全部预置后，安装 platform-tools / android-36 / build-tools
     *      全程零提示、零跳过，退出码 0 且产物完整。
     *   3. 每份文件内容就是「单行 SHA-1 + 换行」。
     *
     * 只写本 App 实际用到的两个包所需的许可会让其它组件（如 googletv、
     * sysimage 等）在将来被安装时再次提问，所以这里把官方 8 份一次性写全。
     */
    fun ensureAndroidSdkLicenses(sdk: File) {
        val licensesDir = File(sdk, "licenses").apply { mkdirs() }
        ANDROID_SDK_LICENSES.forEach { (fileName, hashes) ->
            // sdkmanager 按行读取并匹配任一摘要，因此同一文件可含多行。
            File(licensesDir, fileName).writeText(hashes.joinToString("\n", postfix = "\n"))
        }
    }

    /**
     * 官方 sdkmanager 写出的许可文件名与摘要。
     *
     * 这些值直接取自 sdkmanager --licenses 接受后生成的 licenses/ 目录，
     * 不是猜测：字节级一致才能保证 sdkmanager 认为许可已被接受。
     *
     * android-sdk-license 额外保留两条历史摘要：旧版 cmdline-tools 校验的是
     * 它们，而新版按行匹配任一即可，多写不会报错。
     */
    private val ANDROID_SDK_LICENSES: Map<String, List<String>> = linkedMapOf(
        "android-sdk-license" to listOf(
            "24333f8a63b6825ea9c5514f83c2829b004d1fee",
            "d56f5187479451eabf01fb78af6dfcb131a6481e",
            "8933bad161af4178b1185d1a37fbf41ea5269c55"
        ),
        "android-sdk-preview-license" to listOf("84831b9409646a918e30573bab4c9c91346d8abd"),
        "android-googletv-license" to listOf("601085b94cd77f0b54ff86406957099ebe79c4d6"),
        "android-googlexr-license" to listOf("ceff83576aac4f7f37cb98fe189e9fb3c49d3b81"),
        "android-sdk-arm-dbt-license" to listOf("859f317696f67ef3d7f30a50a5560e7834b43903"),
        "google-gdk-license" to listOf("33b6a2b64607f11b759f320ef9dff4ae5c47d97a"),
        "microxr-sysimage-license" to listOf("3a7848b1d7366ca5cfa0be477627644ca73f47e3"),
        "mips-android-sysimage-license" to listOf("e9acab5b5fbb560a72cfaecce8946896ff6aab9d")
    )

    /** 供测试核对：预置的许可文件名集合必须与 sdkmanager 写出的 8 份一致。 */
    internal fun androidSdkLicenseFileNamesForTest(): Set<String> = ANDROID_SDK_LICENSES.keys

    internal fun androidSdkLicenseTextForTest(): String = androidSdkLicenseText()

    private fun androidSdkLicenseText(): String = listOf(
        "24333f8a63b6825ea9c5514f83c2829b004d1fee",
        "d56f5187479451eabf01fb78af6dfcb131a6481e",
        "8933bad161af4178b1185d1a37fbf41ea5269c55"
    ).joinToString("\n", postfix = "\n")

    private fun chmod(file: File, mode: Int) {
        runCatching { Os.chmod(file.absolutePath, mode) }
    }

    fun installEnvironment(
        context: Context,
        args: List<String> = listOf("-y", "-c", "-wn"),
        onOutput: (String) -> Unit
    ): AcsEnvironmentInstallResult {
        onOutput("使用当前 App 自托管环境安装器。参数：${args.joinToString(" ")}")
        return AcsSelfHostedEnvironmentInstaller.install(context, onOutput)
    }

    fun prepareInstallEnvironment(): Boolean = AcsSelfHostedEnvironmentInstaller.prepareInstall()

    fun isInstallEnvironmentRunning(): Boolean = AcsSelfHostedEnvironmentInstaller.isInstallRunning()

    fun cancelInstallEnvironment() {
        AcsSelfHostedEnvironmentInstaller.cancelInstall()
    }

    fun applyEnvironment(context: Context, env: MutableMap<String, String>) {
        ensureBaseDirs(context)
        val prefix = prefixDir(context)
        val home = homeDir(context)
        val tmp = tmpDir(context)
        val javaHome = javaHomeDir(context)
        val sdk = androidSdkDir(context)
        val ndk = androidNdkDir(context)
        val cmake = androidCmakeDir(context)
        env["PREFIX"] = prefix.absolutePath
        env["HOME"] = home.absolutePath
        env["TMPDIR"] = tmp.absolutePath
        env["ANDROID_HOME"] = sdk.absolutePath
        env["ANDROID_SDK_ROOT"] = sdk.absolutePath
        env["ANDROID_NDK_HOME"] = ndk.absolutePath
        env["ANDROID_NDK_ROOT"] = ndk.absolutePath
        env["NDK_HOME"] = ndk.absolutePath
        env["ANDROID_USER_HOME"] = File(home, ".android").absolutePath
        env["JAVA_HOME"] = javaHome.absolutePath
        env["GRADLE_USER_HOME"] = File(home, ".gradle").absolutePath
        env["JAVA_TOOL_OPTIONS"] = appendJavaToolOption(
            env["JAVA_TOOL_OPTIONS"],
            "-Djava.io.tmpdir=${tmp.absolutePath}"
        )
        // 显式指定 PKCS12 信任库，避免部分 JDK 的 java.security 默认用 JKS
        // 去读我们补的 PKCS12，或继续读到一个空的 jssecacerts。
        val trustStore = File(javaHome, "lib/security/cacerts")
        if (trustStore.isFile) {
            env["JAVA_TOOL_OPTIONS"] = appendJavaToolOption(
                env["JAVA_TOOL_OPTIONS"],
                "-Djavax.net.ssl.trustStore=${trustStore.absolutePath}"
            )
            env["JAVA_TOOL_OPTIONS"] = appendJavaToolOption(
                env["JAVA_TOOL_OPTIONS"],
                "-Djavax.net.ssl.trustStorePassword=changeit"
            )
            env["JAVA_TOOL_OPTIONS"] = appendJavaToolOption(
                env["JAVA_TOOL_OPTIONS"],
                "-Djavax.net.ssl.trustStoreType=PKCS12"
            )
        }
        env["GRADLE_OPTS"] = appendJavaToolOption(
            env["GRADLE_OPTS"],
            "-Djava.io.tmpdir=${tmp.absolutePath}"
        )
        env["SYSROOT"] = prefix.absolutePath
        // prefix/lib 必须排在最前：Termux 的 bash/curl 等二进制依赖这里的
        // libandroid-support、libiconv 等，缺了会在 execve 时报 ENOENT（退出码 127）。
        env["LD_LIBRARY_PATH"] = listOf(
            libDir(context),
            File(javaHome, "lib"),
            File(javaHome, "lib/server"),
            "/system/lib64",
            "/system/lib"
        ).joinToString(":")
        env["TERMUX_PKG_NO_MIRROR_SELECT"] = "true"

        val currentPath = env["PATH"].orEmpty()
        val ndkToolchainBins = File(ndk, "toolchains/llvm/prebuilt")
            .listFiles()
            .orEmpty()
            .map { File(it, "bin").absolutePath }
        val paths = listOf(
            binDir(context).absolutePath,
            File(javaHome, "bin").absolutePath,
            File(sdk, "platform-tools").absolutePath,
            File(sdk, "cmdline-tools/latest/bin").absolutePath,
            ndk.absolutePath,
            File(cmake, "bin").absolutePath
        ) + ndkToolchainBins + listOf(
            currentPath
        ).filter { it.isNotBlank() }
        env["PATH"] = paths.joinToString(":")
    }

    private fun appendJavaToolOption(current: String?, option: String): String {
        val existing = current.orEmpty().trim()
        // 用「键=」而不是只比键，避免 trustStorePassword 被误判成 trustStore。
        val marker = option.substringBefore('=') + "="
        return if (existing.contains(marker)) existing else listOf(existing, option)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }
}

data class AcsEnvironmentStatus(
    val javaReady: Boolean,
    val androidSdkReady: Boolean,
    val bashReady: Boolean,
    val ndkReady: Boolean,
    val cmakeReady: Boolean,
    val gradleReady: Boolean,
    val javaHome: File,
    val androidSdk: File,
    val androidNdk: File,
    val androidCmake: File,
    val gradle: File?,
    val aapt2: File?
) {
    val hasRequiredBuildTools: Boolean get() = javaReady && androidSdkReady && aapt2?.canExecute() == true
    val hasNativeBuildTools: Boolean get() = ndkReady && cmakeReady
}

data class AcsEnvironmentInstallResult(
    val success: Boolean,
    val message: String
)
