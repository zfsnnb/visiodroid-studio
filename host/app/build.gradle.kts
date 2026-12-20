import org.gradle.api.tasks.bundling.Zip
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Arrays
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// ============================================================
//  app/build.gradle.kts  ——  VisioDroid Studio
// ============================================================
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.parcelize")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("com.mikepenz.aboutlibraries.plugin.android")
    id("androidx.baselineprofile")
}

val shellTemplateKeyParts = arrayOf(
    "Vis",
    "io",
    "Droid",
    "Studio",
    ":protected",
    "-shell",
    "-template",
    ":v3"
)
val shellTemplateMagic = "VDSP3".toByteArray(Charsets.US_ASCII)
val shellTemplateKdfIterations = 2_000_000
val shellTemplatePackageName = "com.zww.chinawhisky.vdd.sdo"
val shellTemplateChunkSize = 32 * 1024
val androidNdkVersion = "29.0.14206865"
val androidCmakeVersion = "4.1.0"
val vdsSkipNative = providers.gradleProperty("vdsSkipNative").map(String::toBooleanStrict).orElse(false).get()
fun allowedVdsSkipNativeRequestedTask(taskPath: String): Boolean {
    val name = taskPath.substringAfterLast(':')
    return name.startsWith("test") ||
        name.contains("UnitTest") ||
        name == "compileDebugKotlin" ||
        name == "compileReleaseKotlin" ||
        name == "compileDebugJavaWithJavac" ||
        name == "validateBundledAapt2" ||
        name == "prepareBundledJniLibs" ||
        name == "prepareTerminalLicenseAssets" ||
        name == "mergeDebugNativeLibs" ||
        name == "dependencyInsight" ||
        name == "dependencies" ||
        name == "checkReleaseDuplicateClasses"
}
fun requestedVdsSkipNativeTasks(arguments: List<String>): List<String> {
    val tasks = mutableListOf<String>()
    var skipOptionValue = false
    arguments.forEach { argument ->
        when {
            skipOptionValue -> skipOptionValue = false
            argument in setOf("--tests", "--configuration", "--dependency") -> skipOptionValue = true
            argument.startsWith("-") -> Unit
            else -> tasks += argument
        }
    }
    return tasks
}
val disallowedVdsSkipNativeTasks = requestedVdsSkipNativeTasks(gradle.startParameter.taskNames)
    .filterNot(::allowedVdsSkipNativeRequestedTask)
if (vdsSkipNative && disallowedVdsSkipNativeTasks.isNotEmpty()) {
    error("vdsSkipNative is restricted to JVM tests and compile-only development tasks: ${disallowedVdsSkipNativeTasks.joinToString()}")
}
val generatedProotJniLibs = layout.buildDirectory.dir("generated/prootJniLibs")
val generatedBundledJniLibs = layout.buildDirectory.dir("generated/bundledJniLibs")
val generatedTerminalLicenseAssets = layout.buildDirectory.dir("generated/terminalLicenses/assets")
val localBuildProperties = Properties().also { properties ->
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use(properties::load)
}

fun buildProperty(name: String): String = sequenceOf(
    providers.gradleProperty(name).orNull,
    providers.environmentVariable(name).orNull,
    localBuildProperties.getProperty(name)
).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

val mariadbRuntimeUrlRaw = sequenceOf(
    providers.gradleProperty("MARIADB_RUNTIME_URL").orNull,
    providers.environmentVariable("MARIADB_RUNTIME_URL").orNull,
    "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/vds-mariadb-runtime-10.11.4-arm64-v8a.zip",
).firstOrNull { !it.isNullOrBlank() }.orEmpty()
require(!mariadbRuntimeUrlRaw.contains('\n') && !mariadbRuntimeUrlRaw.contains('\r')) {
    "MARIADB_RUNTIME_URL must not contain CR or LF characters"
}
val mariadbRuntimeUrl = mariadbRuntimeUrlRaw.trim()
val mariadbRuntimeUrlLiteral = mariadbRuntimeUrl
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
    .replace("\t", "\\t")

val isReleaseOrProductionBuild = gradle.startParameter.taskNames.any { taskName ->
    taskName.substringAfterLast(":").let {
        it.contains("release", ignoreCase = true) || it.contains("production", ignoreCase = true)
    }
}

fun shellTemplateKey(): String = shellTemplateKeyParts.joinToString("")
fun guardNativeKeyShare(): String = "vds-native-key-share-26-layer"

fun debugKeystoreFile() = listOf(
    file("/sdcard/AndroidIDEProjects/VisioDroidStudio/keystore/debug.p12"),
    rootProject.file("keystore/debug.p12")
).firstOrNull { it.isFile } ?: file("/sdcard/AndroidIDEProjects/VisioDroidStudio/keystore/debug.p12")

