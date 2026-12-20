package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStateDomainSourceTest {
    private val root = File(System.getProperty("user.dir") ?: ".").let {
        if (File(it, "src/main/kotlin").exists()) it else File(it, "app")
    }

    private fun source(path: String): String = File(root, "src/main/kotlin/$path").readText()

    @Test
    fun settingsSubsectionsUseTheSameInsetHeaderContainer() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val subsection = settings.substringAfter("private fun SubSectionLabel").substringBefore("private fun SectionDivider")
        assertTrue(subsection.contains("fillMaxWidth()"))
        assertTrue(subsection.contains("padding(start = 22.dp, end = 22.dp"))
    }

    @Test
    fun donorAmountsUseNormalizedTrailingZeroFormatting() {
        val donate = source("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")
        assertTrue(donate.contains("fun formatDonateAmount"))
        assertTrue(donate.contains("BigDecimal"))
        assertTrue(donate.contains("stripTrailingZeros"))
    }

    @Test
    fun projectIconsKeepPreviousValueUntilTheNewScanCompletes() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val iconLoad = projectList.substringAfter("LaunchedEffect(projects, iconRefreshKey)").substringBefore("val dateFormatter")
        assertFalse(iconLoad.contains("iconFiles.clear()"))
        assertTrue(iconLoad.contains("iconFiles.putAll(results)"))
    }

    @Test
    fun projectListUsesMaterialThreePullToRefreshAroundContent() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        assertTrue(projectList.contains("PullToRefreshBox"))
        assertTrue(projectList.contains("isRefreshing = isRefreshing"))
        assertTrue(projectList.contains("onRefresh = onRefreshProjects"))
        assertFalse(projectList.contains("isRefreshing = isLoading"))
    }

    @Test
    fun creationResultRefreshesOnlyTheProjectHomeLauncher() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val creator = source("com/zfsn/visiodroidstudio/CreateProjectActivity.kt")

        assertTrue(main.contains("rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult())"))
        assertTrue(main.contains("CreateProjectActivity.EXTRA_CREATED_PROJECT_PATH"))
        assertTrue(main.contains("createProjectLauncher.launch("))
        assertFalse(main.substringAfter("override fun onResume()").substringBefore("private fun shareProjectsAsZip").contains("syncLocalProjects"))
        assertTrue(creator.contains("setResult("))
        assertTrue(creator.contains("EXTRA_CREATED_PROJECT_PATH"))
    }

    @Test
    fun customProjectIconsUseStableRequestsWithoutCrossfadeAndRetainModels() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val iconLoad = projectList.substringAfter("LaunchedEffect(projects, iconRefreshKey)").substringBefore("val dateFormatter")

        assertTrue(projectList.contains("placeholderMemoryCacheKey(iconFile.memoryCacheKey)"))
        assertTrue(projectList.contains("memoryCacheKey(iconFile.memoryCacheKey)"))
        assertTrue(projectList.contains("projectIconStableCacheKey(project.path, file)"))
        assertTrue(projectList.contains("ProjectIconModelStore"))
        assertTrue(iconLoad.contains("if (results.isNotEmpty())"))
        val gridIcon = projectList.substringAfter("fun ProjectGridCard(").substringBefore("fun ProjectCard(")
        val listIcon = projectList.substringAfter("fun ProjectCard(")
        assertFalse(gridIcon.contains(".crossfade(true)"))
        assertFalse(listIcon.contains(".crossfade(true)"))
    }

    @Test
    fun nodeAndPhpRefreshButtonsShareOneComposableContract() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        assertTrue(terminal.contains("fun RuntimeRefreshButton"))
        assertTrue(terminal.contains("RuntimeRefreshButton("))
        assertTrue(terminal.contains("Modifier.width(116.dp)"))
    }

    @Test
    fun webProjectCreationDoesNotRenderApkOnlyConfiguration() {
        val creator = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val basicInfo = creator.substringAfter("private fun BasicInfoSection").substringBefore("private fun")
        assertTrue(basicInfo.contains("visible = state.selectedProjectType != ProjectType.WEB"))
        assertTrue(basicInfo.contains("版本号 *"))
        assertTrue(basicInfo.substringAfter("if (isWeb) {").substringBefore("} else {").contains("版本号 *"))
        assertTrue(basicInfo.substringAfter("} else {").contains("构建号 *"))
        assertTrue(basicInfo.substringAfter("visible = state.selectedProjectType != ProjectType.WEB").contains("项目包名 *"))
        assertTrue(creator.contains("ProjectType.WEB -> setOf(ProjectConfigSection.BASIC)"))
        assertTrue(creator.contains("if (ProjectConfigSection.ENTRY_AND_PACKAGING in sections)"))
    }

    @Test
    fun newProjectIconAreaIsRaisedSlightly() {
        val creator = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val iconArea = creator.substringAfter("private fun ConfigScreenBanner").substringBefore("// 类型描述条")
        assertTrue(iconArea.contains("offset(y = (-4).dp)"))
    }

    @Test
    fun previewResumeDoesNotRegenerateHomeOrDiscardWebViewHistory() {
        val preview = source("com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        assertFalse(preview.contains("previewDocumentState.loadKey, desktopMode, resumeCount"))
        assertTrue(preview.contains("saveState"))
        assertTrue(preview.contains("restoreState"))
        assertTrue(main.contains("if (isChangingConfigurations) return"))
        assertFalse(main.substringAfter("override fun onResume()").substringBefore("private fun shareProjectsAsZip").contains("syncLocalProjects"))
    }

    @Test
    fun settingsResetUsesCentralDefaultsAndOneTransactionalPreferenceWrite() {
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        val theme = source("com/zfsn/visiodroidstudio/ui/theme/Theme.kt")

        assertTrue(defaults.contains("object SettingsDefaults"))
        assertTrue(defaults.contains("object SettingsRepository"))
        assertTrue(defaults.contains("fun resetToDefaults(context: Context): SettingsResetResult"))
        assertTrue(defaults.contains("ThemeMode.SYSTEM"))
        assertTrue(defaults.contains("EDITOR_THEME = \"FOLLOW_APP\""))
        assertTrue(defaults.contains("EDITOR_TAB_WIDTH = 4"))
        assertTrue(defaults.contains("EDITOR_FONT_SIZE = 14f"))
        assertTrue(defaults.contains("COLOR_SCHEME_KEY = \"system_default\""))
        assertTrue(defaults.contains("editor.commit()"))
        assertFalse(defaults.contains(".clear()"))
        assertFalse(defaults.contains("deleteRecursively"))
        assertFalse(defaults.contains("requestPermissions"))
        assertTrue(defaults.contains("KeepAliveHelper.stopOverlayKeepAlive(context)"))
        assertTrue(defaults.contains("SettingsResetFailureDomain"))
        assertTrue(theme.contains("fun resetToDefaults()"))
        assertTrue(theme.contains("SettingsDefaults.EDITOR_THEME"))
    }

    @Test
    fun everyKnownSettingsPreferenceKeyHasAnExplicitSchemaCategory() {
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        val settingsFiles = listOf(
            "com/zfsn/visiodroidstudio/MainActivity.kt",
            "com/zfsn/visiodroidstudio/BackupManager.kt",
            "com/zfsn/visiodroidstudio/KeepAliveHelper.kt",
            "com/zfsn/visiodroidstudio/ApkBuildScreen.kt",
            "com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt",
            "com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt",
            "com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt",
            "com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt",
        )
        val keyPattern = Regex("(?:get|put)(?:Boolean|Int|Float|Long|String|StringSet)\\(\\\"([^\\\"$]+)\\\"")
        val discoveredKeys = settingsFiles.flatMap { path ->
            keyPattern.findAll(source(path)).map { it.groupValues[1] }.toList()
        }.toSet()
        assertTrue(defaults.contains("RESETTABLE"))
        assertTrue(defaults.contains("ASSET_DYNAMIC"))
        assertTrue(defaults.contains("METADATA"))
        discoveredKeys.forEach { key -> assertTrue("设置 schema 缺少 $key", defaults.contains("\"$key\"")) }
    }

    @Test
    fun schemaCategoriesAreExclusiveAndDocumentDynamicPrefixes() {
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        listOf(
            "pref_editor_text_action_order",
            "pref_svg_toggle_x_fraction",
            "pref_svg_toggle_y_fraction",
            "sidebar_background_uri",
        ).forEach { assertTrue("设置 schema 缺少 $it", defaults.contains("\"$it\"")) }
        assertTrue(defaults.contains("DYNAMIC_KEY_PREFIXES"))
        assertTrue(defaults.contains("require(RESETTABLE.keys.intersect(ASSET_DYNAMIC).isEmpty())"))
        assertTrue(defaults.contains("validateResettable(RESETTABLE)"))
    }

    @Test
    fun allSharedSettingsWritesUseRepositoryCoordinator() {
        val targets = listOf(
            "com/zfsn/visiodroidstudio/MainActivity.kt",
            "com/zfsn/visiodroidstudio/BackupManager.kt",
            "com/zfsn/visiodroidstudio/ui/editor/EditorPreferenceStore.kt",
            "com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt",
            "com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt",
            "com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt",
            "com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt",
        )
        targets.forEach { path ->
            val text = source(path)
            assertTrue("$path 未接入 SettingsRepository", text.contains("SettingsRepository"))
        }
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        assertTrue(defaults.contains("SettingsResetCoordinator.edit"))
    }

    @Test
    fun backupCopiesFilesInCancellableChunksAndCancelsWhenAutoBackupDisables() {
        val backup = source("com/zfsn/visiodroidstudio/BackupManager.kt")
        assertTrue(backup.contains("if (!enabled) backupGeneration.invalidate()"))
        assertFalse(backup.substringAfter("BackupFormat.FOLDER ->").substringBefore("BackupFormat.ZIP ->").contains("copyRecursively"))
        assertTrue(backup.contains("while (true)"))
        assertTrue(backup.contains("ensureBackupActive(generation)"))
        assertTrue(backup.contains("input.read(buffer)"))
        assertFalse(backup.substringAfter("private suspend fun createZipBackup").contains("input.copyTo(zip)"))
    }

    @Test
    fun keepAliveResumeObserverLivesInsideBackgroundScreen() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val background = settings.substringAfter("fun BackgroundKeepAliveScreen").substringBefore("private fun BackgroundKeepAliveSettingsPage")
        val mainSettings = settings.substringAfter("private fun SettingsScreenContent").substringBefore("fun BackgroundKeepAliveScreen")
        assertTrue(background.contains("Lifecycle.Event.ON_RESUME"))
        assertTrue(background.contains("KeepAliveHelper.startOverlayKeepAlive(context)"))
        assertFalse(mainSettings.contains("Lifecycle.Event.ON_RESUME"))
    }

    @Test
    fun apkBuildAppSettingsWritesUseSettingsRepository() {
        val apkBuild = source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        assertTrue(apkBuild.contains("SettingsRepository.edit(appSettings)"))
        assertFalse(apkBuild.contains("appSettings.edit()"))
        assertFalse(apkBuild.contains("val appEditor"))
    }

    @Test
    fun recursiveSettingsScanIncludesConstantsRepositoryUsersAndPreferenceCallers() {
        val test = File(root, "src/test/kotlin/com/zfsn/visiodroidstudio/ui/screens/SettingsResetCoordinatorTest.kt").readText()
        assertTrue(test.contains("PREFERENCES_NAME"))
        assertTrue(test.contains("PREFS_NAME"))
        assertTrue(test.contains("SettingsRepository"))
        assertTrue(test.contains("settingsDomainFiles"))
        assertFalse(test.contains(".filter { it.readText().contains(SettingsDefaults.PREFERENCES_NAME) }"))
    }

    @Test
    fun backupMetadataWriteAndGenerationCheckShareCoordinatorLock() {
        val backup = source("com/zfsn/visiodroidstudio/BackupManager.kt")
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        assertTrue(backup.contains("BackupGenerationGate"))
        assertTrue(backup.contains("writeIfCurrent(generation)"))
        assertTrue(defaults.substringAfter("internal class BackupGenerationGate").contains("SettingsResetCoordinator.edit"))
        val completion = backup.substringAfter("private suspend fun performBackupInternal").substringBefore("private suspend fun ensureBackupActive")
        assertTrue(completion.indexOf("writeIfCurrent(generation)") < completion.indexOf("pruneOldBackups(context, backupRoot)"))
        val singleProject = backup.substringAfter("private suspend fun backupSingleProject").substringBefore("// ── 定时自动备份")
        assertTrue(singleProject.contains("writeIfCurrent(generation) {"))
        assertTrue(singleProject.contains("pruneOldBackupsForProject(context, projectDir.name, backupRoot)"))
    }

    @Test
    fun resetShortCircuitsOnCommitFailureAndModelsPartialFailure() {
        val defaults = source("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        assertTrue(defaults.contains("data object PersistenceFailure"))
        assertTrue(defaults.contains("data class PartialFailure"))
        assertTrue(defaults.contains("if (!persist()) return@synchronized SettingsResetResult.PersistenceFailure"))
        assertTrue(defaults.contains("@Synchronized"))
        assertTrue(defaults.contains("BackupManager.resetSettingsDomain(context)"))
    }

    @Test
    fun backupResetCancelsActiveGenerationBeforeMetadataAndPruning() {
        val backup = source("com/zfsn/visiodroidstudio/BackupManager.kt")
        assertTrue(backup.contains("fun resetSettingsDomain(context: Context)"))
        assertTrue(backup.contains("backupGeneration.invalidate()"))
        assertTrue(backup.contains("ensureBackupActive(generation)"))
        assertTrue(backup.contains("writeLastBackupTimeIfCurrent(context, generation)"))
        assertTrue(backup.indexOf("ensureBackupActive(generation)") < backup.indexOf("pruneOldBackups(context, backupRoot)"))
    }

    @Test
    fun keepAliveStopDecisionAndPerformanceLeaseAreAtomic() {
        val keepAlive = source("com/zfsn/visiodroidstudio/KeepAliveHelper.kt")
        val performance = source("com/zfsn/visiodroidstudio/performance/PerformanceMonitor.kt")
        assertTrue(keepAlive.contains("runIfGlobalDisableCanStop"))
        assertTrue(performance.contains("fun runIfGlobalDisableCanStop(stop: () -> Unit)"))
        assertTrue(performance.contains("synchronized(this)"))
    }
}
