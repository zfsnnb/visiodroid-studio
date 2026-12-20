package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task1SourceContractTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    private fun assertContains(source: String, value: String) {
        assertTrue("源码缺少契约: $value", source.contains(value))
    }

    private fun assertBefore(source: String, first: String, second: String) {
        val firstIndex = source.indexOf(first)
        val secondIndex = source.indexOf(second)
        assertTrue("源码缺少顺序契约元素: $first", firstIndex >= 0)
        assertTrue("源码缺少顺序契约元素: $second", secondIndex >= 0)
        assertTrue("契约顺序错误: $first 应先于 $second", firstIndex < secondIndex)
    }

    @Test
    fun projectCardsPreferCustomIconAndConfigConsumesBackFirst() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val gridIcon = source.substringAfter("fun ProjectGridCard(").substringAfter("contentAlignment = Alignment.Center\n            ) {").substringBefore("if (isSelectionMode)")
        val listIcon = source.substringAfter("fun ProjectCard(").substringAfter("contentAlignment = Alignment.Center\n            ) {").substringBefore("Spacer(modifier = Modifier.width(12.dp))")

        assertBefore(gridIcon, "iconFile != null && iconFile.file.exists()", "project.type == ProjectType.PHP")
        assertBefore(listIcon, "iconFile != null && iconFile.file.exists()", "project.type == ProjectType.PHP")
        assertTrue(source.contains("BackHandler(enabled = configProject != null || isSearchActive || isSelectionMode)"))
        assertTrue(source.contains("configProject != null -> closeConfig()"))
    }

    @Test
    fun longPressProjectMenuPrefersCustomIcon() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val bottomSheet = source.substringAfter("if (showSheet && selectedProject != null)")
            .substringBefore("fun closeConfig()")

        assertContains(bottomSheet, "iconFiles[currentProject.path]")
        assertContains(bottomSheet, "AsyncImage(")
        assertContains(bottomSheet, "currentProject.type")
    }

    @Test
    fun projectTypeFallbacksUseFileTreeLanguageIcons() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val sharedIcons = source("com/zfsn/visiodroidstudio/ProjectTypeIcon.kt")

        assertContains(source, "ProjectTypeResourceIcon")
        assertContains(sharedIcons, "XedIcon(")
        assertContains(sharedIcons, "drawables.php")
        assertContains(sharedIcons, "drawables.javascript")
        assertFalse(source.contains("text = \"PHP\""))
    }

    @Test
    fun projectSearchUsesSharedFadeTransition() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val topBar = source.substringAfter("topBar = {").substringBefore("navigationIcon = {")

        assertContains(topBar, "AnimatedVisibility(")
        assertContains(topBar, "VdsMotion.fadeEnter")
        assertContains(topBar, "VdsMotion.fadeExit")
        assertFalse(topBar.contains("expandHorizontally("))
        assertFalse(topBar.contains("shrinkHorizontally("))
        assertContains(topBar, "isSearchActive")
    }

    @Test
    fun projectIconResolutionUsesPersistedPathCanonicalFallbacksAndFreshSignatures() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")

        listOf(
            "project.iconPath",
            "assets/branding/app_icon.png",
            "assets/branding/app_icon.jpg",
            "assets/branding/app_icon.webp",
            "assets/icon",
            "icon.png",
            "project_icon.png",
            "canonicalFile",
            "startsWith(projectRoot.path + File.separator)",
            "lastModified()",
            "length()",
            "MessageDigest.getInstance(\"SHA-256\")",
            "projectIconContentDigest(input: InputStream)",
            "fileContentDigest(file)"
        ).forEach { assertContains(source, it) }
        assertBefore(source, "project.iconPath", "assets/branding/app_icon.png")
        assertFalse("图标缓存不得永久保存 null", source.contains("mutableStateMapOf<String, File?>()"))
        assertContains(source, "iconRefreshKey")
        assertContains(source, "memoryCacheKey")
        assertContains(source, "diskCacheKey")
        assertContains(manager, "val iconPath: String? = null")
        assertContains(manager, "metadata.iconPath ?: findIconPath(projectDir)")
        assertContains(manager, "readStringField(content, \"iconPath\")")
        val fallbackResolver = manager.substringAfter("private fun findIconPath(projectDir: File)")
            .substringBefore("private fun determineProjectType")
        assertFalse("图标回退不得重复读取项目 JSON", fallbackResolver.contains("readText()"))
        assertContains(fallbackResolver, "assets/icon")
    }

    @Test
    fun bothConfigBackPathsRefreshProjectsAndIcons() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val closeConfig = source.substringAfter("fun closeConfig()").substringBefore("fun deleteSingleProject")
        assertContains(closeConfig, "configProject = null")
        assertContains(closeConfig, "iconRefreshKey++")
        assertContains(closeConfig, "onSilentSyncProjects()")
        assertContains(source, "configProject != null -> closeConfig()")
        assertContains(source, "onBackClick = ::closeConfig")
    }

    @Test
    fun configSaveSurvivesComposableCloseAndClosesBeforeSilentSync() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val visualConfig = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        val closeConfig = projectList.substringAfter("fun closeConfig()")
            .substringBefore("fun deleteSingleProject")
        val save = visualConfig.substringAfter("fun save()")
            .substringBefore("Box(Modifier.fillMaxSize())")

        assertContains(visualConfig, "saveScope: CoroutineScope")
        assertContains(save, "saveScope.launch")
        assertContains(visualConfig, "BackHandler(enabled = isSaving)")
        assertContains(visualConfig, "enabled = !isSaving")
        assertBefore(save, "isSaving = false", "onSaveSuccess()")
        assertContains(projectList, "saveScope = coroutineScope")
        assertContains(projectList, "onSaveSuccess = ::closeConfig")
        assertBefore(closeConfig, "configProject = null", "onSilentSyncProjects()")
    }

    @Test
    fun iconPickersUseSharedCropperWithStrictImageValidation() {
        val validator = source("com/zfsn/visiodroidstudio/BrandingImageValidation.kt")
        listOf("image/png", "image/jpeg", "image/webp", "5 * 1024 * 1024", "48..2048", "BitmapFactory.Options", "inJustDecodeBounds").forEach {
            assertTrue("图片校验缺少契约: $it", validator.contains(it))
        }
        listOf(
            "Dispatchers.IO",
            "MAX_BRANDING_IMAGE_BYTES + 1",
            "IOException",
            "RuntimeException",
            "CancellationException",
            "MAX_CONSECUTIVE_ZERO_READS",
            "copyBrandingImageWithLimit",
            "readAndValidateBrandingImage",
            "writeBrandingImageAtomically",
            "brandingImageWriteMutex.withLock"
        ).forEach { assertContains(validator, it) }
        assertFalse("图片复制不得使用无上限 copyTo", validator.contains("copyTo("))

        val cropper = source("com/zfsn/visiodroidstudio/BrandingImageCropper.kt")
        assertContains(cropper, "fun BrandingImageCropperDialog(")
        assertContains(cropper, "fun rememberBrandingImagePicker(")
        assertContains(cropper, "ActivityResultContracts.PickVisualMedia()")
        assertContains(cropper, "ActivityResultContracts.PickVisualMedia.ImageOnly")
        assertContains(cropper, "readAndValidateBrandingImage(context")
        assertContains(cropper, "withMaxResultSize(BRANDING_CROP_OUTPUT_SIZE, BRANDING_CROP_OUTPUT_SIZE)")
        assertContains(cropper, "setHideBottomControls(false)")
        assertContains(cropper, "Bitmap.CompressFormat.PNG")
        assertContains(cropper, "正方形预览")
        assertContains(cropper, "PNG/JPEG/WebP")
        assertContains(cropper, "最大 5MiB")
        assertContains(cropper, "48-2048px")

        val projectConfig = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val visualConfig = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        listOf(projectConfig, visualConfig).forEach { screen ->
            assertTrue(screen.contains("rememberBrandingImagePicker("))
            assertFalse(screen.contains("PNG/JPEG/WebP"))
            assertFalse(screen.contains("最大 5MiB"))
            assertFalse(screen.contains("48-2048px"))
        }
        assertContains(projectConfig, "model            = state.projectIconSnapshot?.bytes")
        assertContains(visualConfig, "writeBrandingImageAtomically(image")
    }

    @Test
    fun nestedEditorSurfacesConsumeBackBeforeEditorExit() {
        val editor = source("com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt")
        val backHandler = editor.substringAfter("BackHandler {").substringBefore("val runProject =")
        assertBefore(backHandler, "showPermissionDialog", "showApkBuildScreen")
        assertBefore(backHandler, "showTopRightMenu", "showApkBuildScreen")
        assertBefore(backHandler, "showApkBuildScreen", "showSearchBar")
        assertBefore(backHandler, "showSearchBar", "multiSelectMode")
        assertBefore(backHandler, "showMultiDeleteConfirm", "multiSelectMode")
        assertBefore(backHandler, "multiSelectMode", "else -> handleBack()")
        assertContains(backHandler, "selectedFilePaths.clear()")
        assertContains(backHandler, "showMultiDeleteConfirm = false")

        val visualConfig = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        assertTrue(visualConfig.contains("BackHandler(enabled = showPermissionPage)"))
        assertTrue(visualConfig.contains("showPermissionPage = false"))
    }

    @Test
    fun backgroundBuildFinalTextUsesPackagingMode() {
        val source = source("com/zfsn/visiodroidstudio/BackgroundBuildManager.kt")
        assertTrue(source.contains("backgroundPackagingModeLabel(request.packagingMode)"))
        assertTrue(source.contains("${'$'}{if (result.success) \"成功\" else \"失败\"}"))
        assertFalse(source.contains("if (result.success) \"编译打包成功\" else \"编译打包失败\""))
        assertContains(source, "val packagingMode = mutableStateOf(ApkPackagingMode.COMPILE)")
        assertContains(source, "state.reset(request.projectDir.absolutePath, request.packagingMode)")
        assertContains(source, "BackgroundBuildNotifier.showFinished(appContext, request.packagingMode")
        assertContains(source, "val displayStep = \"${'$'}{backgroundPackagingModeLabel(state.packagingMode.value)}：${'$'}step\"")

        val notifier = source("com/zfsn/visiodroidstudio/BackgroundBuildNotifier.kt")
        assertContains(notifier, "packagingMode: ApkPackagingMode")
        assertContains(notifier, "packagingNotificationText(packagingMode")

        val screen = source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        assertContains(screen, "val buildCancelled by backgroundState.cancelled")
        assertContains(screen, "buildCancelled -> \"打包已中断\"")
        assertContains(screen, "buildCancelled -> \"${'$'}{packagingModeLabel(packagingMode)}已中断\"")
    }

    @Test
    fun phpCustomIconsDoNotOverlayBadgesAndTypeTagsFollowPreference() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val gridCard = source.substringAfter("fun ProjectGridCard(").substringBefore("fun ProjectCard(")
        val listCard = source.substringAfter("fun ProjectCard(").substringBefore("fun getProjectIconBackground(")

        val gridCustomIcon = gridCard.substringAfter("if (iconFile != null && iconFile.file.exists())")
            .substringBefore("else if (project.type == ProjectType.PHP)")
        val listCustomIcon = listCard.substringAfter("if (iconFile != null && iconFile.file.exists())")
            .substringBefore("else if (project.type == ProjectType.PHP)")
        assertFalse(gridCustomIcon.contains("PhpProjectBadge("))
        assertFalse(listCustomIcon.contains("PhpProjectBadge("))
        assertContains(gridCard, "else if (project.type == ProjectType.PHP)")
        assertContains(listCard, "else if (project.type == ProjectType.PHP)")
        assertContains(gridCard, "if (showTypeTag) {")
        assertContains(listCard, "if (showTypeTag) {")
        assertFalse(gridCard.contains("showTypeTag || project.type == ProjectType.PHP"))
        assertFalse(listCard.contains("showTypeTag || project.type == ProjectType.PHP"))

        val visualConfig = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        assertContains(visualConfig, "clearBrandingImages(File(projectDir, \"assets/branding\"), \"app_icon\")")
    }

    @Test
    fun task1PackagingAndNodeProtectionContractsArePresent() {
        val projectConfig = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val visualConfig = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")

        assertContains(projectConfig, "FeatureSwitch(\"protection\"")
        assertContains(projectConfig, "ProjectType.NODEJS -> NodeFeatureSwitches")
        assertContains(projectConfig.substringAfter("private fun NodeFeatureSwitches"), "key == \"protection\"")
        assertContains(projectConfig, "state.resourceMode = WebResourceMode.BUNDLED_ASSETS")
        assertContains(projectConfig, "state.apkProtection = false")
        assertContains(projectConfig, "state.wvProtection = false")

        val protectionSection = visualConfig.substringAfter("// ── 4. 打包保护").substringBefore("// ── 5. 壳安全策略")
        assertFalse(protectionSection.contains("projectType != ProjectType.NODEJS"))
        assertContains(visualConfig, "enableProtection = false")
        assertContains(visualConfig, "ProjectType.NODEJS")
        assertContains(visualConfig, "resourceMode = WebResourceMode.BUNDLED_ASSETS")
    }
}