fun randomShellTemplateAssetName(): String {
    val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    val random = SecureRandom()
    val name = buildString {
        repeat(16) { append(alphabet[random.nextInt(alphabet.length)]) }
    }
    val ext = buildString {
        repeat(5 + random.nextInt(4)) { append(alphabet[random.nextInt(alphabet.length)]) }
    }
    return "protected/$name.$ext"
}

fun shellTemplateAad(signingDigest: String): ByteArray = listOf(
    "VDSP3",
    shellTemplatePackageName,
    signingDigest
).joinToString(":").toByteArray(Charsets.UTF_8)

fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
    val prk = mac.doFinal(ikm)
    val out = ByteArrayOutputStream()
    var previous = ByteArray(0)
    var counter = 1
    while (out.size() < length) {
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(previous)
        mac.update(info)
        mac.update(counter.toByte())
        previous = mac.doFinal()
        out.write(previous)
        counter++
    }
    Arrays.fill(prk, 0)
    Arrays.fill(previous, 0)
    return out.toByteArray().copyOf(length)
}

fun ByteArray.sha256Hex(): String = MessageDigest.getInstance("SHA-256")
    .digest(this)
    .joinToString("") { "%02x".format(it) }

fun ByteArrayOutputStream.writeInt32(value: Int) {
    write(byteArrayOf(
        ((value ushr 24) and 0xff).toByte(),
        ((value ushr 16) and 0xff).toByte(),
        ((value ushr 8) and 0xff).toByte(),
        (value and 0xff).toByte()
    ))
}

// 签名材料的读取顺序：Gradle 属性 > 环境变量 > local.properties。
// local.properties 必须支持：它被 .gitignore 忽略，是存放密钥配置的推荐位置，
// 上面的报错文案也是这么承诺的；只按 gradleProperty/env 查找会让配置静默失效，
// 从而悄悄回退到 debug 证书——那会把正式包签成开发密钥。
fun signingProperty(name: String): String? = providers.gradleProperty(name)
    .orElse(providers.environmentVariable(name))
    .orElse(providers.provider {
        val propsFile = rootProject.file("local.properties")
        if (!propsFile.isFile) {
            null
        } else {
            Properties().apply {
                propsFile.inputStream().use { load(it) }
            }.getProperty(name)
        }
    })
    .orNull?.trim()?.takeIf { it.isNotEmpty() }

fun releaseSigningMaterial(): Map<String, String> {
    val values = listOf("VDS_RELEASE_STORE_FILE", "VDS_RELEASE_STORE_PASSWORD", "VDS_RELEASE_KEY_ALIAS", "VDS_RELEASE_KEY_PASSWORD")
        .associateWith { signingProperty(it) }
    if (values.values.all { it != null }) {
        // Explicit production signing materials must not use debug signing materials.
        val storeFile = file(requireNotNull(values.getValue("VDS_RELEASE_STORE_FILE")))
        val normalized = storeFile.canonicalPath.replace('\\', '/')
        if (!storeFile.isFile || normalized.contains("/debug") || normalized.contains("debug.p12")) {
            throw GradleException("release signing materials must use an external non-debug keystore")
        }
        if (values["VDS_RELEASE_STORE_PASSWORD"] in setOf("123456", "android", "password") ||
            values["VDS_RELEASE_KEY_PASSWORD"] in setOf("123456", "android", "password")) {
            throw GradleException("release signing materials must not use default passwords")
        }
        return values.mapValues { requireNotNull(it.value) }
    }

    // AndroidIDE uses the existing local development keystore for on-device builds.
    val localStore = debugKeystoreFile()
    if (localStore.isFile) {
        return mapOf(
            "VDS_RELEASE_STORE_FILE" to localStore.path,
            "VDS_RELEASE_STORE_PASSWORD" to "123456",
            "VDS_RELEASE_KEY_ALIAS" to "123456",
            "VDS_RELEASE_KEY_PASSWORD" to "123456"
        )
    }
    throw GradleException("release signing materials must be configured in local.properties or Gradle properties")
}

fun releaseSigningCertificateDigest(): String {
    val material = if (isReleaseOrProductionBuild) releaseSigningMaterial() else mapOf(
        "VDS_RELEASE_STORE_FILE" to debugKeystoreFile().path,
        "VDS_RELEASE_STORE_PASSWORD" to "123456",
        "VDS_RELEASE_KEY_ALIAS" to "123456",
        "VDS_RELEASE_KEY_PASSWORD" to "123456"
    )
    val storeFile = file(material.getValue("VDS_RELEASE_STORE_FILE"))
    val storePassword = material.getValue("VDS_RELEASE_STORE_PASSWORD").toCharArray()
    val keyStore = KeyStore.getInstance("PKCS12")
    storeFile.inputStream().use { keyStore.load(it, storePassword) }
    val certificate = keyStore.getCertificate(material.getValue("VDS_RELEASE_KEY_ALIAS")) ?: error("无法读取模板保护签名证书")
    return MessageDigest.getInstance("SHA-256")
        .digest(certificate.encoded)
        .joinToString("") { "%02x".format(it) }
}

