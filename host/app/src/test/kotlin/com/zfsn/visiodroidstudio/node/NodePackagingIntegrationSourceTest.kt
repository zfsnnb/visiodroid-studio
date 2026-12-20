package com.zfsn.visiodroidstudio.node

import com.zfsn.visiodroidstudio.ShellSourceProjectGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.zfsn.visiodroidstudio.TestLayout

class NodePackagingIntegrationSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").isDirectory) dir else File(dir, "app")
    }

    private fun mainSource(relativePath: String): String = File(appRoot, "src/main/$relativePath").readText()

    private fun standaloneSource(fileName: String): String {
        val repositoryRoot = appRoot.parentFile.parentFile.parentFile
        return TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/$fileName").readText()
    }

    private fun repositoryFile(relativePath: String): String {
        val repositoryRoot = appRoot.parentFile.parentFile.parentFile
        return File(repositoryRoot, relativePath).readText()
    }

    @Test
    fun generatedNodeAbiPatchReplacesOldBlockAndAppendsValidMultiAbiKotlinDsl() {
        val source = """
            plugins {
                id("com.android.application")
            }

            // VDS_NODE_ABIS_START
            android.defaultConfig.ndk.abiFilters += listOf("x86_64")
            // VDS_NODE_ABIS_END

            android {
                namespace = "com.example.shell"
            }
        """.trimIndent()

        val patched = ShellSourceProjectGenerator.applyNodeAbisToBuildGradle(
            source,
            listOf("arm64-v8a", "armeabi-v7a")
        )

        assertEquals(
            """
                plugins {
                    id("com.android.application")
                }

                android {
                    namespace = "com.example.shell"
                }

                // VDS_NODE_ABIS_START
                android.defaultConfig.ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
                // VDS_NODE_ABIS_END
            """.trimIndent() + "\n",
            patched
        )
        assertFalse(patched.contains("listOf(\"x86_64\")"))
    }

    @Test
    fun generatedNodeAbiPatchIsIdempotent() {
        val source = """
            android {
                namespace = "com.example.shell"
            }
        """.trimIndent()

        val once = ShellSourceProjectGenerator.applyNodeAbisToBuildGradle(source, listOf("arm64-v8a"))
        val twice = ShellSourceProjectGenerator.applyNodeAbisToBuildGradle(once, listOf("arm64-v8a"))

        assertEquals(once, twice)
        assertEquals(1, "// VDS_NODE_ABIS_START".toRegex().findAll(twice).count())
        assertTrue(twice.endsWith("// VDS_NODE_ABIS_END\n"))
    }

    @Test
    fun bothPackagingModesUseSharedCleanupAndZipVerification() {
        val apkBuilder = mainSource("kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt")
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        val gradleBuilder = mainSource("kotlin/com/zfsn/visiodroidstudio/GradleProjectBuilder.kt")

        assertTrue(apkBuilder.contains("NodePackagingLayout.resetRuntimeAssets(target)"))
        assertTrue(apkBuilder.contains("NodePackagingLayout.removeAssetNativeLibraryCopies(target)"))
        assertTrue(apkBuilder.contains("NodePackagingLayout.verifyPreparedLayout(target, nativeRoot, selectedAbis)"))
        assertTrue(apkBuilder.contains("NodePackagingLayout.cleanDisabledRuntime"))
        assertTrue(apkBuilder.contains("NodePackagingLayout.verifyApk(signedApk"))
        assertTrue(apkBuilder.contains("expectedNativeRoot = File(unpackedDir, \"lib\")"))
        assertFalse(apkBuilder.contains("pruneNativeLibrariesToSelectedAbis"))

        assertTrue(sourceGenerator.contains("NodePackagingLayout.resetRuntimeAssets(target)"))
        assertTrue(sourceGenerator.contains("NodePackagingLayout.removeAssetNativeLibraryCopies(target)"))
        assertTrue(sourceGenerator.contains("NodePackagingLayout.verifyPreparedLayout(target, jniLibs, selectedAbis)"))
        assertTrue(sourceGenerator.contains("NodePackagingLayout.cleanDisabledRuntime"))
        assertTrue(sourceGenerator.contains("// VDS_NODE_ABIS_START"))
        assertTrue(sourceGenerator.contains("android.defaultConfig.ndk.abiFilters += listOf("))
        assertTrue(sourceGenerator.contains("// VDS_NODE_ABIS_END"))
        assertTrue(gradleBuilder.contains("NodePackagingLayout.verifyApk(target"))
        assertTrue(gradleBuilder.contains("expectedNativeRoot = File(buildProject, \"app/src/main/jniLibs\")"))

        val runtimeManager = mainSource("kotlin/com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt")
        assertTrue(runtimeManager.contains("NodePackagingLayout.requireIdenticalFiles(packagingSource, target)"))
        assertTrue(runtimeManager.contains("NodeNativeLibraryStripper.strippedLibrary(context, source, selectedAbi)"))

        val stripper = mainSource("kotlin/com/zfsn/visiodroidstudio/node/NodeNativeLibraryStripper.kt")
        assertTrue(stripper.contains("Files.createTempFile"))
        assertTrue(stripper.contains("atomicReplace("))
        assertTrue(stripper.contains("targetHash"))

        val embeddedGradle = mainSource("assets/shell-source/app/build.gradle.kts")
        assertTrue(embeddedGradle.contains("**/libnode.so"))
        assertTrue(embeddedGradle.contains("**/libc++_shared.so"))
    }

    @Test
    fun compileSuccessMessageOmitsInternalNodeLayoutReport() {
        val gradleBuilder = mainSource("kotlin/com/zfsn/visiodroidstudio/GradleProjectBuilder.kt")
        val apkBuilder = mainSource("kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt")
        assertTrue(gradleBuilder.contains("BuildResult(true, \"Gradle 编译打包成功\", target)"))
        assertFalse(gradleBuilder.contains("Node 布局："))
        assertFalse(apkBuilder.contains("Node 布局："))
    }

    @Test
    fun oldApksAreDeletedOnlyAfterTheNewApkPassesAllVerification() {
        val apkBuilder = mainSource("kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt")
        val captureOldOutputs = apkBuilder.indexOf("val previousApks = outputDir.listFiles")
        val signNewOutput = apkBuilder.indexOf("signApk(context, projectDir, unsignedApk, signedApk")
        val verifyNodeLayout = apkBuilder.indexOf("NodePackagingLayout.verifyApk(signedApk")
        val deleteOldOutputs = apkBuilder.indexOf("previousApks.forEach")

        assertTrue(captureOldOutputs >= 0)
        assertTrue(captureOldOutputs < signNewOutput)
        assertTrue(signNewOutput < verifyNodeLayout)
        assertTrue(verifyNodeLayout < deleteOldOutputs)
    }

    @Test
    fun selectedAbiComesOnlyFromApplicationSettings() {
        val buildScreen = mainSource("kotlin/com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        val stateInitializer = buildScreen.substringAfter("var selectedRuntimeAbis by remember").substringBefore("var installedNodeAbis")
        val buildPrefsSave = buildScreen.substringAfter("val prefsEditor = prefs.edit()").substringBefore("prefsEditor.apply()")

        assertTrue(stateInitializer.contains("appSettings.getString(KEY_RUNTIME_SELECTED_ABIS"))
        assertFalse(stateInitializer.contains("prefs.getString(KEY_RUNTIME_SELECTED_ABIS"))
        assertFalse(buildPrefsSave.contains("KEY_RUNTIME_SELECTED_ABIS"))
    }

    @Test
    fun shellLoadsLibnodeOnlyFromNativeLibraryDirectory() {
        val nodeProcesses = listOf(
            mainSource("assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/NodeProcess.kt"),
            standaloneSource("NodeProcess.kt")
        )
        val nodeHelpers = listOf(
            mainSource("assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/NodeServerHelper.kt"),
            standaloneSource("NodeServerHelper.kt")
        )
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")

        nodeProcesses.forEach { nodeProcess ->
            assertTrue(nodeProcess.contains("File(applicationInfo.nativeLibraryDir, \"libnode.so\")"))
            assertFalse(nodeProcess.contains("bundledLibnode"))
            assertFalse(nodeProcess.contains("node-runtime/bin/"))
            assertTrue(nodeProcess.contains("Process.killProcess(Process.myPid())"))
        }
        nodeHelpers.forEach { nodeHelper ->
            assertTrue(nodeHelper.contains(".vds-node-runtime-ready"))
            assertFalse(nodeHelper.contains("File(target, \"bin/\$abi/libnode.so\")"))
        }
        assertTrue(sourceGenerator.contains(".vds-node-runtime-ready"))
        assertTrue(sourceGenerator.contains("File(applicationInfo.nativeLibraryDir, \"libnode.so\")"))
    }

    @Test
    fun nodeShellSupportUsesGeneratedTemplateBeforeAssetFallback() {
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        assertTrue(sourceGenerator.contains("copyGeneratedOrTemplateAssetFile"))
        assertTrue(sourceGenerator.contains("generated.canonicalFile == target.canonicalFile"))
        assertTrue(sourceGenerator.contains("File(generatedDir, assetPath.removePrefix(\"\$TEMPLATE_ASSET_DIR/\"))"))
        assertFalse(sourceGenerator.contains("copyTemplateAssetFile(context, \"\$TEMPLATE_ASSET_DIR/\$shellSourcePath/NodeProcess.kt\""))
    }

    @Test
    fun fallbackNodeProcessKillsItsDedicatedProcessOnDestroy() {
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        val fallback = sourceGenerator
            .substringAfter("private fun nodeProcessSource()")
            .substringBefore("private fun nodeServerHelperSource()")

        assertTrue(fallback.contains("import android.os.Process"))
        assertTrue(
            fallback.contains(
                "stopping = true\n        started = false\n        super.onDestroy()\n        Process.killProcess(Process.myPid())"
            )
        )
    }

    @Test
    fun apkVerifierDoesNotClaimNodeStartSymbolValidation() {
        val layout = mainSource("kotlin/com/zfsn/visiodroidstudio/node/NodePackagingLayout.kt")
        assertFalse(layout.contains("node::Start"))
    }

    @Test
    fun shellGradleSettingsDoNotBindToAnAppPrivateTemporaryDirectory() {
        val gradleProperties = listOf(
            mainSource("assets/shell-source/gradle.properties"),
            mainSource("assets/shell-source/app/gradle.properties"),
            repositoryFile("standalone-shell/shell-source-standalone/shell/gradle.properties"),
            repositoryFile("standalone-shell/shell-source-standalone/shell/app/gradle.properties")
        )

        gradleProperties.forEach { properties ->
            assertFalse(properties.contains("-Djava.io.tmpdir=/data/data/"))
        }
    }

    @Test
    fun nativeBuildConfigurationIsLimitedToTheCompilerTemplate() {
        val embeddedGradle = mainSource("assets/shell-source/app/build.gradle.kts")
        val standaloneGradle = repositoryFile(
            "standalone-shell/shell-source-standalone/shell/app/build.gradle.kts"
        )

        assertTrue(embeddedGradle.contains("val vdsNdkVersion = providers.gradleProperty(\"vdsNdkVersion\")"))
        assertTrue(embeddedGradle.contains("ndkVersion = vdsNdkVersion"))
        assertTrue(embeddedGradle.contains("externalNativeBuild"))
        assertTrue(embeddedGradle.contains("path = file(\"src/main/cpp/Android.mk\")"))

        assertFalse(standaloneGradle.contains("vdsNdkVersion"))
        assertFalse(standaloneGradle.contains("ndkVersion"))
        assertFalse(standaloneGradle.contains("externalNativeBuild"))
        assertFalse(standaloneGradle.contains("path = file(\"src/main/cpp/Android.mk\")"))
        assertTrue(standaloneGradle.contains("keepDebugSymbols += setOf(\"**/libvdswebres.so\")"))
    }

    @Test
    fun missingShellTemplateFilesFailFastInsteadOfWritingStaleFallbacks() {
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        val templateCopy = sourceGenerator
            .substringAfter("private fun copyTemplateAssetFile")
            .substringBefore("private fun ensureGeneratedVdsNodeSupport")

        assertTrue(templateCopy.contains("throw IllegalStateException"))
        assertFalse(templateCopy.contains("target.writeText(fallbackSource)"))
    }

    @Test
    fun disabledNodeRuntimeRemovesGeneratedVdsNodeModule() {
        val sourceGenerator = mainSource("kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        val disabledBranch = sourceGenerator
            .substringAfter("if (config.projectType != ProjectType.NODEJS || !phpOptions.nodeIncludeRuntime)")
            .substringBefore("val selectedAbis")

        assertTrue(disabledBranch.contains("removeGeneratedVdsNodeBuildBlock(generatedDir)"))
        assertTrue(sourceGenerator.contains("internal fun removeVdsNodeBuildBlock"))
    }

    @Test
    fun nodeModuleRemovalPreservesEncryptedWebResourcesModule() {
        val source = """
            LOCAL_PATH := ${'$'}(call my-dir)

            include ${'$'}(CLEAR_VARS)
            LOCAL_MODULE := vdswebres
            LOCAL_SRC_FILES := native_web_resources.cpp
            include ${'$'}(BUILD_SHARED_LIBRARY)

            include ${'$'}(CLEAR_VARS)
            LOCAL_MODULE := vdsnode
            LOCAL_SRC_FILES := embedded_node.cpp
            include ${'$'}(BUILD_SHARED_LIBRARY)
        """.trimIndent()

        val result = ShellSourceProjectGenerator.removeVdsNodeBuildBlock(source)

        assertTrue(result.contains("LOCAL_MODULE := vdswebres"))
        assertFalse(result.contains("LOCAL_MODULE := vdsnode"))
        assertEquals(result, ShellSourceProjectGenerator.removeVdsNodeBuildBlock(result))
    }
}
