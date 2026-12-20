package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeModulePackagingSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir")))

    @Test
    fun generatedShellWiresFixedNativeModuleAndAbiFilters() {
        val generator = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        assertTrue(generator.contains("syncNativeModule(projectDir, generatedDir, effectiveConfig, effectiveNativeAbis)"))
        assertTrue(generator.contains("LOCAL_MODULE := vdsuser"))
        assertTrue(generator.contains("vds_user_bridge.cpp"))
        assertTrue(generator.contains("vds_handle"))
        assertTrue(generator.contains("vdsNativeAbis"))
    }

    @Test
    fun nativeModuleUsesRegisterNativesAndAlwaysWritesExportsMap() {
        val generator = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        val bridgeSourceFile = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/nativebridge/NativeJniBridgeSource.kt")
        val rules = File(root, "src/main/assets/shell-source/app/proguard-rules.pro").readText()

        assertTrue(bridgeSourceFile.isFile)
        val bridgeSource = bridgeSourceFile.readText()
        assertTrue(generator.contains("config.nativeSimpleProtectionEnabled"))
        assertTrue(generator.contains("RegisterNatives"))
        assertTrue(generator.contains("NativeJniBridgeSource.generate()"))
        assertTrue(bridgeSource.contains("extern \"C\" JNIEXPORT jint JNICALL JNI_OnLoad"))
        assertTrue(bridgeSource.contains("GetStringChars"))
        assertTrue(bridgeSource.contains("ReleaseStringChars"))
        assertTrue(bridgeSource.contains("env->NewString("))
        assertFalse(bridgeSource.contains("GetStringUTFChars"))
        assertFalse(bridgeSource.contains("NewStringUTF"))
        assertTrue(bridgeSource.contains("MAX_REQUEST_BYTES = 64 * 1024"))
        assertTrue(bridgeSource.contains("MAX_RESPONSE_BYTES = 256 * 1024"))
        assertTrue(bridgeSource.contains("catch (const std::exception&)"))
        assertTrue(bridgeSource.contains("catch (...)"))
        assertTrue(bridgeSource.contains("NATIVE_MODULE_CALL_FAILED"))
        assertFalse(generator.contains("Java_com_example_mycompose_shell_NativeModuleRuntime_callNative"))
        assertTrue(generator.contains("File(cppDir, \"vdsuser.exports.map\").writeText(vdsUserExportsMap())"))
        assertTrue(generator.contains("global: JNI_OnLoad;"))
        assertTrue(generator.contains("local: *;"))
        assertTrue(generator.contains("encryptedResourceMode || config.nativeSimpleProtectionEnabled"))
        assertTrue(rules.contains("com.example.mycompose.shell.NativeModuleRuntime"))
    }

    @Test
    fun generatedWebResourceJniOnLoadUsesStableCExportContract() {
        val generator = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        val nativeSource = generator.substringAfter("private fun nativeWebResourcesSource")

        assertTrue(nativeSource.contains("extern \"C\" JNIEXPORT jint JNICALL JNI_OnLoad"))
    }

    @Test
    fun nativeAndroidMkUsesExtractedBehaviorGenerator() {
        val generator = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()

        assertTrue(generator.contains("NativeAndroidMk.generateVdsUserBlock(selection, simpleProtectionEnabled)"))
        assertTrue(generator.contains("target.relativeTo(targetDir)"))
    }

    @Test
    fun nodeAndNativeAbisUseValidatedIntersectionBeforePackaging() {
        val generator = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        val builder = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/GradleProjectBuilder.kt").readText()
        val apkBuilder = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt").readText()

        assertTrue(generator.contains("resolveEffectiveNativeAbis"))
        assertTrue(generator.contains("NativeAbiSelection.resolve"))
        assertTrue(generator.contains("patchNativeAbiFilters(generatedDir, effectiveNativeAbis)"))
        assertTrue(generator.contains("patchGeneratedNodeAbis(generatedDir, effectiveNativeAbis)"))
        assertTrue(builder.contains("ShellSourceProjectGenerator.resolveEffectiveNativeAbis(context, config, phpOptions)"))
        assertTrue(builder.contains("NativePackagingLayout.verifyApk(target, effectiveNativeAbis, config.nativeModuleEnabled)"))
        assertTrue(apkBuilder.contains("NativePackagingLayout.verifyApk(signedApk, effectiveNativeAbis, config.nativeModuleEnabled)"))
        assertTrue(apkBuilder.contains("injectPhpRuntime(context, projectDir, unpackedDir, phpOptions, effectiveNativeAbis.single())"))
        assertFalse(builder.contains("NodeRuntimeManager.normalizePackagingAbis"))
    }

    @Test
    fun applicationMkLetsNdkBuildChooseDebugOrReleaseOptimization() {
        val embedded = File(root, "src/main/assets/shell-source/app/src/main/cpp/Application.mk").readText()
        val standalone = TestLayout.resolve("../../../standalone-shell/shell-source-standalone/shell/app/src/main/cpp/Application.mk").readText()

        assertFalse(embedded.contains("APP_OPTIM := release"))
        assertFalse(standalone.contains("APP_OPTIM := release"))
    }

    @Test
    fun nativeModuleShellModeIsRejectedBeforeBuildAndInsideBackgroundManager() {
        val screen = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuildScreen.kt").readText()
        val manager = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/BackgroundBuildManager.kt").readText()
        val validation = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/NativeBuildValidation.kt").readText()

        assertTrue(validation.contains("原生模块仅支持编译打包"))
        assertTrue(validation.contains("nativeModuleEnabled"))
        assertTrue(validation.contains("ApkPackagingMode.SHELL"))
        assertTrue(screen.contains("validateNativeBuildMode(effectiveConfig, runPackagingMode)"))
        assertTrue(screen.contains("Toast.makeText(context, nativeBuildError"))
        assertTrue(manager.contains("validateNativeBuildMode(request.effectiveConfig, request.packagingMode)"))
        assertTrue(manager.indexOf("validateNativeBuildMode(request.effectiveConfig, request.packagingMode)") < manager.indexOf("scope.launch"))
    }

    @Test
    fun terminalNativeLibraryIsRebuiltForSixteenKbPagesAndWinsAgpMerge() {
        val cmake = File(root, "src/main/cpp/CMakeLists.txt").readText()
        val source = File(root, "src/main/cpp/termux.c")
        val gradle = File(root, "build.gradle.kts").readText()

        assertTrue(source.isFile)
        assertTrue(cmake.contains("add_library(termux SHARED termux.c)"))
        assertTrue(cmake.contains("-Wl,-z,max-page-size=16384"))
        assertTrue(cmake.contains("-Wl,-z,common-page-size=16384"))
        assertTrue(gradle.contains("mergeDebugNativeLibs"))
        assertTrue(gradle.contains("locally rebuilt 16 KB-compatible libtermux.so"))
        assertTrue(gradle.contains("source.copyTo(target, overwrite = true)"))
    }
}