val prepareProtectedShellTemplate by tasks.registering(Zip::class) {
    from("src/main/assets/shell-source")
    archiveFileName.set("shell-template.zip")
    destinationDirectory.set(layout.buildDirectory.dir("generated/protected-shell-template/raw"))
}

val encryptProtectedShellTemplate by tasks.registering {
    dependsOn(prepareProtectedShellTemplate)
    val inputFile = layout.buildDirectory.file("generated/protected-shell-template/raw/shell-template.zip")
    inputs.file(inputFile)
    // ★ 强制每次构建重新加密：模板密钥依赖 native keyShare（guardNativeKeyShare）
    //   和签名指纹，这些值变化后 Gradle 无法从 zip 输入推断，若沿用增量缓存会
    //   导致"旧模板 keyShare + 新 native keyShare"不匹配 → 运行时 BAD_DECRYPT。
    outputs.upToDateWhen { false }
    outputs.dir(layout.buildDirectory.dir("generated/protected-shell-template/assets/protected"))
    doLast {
        val input = inputFile.get().asFile.readBytes()
        val outputRoot = layout.buildDirectory.dir("generated/protected-shell-template/assets").get().asFile
        val protectedDir = outputRoot.resolve("protected")
        protectedDir.deleteRecursively()
        val outputFile = outputRoot.resolve(randomShellTemplateAssetName())
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val signingDigest = releaseSigningCertificateDigest()
        val plainDigest = input.sha256Hex()
        val secret = shellTemplateKey() + ":VDSP3:" + signingDigest + ":" + shellTemplatePackageName + ":" + guardNativeKeyShare() + ":" + plainDigest
        val password = secret.toCharArray()
        val keySpec = PBEKeySpec(password, salt, shellTemplateKdfIterations, 256)
        val rootKey = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded
        try {
            outputFile.parentFile.mkdirs()
            val chunks = input.asList().chunked(shellTemplateChunkSize).mapIndexed { index, bytes ->
                val plain = bytes.toByteArray()
                val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val chunkKey = hkdfSha256(rootKey, salt, "shell-template-v3:chunk:$index:${plain.size}:$plainDigest".toByteArray(Charsets.UTF_8), 32)
                try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(chunkKey, "AES"), GCMParameterSpec(128, nonce))
                    cipher.updateAAD((String(shellTemplateAad(signingDigest), Charsets.UTF_8) + ":$index:${plain.size}:$plainDigest").toByteArray(Charsets.UTF_8))
                    nonce to cipher.doFinal(plain)
                } finally {
                    Arrays.fill(chunkKey, 0)
                }
            }
            val output = ByteArrayOutputStream().apply {
                write(shellTemplateMagic)
                write(salt)
                val digestBytes = plainDigest.toByteArray(Charsets.US_ASCII)
                writeInt32(digestBytes.size)
                write(digestBytes)
                writeInt32(shellTemplateChunkSize)
                writeInt32(chunks.size)
                chunks.forEach { (nonce, encrypted) ->
                    write(nonce)
                    writeInt32(encrypted.size)
                    write(encrypted)
                }
            }
            outputFile.writeBytes(output.toByteArray())
        } finally {
            keySpec.clearPassword()
            Arrays.fill(password, '\u0000')
            Arrays.fill(rootKey, 0)
        }
    }
}

