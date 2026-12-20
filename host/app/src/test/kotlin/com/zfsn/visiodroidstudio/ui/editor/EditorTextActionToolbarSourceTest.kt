package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorTextActionToolbarSourceTest {
    private val appRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val editorScreen = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt"
    ).readText()
    private val appGradle = File(appRoot, "build.gradle.kts").readText()
    private val embeddedNodeRuntime = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/node/EmbeddedNodeRuntime.kt"
    ).readText()
    private val editorFileTree = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt"
    ).readText()
    private val fileTreeSafety = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/FileTreeSafety.kt"
    ).readText()
    private val fileTreeBody = editorFileTree.substringAfter("// ── 文件树主体")
        .substringBefore("ListItem(")
    private val settingsScreen = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt"
    ).readText()

    @Test
    fun textActionToolbarUsesPersistedRealButtonOrder() {
        assertTrue(editorScreen.contains("enum class EditorTextActionId"))
        assertTrue(editorScreen.contains("PREF_EDITOR_TEXT_ACTION_ORDER"))
        assertTrue(editorScreen.contains("configureTextActionToolbar"))
        assertTrue(editorScreen.contains("row.removeAllViews()"))
    }

    @Test
    fun toolbarSettingsRequireLongPressBeforeReordering() {
        assertTrue(editorScreen.contains("detectDragGesturesAfterLongPress"))
        assertTrue(editorScreen.contains(".pointerInput(Unit)"))
        assertTrue(editorScreen.contains("key(item)"))
    }

    @Test
    fun textActionsUseFixedIconsAndVisibleDragState() {
        assertFalse(editorScreen.contains("PREF_EDITOR_TEXT_ACTION_ICON_PREFIX"))
        assertFalse(editorScreen.contains("textActionIconLauncher"))
        assertTrue(editorScreen.contains("拖动中"))
        assertTrue(editorScreen.contains("56.dp.toPx()"))
    }

    @Test
    fun nodeDependencyLoadingKeepsThePackagedJniWrapperCompatible() {
        assertTrue(embeddedNodeRuntime.contains("System.loadLibrary(\"vds_node_embed\")"))
        assertTrue(embeddedNodeRuntime.contains("System.load(path)"))
        assertTrue(embeddedNodeRuntime.contains("ensureLoaded"))
        assertFalse(embeddedNodeRuntime.contains("private val loaded"))
        assertFalse(embeddedNodeRuntime.contains("loadNativeDependency"))
        assertTrue(appGradle.contains("src/main/cpp/CMakeLists.txt"))
        assertTrue(File(appRoot, "src/main/cpp/CMakeLists.txt").readText().contains("add_library(vds_node_embed"))
        assertTrue(appGradle.contains("keepDebugSymbols += \"**/libvds_node_embed.so\""))
    }

    @Test
    fun fileTreeWidthTracksLongestVisibleNameAndDepth() {
        assertTrue(editorFileTree.contains("scanBoundedFileTree"))
        assertTrue(editorFileTree.contains("node.depth"))
        assertTrue(editorFileTree.contains("name.length"))
        assertTrue(editorFileTree.contains("TREE_BASELINE_WIDTH_DP"))
        assertFalse(fileTreeBody.contains("estimatedContentWidth: Dp = 520.dp"))
        assertTrue(fileTreeBody.contains("horizontalScroll(horizontalScrollState)"))
        assertFalse(editorFileTree.contains("onCopySelectedPaths"))
    }

    @Test
    fun editorRemovesTopFileTitleAndSupportsSvgCanvasGestures() {
        assertFalse(editorScreen.contains("currentTabTitle"))
        assertFalse(editorScreen.contains("compactPathLabel"))
        assertTrue(editorScreen.contains("SvgPreviewCanvas"))
        assertTrue(editorScreen.contains("rememberMediaTransformableState"))
        assertTrue(editorScreen.contains("pref_svg_toggle_x_fraction"))
        assertTrue(editorScreen.contains("detectDragGestures("))
    }

    @Test
    fun mediaPreviewUsesSharedTransformStateAndSvgLoadsUrlOnlyForFileChanges() {
        assertTrue(editorScreen.contains("MediaTransformState"))
        assertTrue(editorScreen.contains("rememberMediaTransformState(currentFile.absolutePath)"))
        assertTrue(editorScreen.contains("rememberMediaTransformableState(mediaTransformState)"))
        assertTrue(editorScreen.contains("SvgPreviewCanvas("))
        assertTrue(editorScreen.contains("mediaTransformState: MediaTransformState"))
        assertTrue(editorScreen.contains("contentAlignment = Alignment.Center"))
        assertTrue(editorScreen.contains("val svgCacheKey = remember(file.absolutePath, contentRevision)"))
        assertTrue(editorScreen.contains("SvgDecoder.Factory()"))
        assertTrue(editorScreen.contains("memoryCacheKey(svgCacheKey)"))
        assertTrue(editorScreen.contains("AsyncImage("))
        assertTrue(editorScreen.contains("ImageRequest.Builder(context)"))
        assertFalse(editorScreen.contains("buildSvgPreviewHtml(file.toURI().toString())"))
        assertFalse(editorScreen.contains("BitmapFactory.decodeFile(currentFile.absolutePath)"))
        assertFalse(editorScreen.contains("update = { view -> view.loadUrl(\"file://" + "$" + "{file.absolutePath}\") }"))
        assertFalse(editorScreen.contains("coerceIn(0.5f, 8f)"))
    }

    @Test
    fun fileTreeShowsMediaThumbnailsAndStableUnanimatedRows() {
        assertTrue(editorFileTree.contains("MediaFileThumbnail("))
        assertTrue(editorFileTree.contains("modifier = Modifier.size(22.dp)"))
        assertTrue(editorFileTree.contains("AsyncImage("))
        assertTrue(editorFileTree.contains("ImageRequest.Builder(LocalContext.current)"))
        assertTrue(editorFileTree.contains("22.dp.roundToPx()"))
        assertTrue(editorFileTree.contains("size(thumbnailSizePx)"))
        assertTrue(editorFileTree.contains("SvgThumbnail("))
        assertTrue(editorFileTree.contains("SvgDecoder.Factory()"))
        assertTrue(editorFileTree.contains("memoryCacheKey"))
        assertTrue(editorFileTree.contains("contentScale = ContentScale.Fit"))
        assertFalse(editorFileTree.contains("animateContentSize"))
        assertTrue(editorFileTree.contains("CURRENT_FILE_INDICATOR_SLOT_WIDTH"))
        assertTrue(editorFileTree.contains("FileIconFallback(file, isDirectory = false, modifier = Modifier.size(22.dp))"))
        assertFalse(editorFileTree.contains("FileIconFallback(file, mediaModifier)"))
        assertFalse(editorFileTree.contains("BitmapFactory.decodeFile"))
        assertFalse(editorFileTree.contains("WebView"))
        assertFalse(editorFileTree.contains("expandHorizontally"))
    }

    @Test
    fun fileTreeUsesExplicitLoadingStateAndRealDirectoryNodes() {
        assertTrue(editorFileTree.contains("sealed interface TreeChildrenState"))
        assertTrue(editorFileTree.contains("TreeChildrenState.Loading"))
        assertTrue(editorFileTree.contains("TreeChildrenState.Loaded"))
        assertFalse(editorFileTree.contains("compactPackage"))
        assertFalse(editorFileTree.contains("compactPath("))
        assertFalse(editorFileTree.contains("compactLeafFile"))
        assertFalse(editorFileTree.contains("compactDisplayName"))
    }

    @Test
    fun fileTreeSelectionUsesHiddenPathRulesForAllFiles() {
        assertTrue(editorFileTree.contains("collectSelectableFilePaths"))
        assertTrue(editorFileTree.contains("isHidden = ::isHiddenInternalPath"))
        assertTrue(fileTreeSafety.contains("filterNot(isHidden)"))
        assertTrue(editorFileTree.contains("treeSnapshot?.selectablePaths.orEmpty()"))
    }

    @Test
    fun removedEditorFeaturesHaveNoSettingsOrRuntimeBehavior() {
        listOf("pref_code_fold", "pref_save_error_detect", "settingCodeFold", "settingSaveErrorDetect").forEach { removed ->
            assertFalse(editorScreen.contains(removed))
        }
        listOf("pref_code_fold", "pref_save_error_detect", "editorCodeFold", "editorSaveErrorDetect").forEach { removed ->
            assertFalse(settingsScreen.contains(removed))
        }
    }
}
