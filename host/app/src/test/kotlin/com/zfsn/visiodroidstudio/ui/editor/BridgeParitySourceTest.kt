package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.zfsn.visiodroidstudio.TestLayout

class BridgeParitySourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val editorBridge = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/AndroidBridge.kt").readText()
    private val previewScreen = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt").readText()
    private val nodeRuntimeManager = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt").readText()
    private val previewNodeProcess = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt").readText()
    private val apkBuilder = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt").readText()
    private val shellRoot = File(appRoot, "src/main/assets/shell-source/app")
    private val shellNodeProcess = File(shellRoot, "src/main/kotlin/com/example/mycompose/shell/NodeProcess.kt").readText()
    private val shellAndroidMk = File(shellRoot, "src/main/cpp/Android.mk").readText()
    private val shellMainActivity = File(shellRoot, "src/main/kotlin/com/example/mycompose/shell/MainActivity.kt").readText()
    private val standaloneShellMainActivity = listOf(
        TestLayout.resolve("../shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt"),
        TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt")
    ).map { it.canonicalFile }.first { it.isFile }.readText()

    @Test
    fun previewBridgeExposesPermissionAndPathApisUsedByPackagedShell() {
        listOf(
            "fun hasPermission(",
            "fun hasAllFilesAccess(",
            "fun openAllFilesAccessSettings(",
            "fun requestPermissions(",
            "fun requestStoragePermission(",
            "fun mkdirsInfo(",
            "fun writeFileInfo(",
            "fun deleteFileInfo(",
            "fun getExternalStorageRoot(",
            "fun getResolvedPath(",
            "fun saveFile("
        ).forEach { method ->
            assertTrue("AndroidBridge.kt should expose $method", editorBridge.contains(method))
        }
    }

    @Test
    fun previewInjectsShellAliasLikePackagedShell() {
        assertTrue(
            "PreviewScreen.kt should inject the Shell alias for VDS bridge parity",
            previewScreen.contains("addJavascriptInterface(bridge, \"Shell\")")
        )
    }

    @Test
    fun nodejsMobileRuntimeIsInstalledAndPackagedAsLibnode() {
        assertTrue(
            "NodeRuntimeManager.kt should recognize libnode.so from nodejs-mobile",
            nodeRuntimeManager.contains("fun libnodeFile(") && nodeRuntimeManager.contains("findNodejsMobileCoreLibrary")
        )
        assertTrue(
            "ApkBuilder.kt should inject libnode.so into APK native lib directories",
            apkBuilder.contains("NodeRuntimeManager.copyStandaloneNativeTripletTo(nativeRoot, context, selectedAbis)") &&
                nodeRuntimeManager.contains("libnodeFile(context, selectedAbi)")
        )
        assertTrue(
            "Shell NodeProcess.kt should fallback to embedded libnode runtime",
            shellNodeProcess.contains("EmbeddedNodeRuntime.start") && shellNodeProcess.contains("runEmbeddedNode")
        )
        assertTrue(
            "Shell Android.mk should build the JNI wrapper that calls libnode",
            shellAndroidMk.contains("LOCAL_MODULE := vdsnode") && shellAndroidMk.contains("vdsnode.cpp")
        )
    }

    @Test
    fun editorPreviewUsesEmbeddedNodejsMobileRuntime() {
        assertTrue(
            "Editor NodeProcess.kt should start preview and scripts through embedded libnode",
            previewNodeProcess.contains("NodeRuntimeManager.libnodeFile") && previewNodeProcess.contains("EmbeddedNodeRuntime.start")
        )
        assertTrue(
            "Editor NodeProcess.kt should use only embedded nodejs-mobile runtime",
            !previewNodeProcess.contains("ProcessBuilder") && !previewNodeProcess.contains("node-runtime/bin/node")
        )
    }

    @Test
    fun shellDisposableCleanupUsesComposableBridgeReference() {
        listOf(shellMainActivity, standaloneShellMainActivity).forEach { source ->
            assertTrue(
                "ShellScreen should keep a local bridgeRef for DisposableEffect cleanup",
                source.contains("var bridgeRef      by remember { mutableStateOf<AndroidBridge?>(null) }") &&
                    source.contains("bridgeRef = bridge") &&
                    source.contains("bridgeRef?.destroyFloatingWindow()")
            )
        }
    }
}