android {
    namespace = "com.zfsn.visiodroidstudio"
    compileSdk = 36
    if (!vdsSkipNative) ndkVersion = androidNdkVersion
    defaultConfig {
        applicationId = "com.zww.chinawhisky.vdd.sdo"
        minSdk = 26
        // Android 10+ blocks executing ELF binaries extracted to app-writable dirs.
        // The self-hosted JDK/Gradle environment needs targetSdk 28, matching Termux-style IDEs.
        targetSdk = 28
        versionCode = 52
        versionName = "1.0.54"
        buildConfigField("String", "VDS_SIGNING_SHA256", "\"${releaseSigningCertificateDigest()}\"")
        buildConfigField("String", "MARIADB_RUNTIME_URL", "\"$mariadbRuntimeUrlLiteral\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += "arm64-v8a"
        }
        if (!vdsSkipNative) {
            externalNativeBuild {
                cmake {
                    arguments += listOf(
                        "-DANDROID_STL=c++_shared",
                        "-DVDS_PROOT_EXPORT_DIR=${layout.buildDirectory.dir("generated/prootNative").get().asFile.absolutePath}",
                    )
                }
            }
        }
        // 开启ART预编译优化支持
        manifestPlaceholders["profileable"] = "true"
    }
   signingConfigs {
     create("release") {
         val material = if (isReleaseOrProductionBuild) releaseSigningMaterial() else mapOf(
             "VDS_RELEASE_STORE_FILE" to debugKeystoreFile().path,
             "VDS_RELEASE_STORE_PASSWORD" to "123456",
             "VDS_RELEASE_KEY_ALIAS" to "123456",
             "VDS_RELEASE_KEY_PASSWORD" to "123456"
         )
         storeFile    = file(material.getValue("VDS_RELEASE_STORE_FILE"))
         storeType    = "pkcs12"
         storePassword = material.getValue("VDS_RELEASE_STORE_PASSWORD")
         keyAlias      = material.getValue("VDS_RELEASE_KEY_ALIAS")
         keyPassword   = material.getValue("VDS_RELEASE_KEY_PASSWORD")
        enableV1Signing = true
        enableV2Signing = true
        enableV3Signing = false
    }
}

// AndroidIDE can restore Gradle state while an intermediate .flat resource
// output is missing. Force the release merge to regenerate those outputs.
tasks.matching { it.name == "mergeReleaseResources" }.configureEach {
    outputs.upToDateWhen { false }
}


     testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled   = true
            isShrinkResources = true
            signingConfig     = signingConfigs.getByName("release")
            // 核心优化：开启ART预编译支持，不影响包安全性
            isProfileable = true
            // Release remains non-debuggable independently of code shrinking.
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = true
        }
    }

    // 正式包必须保持单 APK 输出，避免手机端 IDE 安装到缺少 base 资源的 split 产物。
    bundle {
        language { enableSplit = false }
        density  { enableSplit = false }
        abi      { enableSplit = false }
    }

    splits {
        abi {
            isEnable = false
        }
    }

    if (!vdsSkipNative) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = androidCmakeVersion
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            // 核心优化：Kotlin编译强优化，减少运行时JIT解释开销
            freeCompilerArgs.addAll(
                "-Xno-param-assertions",
                "-Xno-call-assertions",
                "-Xno-receiver-assertions",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
                "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
            )
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // 可视化设计器已移除；避免旧的 Craft.js/GrapesJS 资源进入 APK。
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:shell-source:visual"
    }
    sourceSets {
        getByName("main") {
            java.srcDir("../features/terminal/src/main/java")
            assets.srcDir("../features/terminal/src/main/assets")
            assets.srcDir(layout.buildDirectory.dir("generated/protected-shell-template/assets"))
            assets.srcDir(generatedTerminalLicenseAssets)
            jniLibs.setSrcDirs(listOf(generatedBundledJniLibs))
        }
        if (!vdsSkipNative) {
            getByName("debug").jniLibs.srcDir(generatedProotJniLibs.map { it.dir("Debug") })
            getByName("release").jniLibs.srcDir(generatedProotJniLibs.map { it.dir("Release") })
        }
    }
    packaging {
    resources {
        excludes += setOf(
            "META-INF/LICENSE.md",
            "META-INF/NOTICE.md",
            "META-INF/DEPENDENCIES",
            "META-INF/*.kotlin_module",
            "assets/shell-source/**"
        )
    }
    // 替代 AndroidManifest 里的 android:extractNativeLibs
    jniLibs {
        useLegacyPackaging = true
        keepDebugSymbols += "**/libvds_node_embed.so"
        keepDebugSymbols += "**/libproot.so"
        keepDebugSymbols += "**/libloader.so"
        excludes += setOf(
            "**/libvds_idesetup.so",
            "**/libtermux-bootstrap.so",
        )
        // terminal-emulator also ships an old 4 KB-aligned libtermux. Prefer
        // the locally rebuilt 16 KB-compatible library when duplicate paths merge.
        pickFirsts += "**/libtermux.so"
    }
}

}

val prepareBundledJniLibs by tasks.registering(Sync::class) {
    from(layout.projectDirectory.dir("src/main/jniLibs"))
    include("**/libaapt2.so")
    include("**/libphp-8.2.8.so")
    into(generatedBundledJniLibs)
}

tasks.matching {
    it.name.startsWith("merge") &&
        (it.name.endsWith("JniLibFolders") || it.name.endsWith("NativeLibs"))
}.configureEach {
    dependsOn(prepareBundledJniLibs)
}

