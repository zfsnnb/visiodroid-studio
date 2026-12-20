package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectRefreshAndPolicySourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir")))

    private fun source(path: String): String = root.resolve("src/main/kotlin/$path").readText()

    @Test
    fun projectRefreshInvalidatesMetadataBeforeScanning() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")
        val activity = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        assertTrue(manager.contains("fun invalidateAllProjectMetadata()"))
        assertTrue(activity.contains("projectManager.invalidateAllProjectMetadata()"))
    }

    @Test
    fun privacyPolicyUsesOneVerticalReadingCard() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        assertTrue(policy.contains("private fun PolicyReadingCard("))
        assertTrue(policy.contains("PolicyReadingCard(policySections)"))
    }

    @Test
    fun accountPageKeepsOnlyProfileAndSecurity() {
        val account = source("com/zfsn/visiodroidstudio/ui/screens/AccountScreen.kt")
        assertFalse(account.contains("AccountDestination"))
        assertFalse(account.contains("InviteCenterScreen"))
        assertFalse(account.contains("MemberPrivilegeScreen"))
        assertFalse(account.contains("RedeemScreen"))
        assertTrue(account.contains("AccountChangeProfileContent("))
        assertTrue(account.contains("AccountDeletionSection("))
    }

    @Test
    fun privacyPolicyOpensDirectlyWithoutFixedLoadingOrDirectoryAction() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        assertTrue(!policy.contains("正在加载协议内容"))
        assertTrue(!policy.contains("Text(\"查看章节目录\")"))
        assertTrue(!policy.contains("var showContents"))
    }

    @Test
    fun homeSearchAndApkProjectIconsKeepTheLegacyCompactPresentation() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val topBar = projectList.substringAfter("topBar = {").substringBefore("navigationIcon = {")
        assertTrue(!topBar.contains("AnimatedVisibility("))
        assertTrue(topBar.contains("if (isSearchActive)"))
        assertTrue(!projectList.contains("visible = !isSelectionMode && !isSearchActive"))
        assertTrue(projectList.contains("legacyApk"))
        assertTrue(projectList.contains("Icons.Default.Android"))
    }

    @Test
    fun createProjectCardsAndCropperFollowTheRequestedIconAndThemeSources() {
        val projectConfig = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val cropper = source("com/zfsn/visiodroidstudio/BrandingImageCropper.kt")
        assertTrue(projectConfig.contains("imageVector = card.icon"))
        assertTrue(projectConfig.contains("ProjectTypeResourceIcon"))
        assertTrue(projectConfig.contains("ProjectType.APK"))
        assertTrue(!cropper.contains("effectiveAppDark"))
        assertTrue(cropper.contains("setToolbarColor(0xFF101418.toInt())"))
        assertTrue(cropper.contains("setStatusBarColor(0xFF101418.toInt())"))
    }

    @Test
    fun homeFabKeepsBottomEndAnchorAndProjectMenuUsesListIconSurface() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        assertTrue(projectList.contains(".align(Alignment.BottomEnd)"))
        assertTrue(projectList.contains(".background(typeColor.copy(alpha = 0.08f))"))
    }

    @Test
    fun createTypeCardsAvoidAnimatedWhiteTextFlash() {
        val projectConfig = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        assertTrue(projectConfig.contains("val contentColor = if (isSelected) brandColor else Color.White.copy(alpha = 0.85f)"))
        assertTrue(!projectConfig.contains("animateColorAsState(targetValue = if (isSelected) brandColor"))
    }

    @Test
    fun visualConfigLoadsDiskStateOffMainThreadAndUsesListApkIcon() {
        val visual = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        assertTrue(visual.contains("produceState<VisualConfigLoadResult?>"))
        assertTrue(visual.contains("withContext(Dispatchers.IO)"))
        assertTrue(!visual.contains("val projectId = remember { ProjectIdentity.ensure(projectDir) }"))
        assertTrue(visual.contains("if (projectType == ProjectType.APK)"))
        assertTrue(projectList.contains("Spacer(modifier = Modifier.width(8.dp))"))
        assertTrue(!projectList.contains(".width(4.dp)\n                                .height(72.dp)"))
    }

    @Test
    fun projectColorBarIsConfigurableAndDefaultsToVisible() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        assertTrue(projectList.contains("show_project_color_bar"))
        assertTrue(projectList.contains("showProjectColorBar = showProjectColorBar"))
        assertTrue(projectList.contains("if (showProjectColorBar)"))
        assertTrue(settings.contains("显示项目颜色竖条"))
        assertTrue(settings.contains("saveBoolean(\"show_project_color_bar\", it)"))
        assertTrue(settings.contains("prefs.getBoolean(\"show_project_color_bar\", true)"))
    }
}