// terminal-emulator:v0.118.3 contains a 4 KB-aligned libtermux.so. The
// CMake target above is rebuilt with 16 KB max page size, but AGP's
// pickFirsts selection is not deterministic when both files have the same
// path. Replace the merged copy explicitly after AGP has finished merging.
tasks.matching {
    it.name == "mergeDebugNativeLibs" || it.name == "mergeReleaseNativeLibs"
}.configureEach {
    doLast {
        val variant = name.removePrefix("merge").removeSuffix("NativeLibs")
        val mergedRoot = layout.buildDirectory
            .dir("intermediates/merged_native_libs/${variant.lowercase()}/$name/out/lib")
            .get().asFile
        val rebuilt = fileTree(layout.buildDirectory.dir("intermediates/cxx")).matching {
            include("**/obj/**/libtermux.so")
        }.files
        check(rebuilt.isNotEmpty()) {
            "The locally rebuilt 16 KB-compatible libtermux.so was not produced"
        }
        rebuilt.groupBy { it.parentFile.name }.forEach { (abi, candidates) ->
            val source = candidates.maxBy { it.lastModified() }
            val target = File(mergedRoot, "$abi/libtermux.so")
            target.parentFile.mkdirs()
            source.copyTo(target, overwrite = true)
        }
    }
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(encryptProtectedShellTemplate, "prepareTerminalLicenseAssets")
}

val validateBundledAapt2 by tasks.registering {
    val bundledAapt2 = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libaapt2.so")
    inputs.file(bundledAapt2)
    doLast {
        val file = bundledAapt2.asFile
        check(file.isFile && file.length() > 20L) {
            "Missing bundled AAPT2: ${file.path}"
        }
        val header = file.inputStream().use { input -> ByteArray(20).also { input.readNBytes(it, 0, it.size) } }
        check(
            header[0] == 0x7f.toByte() && header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[4] == 2.toByte() && header[5] == 1.toByte()
        ) { "AAPT2 must be a 64-bit little-endian ELF" }
        val machine = (header[18].toInt() and 0xff) or ((header[19].toInt() and 0xff) shl 8)
        check(machine == 183) { "AAPT2 must target AArch64" }
    }
}

val validateBundledPhp by tasks.registering {
    val bundledPhp = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libphp-8.2.8.so")
    inputs.file(bundledPhp)
    doLast {
        val file = bundledPhp.asFile
        check(file.isFile && file.length() > 20L) {
            "Missing bundled PHP executable: ${file.path}"
        }
        val header = file.inputStream().use { input ->
            ByteArray(20).also { input.readNBytes(it, 0, it.size) }
        }
        check(
            header[0] == 0x7f.toByte() && header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[4] == 2.toByte() && header[5] == 1.toByte()
        ) { "PHP must be a 64-bit little-endian ELF" }
        val machine = (header[18].toInt() and 0xff) or ((header[19].toInt() and 0xff) shl 8)
        check(machine == 183) { "PHP must target AArch64" }
    }
}

listOf("Debug", "Release").forEach { variantName ->
    tasks.matching {
        it.name == "merge${variantName}NativeLibs" || it.name == "package$variantName"
    }.configureEach {
        dependsOn(validateBundledAapt2, validateBundledPhp)
    }
}

val prepareTerminalLicenseAssets by tasks.registering(Sync::class) {
    into(generatedTerminalLicenseAssets.map { it.dir("licenses") })
    from(rootProject.file("XED_TERMINAL_LICENSE.md"))
    from(rootProject.file("LICENSES"))
    from(rootProject.file("LICENSES_ZH/MariaDB-GPL-2.0-only-zh.txt")) {
        rename { "mariadb-GPL-2.0-only-zh.txt" }
    }
    from(rootProject.file("NOTICE_LICENSES"))
    from(rootProject.file("LICENSES_ZH")) {
        include(
            "Apache-2.0-zh.txt", "MIT-zh.txt", "BSD-2-Clause-zh.txt", "BSD-3-Clause-zh.txt",
            "GPL-2.0-zh.txt", "GPL-3.0-zh.txt", "LGPL-2.1-zh.txt", "LGPL-3.0-zh.txt", "PHP-3.01-zh.txt",
            "EPL-1.0-zh.txt",
        )
    }
    from(rootProject.file("LICENSES/GPL-2.0-or-later.txt")) {
        rename { "GPL-2.0.txt" }
    }
    from(rootProject.file("LICENSES/GPL-3.0-only.txt")) {
        rename { "GPL-3.0.txt" }
    }
    from(rootProject.file("LICENSES/LGPL-3.0-or-later.txt")) {
        rename { "LGPL-3.0.txt" }
    }
}

if (!vdsSkipNative) {
    listOf("Debug", "Release").forEach { variantName ->
        val copyTaskName = "copy${variantName}ProotExecutables"
        val copyTask = tasks.register<Sync>(copyTaskName) {
            dependsOn("externalNativeBuild$variantName")
            from(layout.buildDirectory.dir("generated/prootNative/$variantName/arm64-v8a"))
            include("libproot.so", "libloader.so")
            duplicatesStrategy = DuplicatesStrategy.FAIL
            into(generatedProotJniLibs.map { it.dir("$variantName/arm64-v8a") })
        }
        tasks.matching {
            it.name == "merge${variantName}JniLibFolders" || it.name == "merge${variantName}NativeLibs" || it.name == "package$variantName"
        }.configureEach { dependsOn(copyTask) }
    }
}

aboutLibraries {
    export {
        excludeFields.add("generated")
    }
}

baselineProfile {
    saveInSrc = true
    // Profiles are generated explicitly on a device; normal builds stay device-independent.
    automaticGenerationDuringBuild = false
}

dependencies {
    baselineProfile(project(":baselineprofile"))
    implementation(project(":core:resources"))
    implementation(project(":core:components"))
    implementation(project(":features:terminal:link2symlink"))
    implementation(project(":features:terminal:xed-cli"))
    // ── AndroidX 核心 ────────────────────────────────────────────────────────
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    // Yalantis uCrop：成熟的原生裁剪流程，提供明确的取消/确认操作。
    implementation("com.github.Yalantis:uCrop:2.2.10")
    releaseImplementation("androidx.legacy:legacy-support-v4:1.0.0")
    releaseImplementation("androidx.recyclerview:recyclerview:1.2.0")
    releaseImplementation("androidx.multidex:multidex:2.0.1")
    releaseImplementation("androidx.cardview:cardview:1.0.0")
    releaseImplementation("androidx.constraintlayout:constraintlayout:2.0.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    // 1.10.0+ 提供 LocalActivity（LSP 设置页安装/更新按钮需要当前 Activity）
    implementation("androidx.activity:activity-compose:1.11.0")
    // ── Jetpack Compose BOM 统一版本管理 ────────────────────────────────────
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.5.0-alpha07")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.foundation:foundation-layout")
    implementation(libs.vico.compose.m3)
    implementation(libs.lottie.compose)
    // 核心优化：Compose动画官方预编译优化库，直接解决JIT首卡
    implementation("androidx.compose.animation:animation")
    implementation("androidx.dynamicanimation:dynamicanimation:1.1.0-alpha03")
    implementation("androidx.compose.runtime:runtime-tracing:1.0.0")
    // Material 组件库：LSP 状态色（greenStatus / yellowStatus / warningSurface）
    // 通过 MaterialColors.harmonizeWithPrimary 与主题基色调和，与 Xed-Editor 行为一致
    implementation("com.google.android.material:material:1.13.0")
    // ── Markdown 文档渲染 ─────────────────────────────────────────────────────
    // Markwon 是成熟的 Android Markdown 渲染库，支持标题、列表、表格、代码块和链接。
    implementation("io.noties.markwon:core:4.6.2")
    implementation("io.noties.markwon:ext-tables:4.6.2")

    // 👇 你要求新加的 profileinstaller（必须有，baseline 才生效）
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // ── 图片加载 ─────────────────────────────────────────────────────────────
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    // AndroidSVG：LSP hover / 文档中内嵌 SVG（data: base64）图片渲染，
    // 以及 Icon.SvgIcon 的 toDrawable() 实现
    implementation("com.caverock:androidsvg-aar:1.4")
    releaseImplementation("com.github.bumptech.glide:glide:3.7.0")
    // ── 媒体播放 (ExoPlayer / Media3) ─────────────────────────────────────
    implementation("androidx.media3:media3-exoplayer:1.11.0")
    implementation("androidx.media3:media3-ui:1.11.0")
    // ── JSON ─────────────────────────────────────────────────────────────────
    implementation("com.google.code.gson:gson:2.11.0")
    releaseImplementation("com.googlecode.android-query:android-query:0.25.9")
    // ── 代码编辑器 ───────────────────────────────────────────────────────────
    // soraX vendored 内核，替代 io.github.rosemoe:editor:0.24.5。
    // editor-lsp 依赖 soraX fork 独有的 pull-based provider API
    // （DiagnosticProvider / HighlightTextProvider / InlayHintProvider），
    // 这些符号在已发布的 aar 中不存在，因此内核必须以源码模块方式引入。
    implementation(project(":soraX:editor"))
    implementation(project(":soraX:oniguruma-native"))
    // ── LSP（Language Server Protocol）───────────────────────────────────────
    implementation(project(":soraX:editor-lsp"))
    implementation(libs.lsp4j)
    // LspRegistry 使用 @ApiStatus.Internal 标注内部 API
    implementation("org.jetbrains:annotations:23.0.0")
    // ── Xed terminal foundation ──────────────────────────────────────────────
    implementation("com.github.termux.termux-app:terminal-emulator:v0.118.3")
    implementation("com.github.termux.termux-app:terminal-view:v0.118.3")
    // ── 压缩 / 解压 ──────────────────────────────────────────────────────────
    implementation("org.apache.commons:commons-compress:1.27.0")
    implementation("org.tukaani:xz:1.9")
    // ── DocumentFile ─────────────────────────────────────────────────────────
    implementation("androidx.documentfile:documentfile:1.0.1")
    // ── 脚本引擎 ─────────────────────────────────────────────────────────────
    implementation("org.apache-extras.beanshell:bsh:2.0b6")
    implementation("org.luaj:luaj-jse:3.0.1")
    implementation("org.mozilla:rhino:1.7.15")
    // Janino 3.1.12 — 轻量 Java 编译器/表达式求值引擎（VDS.runCode 内联编译）
    implementation("org.codehaus.janino:janino:3.1.12")
    // dalvik-dx 14.0.0_r21 — 运行时 class → DEX 转换（Janino 动态执行链路）
    // 不使用 com.android.tools:r8，因为把 R8 作为 app 运行时依赖会导致
    // Release 构建期 R8 处理自身 jar 时崩溃（内部 NPE）。
    implementation("com.jakewharton.android.repackaged:dalvik-dx:14.0.0_r21")
    // ── mXparser 数学表达式解析引擎 ──────────────────────────────────────────
    // 纯词法树/AST 算法，零反射，零字节码生成，完全兼容 Android ART
    implementation("org.mariuszgromada.math:MathParser.org-mXparser:6.1.1")
    // ── Apache Commons JEXL3 脚本引擎 ────────────────────────────────────────
    // Apache 官方出品，基于 AST 抽象语法树纯解释执行，语法极像 JS（ES5 子集）
    // 零字节码生成，零 DEX 热加载，完全兼容 Android ART
    implementation("org.apache.commons:commons-jexl3:3.3")
    // ── JUEL（Java Unified EL）表达式引擎 ────────────────────────────────────
    // 标准 Java 统一表达式语言（JSR-341）独立实现，纯 AST 树解析与反射读取，无动态编译
    // juel-api：javax.el.* 接口；juel-impl：ExpressionFactoryImpl 实现；juel-spi：自动服务注册
    implementation("de.odysseus.juel:juel-api:2.2.7")
    implementation("de.odysseus.juel:juel-impl:2.2.7")
    implementation("de.odysseus.juel:juel-spi:2.2.7")
    // ── Thymeleaf HTML 模板引擎 ────────────────────────────────────────────────
    // 纯 Java 字符串 + DOM 树解析，零字节码生成，完全兼容 Android ART
    implementation("org.thymeleaf:thymeleaf:3.1.3.RELEASE") {
        // Javassist 仅用于 Java 9 模块代理，Android ART 不支持 java.lang.Module，
        // 排除后完全不影响 Thymeleaf 字符串/DOM 模板渲染功能。
        exclude(group = "org.javassist", module = "javassist")
    }
    // Thymeleaf 依赖的 OGNL 表达式库（th:* 表达式求值核心）
    implementation("ognl:ognl:3.4.3")
    // Thymeleaf 依赖的 attoparser（HTML/XML DOM 解析器）
    implementation("org.attoparser:attoparser:2.0.7.RELEASE")
    // Thymeleaf 依赖的 unbescape（HTML 转义/反转义）
    implementation("org.unbescape:unbescape:1.1.6.RELEASE")
    // SLF4J（Thymeleaf 日志门面，nop 实现避免引入 logback 等重型依赖）
    implementation("org.slf4j:slf4j-nop:2.0.13")
    // ── Liqp Liquid 模板引擎 ─────────────────────────────────────────────────
    // 纯 Java + ANTLR 词法/语法解析，零字节码生成，完全兼容 Android ART
    // 排除可选依赖：snakeyaml-engine（仅用于 YAML 数据源，模板渲染不需要）、
    //              jackson-dataformat-yaml（同理）。Jackson core 保留供 JSON 渲染使用。
    implementation("nl.big-o:liqp:0.9.2.3") {
        exclude(group = "org.snakeyaml", module = "snakeyaml-engine")
        exclude(group = "com.fasterxml.jackson.dataformat", module = "jackson-dataformat-yaml")
    }
    // ANTLR 4 运行时（Liqp 解析器依赖，显式声明确保版本一致）
    implementation("org.antlr:antlr4-runtime:4.13.2")
    // ── Apache FreeMarker 模板引擎 ────────────────────────────────────────────
    // 纯 Java FTL 解析与渲染，零依赖，零字节码生成，完全兼容 Android ART
    // 支持 ${var}、<#if>/<#list>/<#assign>/<#macro> 指令、内建函数、空值处理等完整 FTL 语法
        // ── Apache FreeMarker 模板引擎（GAE 沙盒版）────────────────────────────────
    // ⚠ 必须用 freemarker-gae 而非 freemarker：
    //   标准版内部 TemplateNodeModel 接口继承了 javax.swing.tree.TreeNode，
    //   Android ART 没有 Swing，类加载时直接抛 NoClassDefFoundError。
    //   freemarker-gae 是官方专为受限 JVM（GAE/Android）裁剪的变体，去掉了全部
    //   Swing/AWT 依赖，FTL 模板渲染功能完整保留，完全兼容 Android ART。
    implementation("org.freemarker:freemarker-gae:2.3.34")
    // ── AndroidJSEngine（Google V8 沙盒） ─────────────────────────────────────
// Chrome V8 沙盒引擎（最新稳定版）
implementation("androidx.javascriptengine:javascriptengine:1.1.0")

// Guava（ListenableFuture 等，最新稳定版）
implementation("com.google.guava:guava:33.6.0-android")

    // ── OkHttp ───────────────────────────────────────────────────────────────
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("commons-net:commons-net:3.11.1")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("androidx.browser:browser:1.9.0")
    implementation("com.github.zafarkhaja:java-semver:0.10.2")
    implementation("com.blankj:utilcodex:1.31.1") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-android-extensions-runtime")
    }
    implementation("io.github.z4kn4fein:semver:3.1.0")
    // ── EditorConfig（.editorconfig 解析）─────────────────────────────────────
    // 与上游 libs.versions.toml 的 ec4jCore = "1.2.0" 一致。
    // 用途：读取项目 .editorconfig 的 indent_style / indent_size / tab_width /
    // end_of_line / insert_final_newline / trim_trailing_whitespace / charset，
    // 其中后两项直接决定 LSP formatting 请求的 FormattingOptions。
    implementation("org.ec4j.core:ec4j-core:1.2.0")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    ksp("androidx.room:room-compiler:2.7.2")
    // ── Google apksig ────────────────────────────────────────────────────────
    implementation("com.android.tools.build:apksig:8.13.2")
    // ── BouncyCastle ─────────────────────────────────────────────────────────
    implementation("org.bouncycastle:bcprov-jdk15to18:1.78")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.78")
    // ── compose-code-editor ──────────────────────────────────────────────────
    implementation("com.github.qawaz:compose-code-editor:2.0.3")
    // ── 开源 Compose 调色板（替换旧的自绘取色器）─────────────────────────────
    implementation("com.github.skydoves:colorpicker-compose:1.1.2")
    // ── Sora Editor TextMate 语法高亮 ─────────────────────────────────────────
    implementation(project(":soraX:language-textmate"))
    // 核心库脱糖支持
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.4")
    // ── 测试 ─────────────────────────────────────────────────────────────────
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("io.modelcontextprotocol:kotlin-sdk-client:0.14.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    // ── WebView 暗色模式支持（WebSettingsCompat / WebViewFeature）────────────
implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")


    // ── External AI assistant integration ───────────────────────────────────
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose-android:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.7")
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("com.google.dagger:hilt-android:2.57.2")
    ksp("com.google.dagger:hilt-android-compiler:2.57.2")
    implementation("androidx.hilt:hilt-lifecycle-viewmodel-compose:1.3.0")
    implementation("androidx.hilt:hilt-navigation-compose:1.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.ktor:ktor-client-core:3.4.3")
    implementation("io.ktor:ktor-client-cio:3.4.3")
    implementation("io.ktor:ktor-client-content-negotiation:3.4.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.4.3")
    implementation("io.ktor:ktor-server-cio:3.4.3")
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.14.0")
    implementation("com.mikepenz:multiplatform-markdown-renderer-android:0.39.2")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3-android:0.39.2")
    implementation("com.mikepenz:multiplatform-markdown-renderer-code:0.39.2")
    implementation("com.mikepenz:aboutlibraries-core:13.2.1")
    implementation("com.mikepenz:aboutlibraries-compose-m3:13.2.1")
    // Koog Agent 目标架构坐标：ai.koog:koog-agents + ai.koog:agents-features-memory。
    // Android Code Studio release 构建对新工具链较敏感，本版本先内置兼容的 Agent 工具循环。

}