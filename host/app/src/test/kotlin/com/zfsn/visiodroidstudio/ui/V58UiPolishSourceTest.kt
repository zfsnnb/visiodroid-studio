package com.zfsn.visiodroidstudio.ui

import java.io.File
import com.zfsn.visiodroidstudio.ui.components.isRuntimeSettingsConfirmEnabled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V58UiPolishSourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()
    private fun projectSource(relativePath: String) = File(root.parentFile, relativePath).readText()

    @Test
    fun requestedEnvironmentAndFontPolishIsImmediate() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val update = source("com/zfsn/visiodroidstudio/ui/screens/UpdateScreen.kt")
        val environment = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val aapt2 = source("com/zfsn/visiodroidstudio/AcsEnvironmentManager.kt")
        val fontAdapter = source("com/rk/settings/editor/VdsFontAdapter.kt")
        val terminal = projectSource("features/terminal/src/main/java/com/rk/terminal/TerminalScreen.kt")

        assertTrue(settings.contains("clip(RoundedCornerShape(20.dp))"))
        assertTrue(update.contains("\"最新\""))
        assertTrue(update.contains("shape = RoundedCornerShape(50.dp)"))
        assertFalse(environment.contains("建议开启 VPN"))
        assertTrue(environment.contains("ExpressiveWavyProgressIndicator"))
        assertFalse(environment.contains("VDS_ASCII_ART"))
        assertTrue(environment.contains("ensureManagedAapt2ForScan(context)"))
        assertTrue(aapt2.contains("ensureManagedAapt2ForScan"))
        assertTrue(fontAdapter.contains("selectedPath = target.absolutePath"))
        assertTrue(fontAdapter.contains("TerminalFontRevision.bump()"))
        assertTrue(terminal.contains("val fontRevision = TerminalFontRevision.revision"))
        assertTrue(terminal.contains("update = { terminalView ->"))
        assertTrue(terminal.substringAfter("update = { terminalView ->").contains("setTypeface"))
    }

    @Test
    fun installOverlayUsesDistinctRunningAndResultLayoutsWithoutVpnAdvice() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val environment = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val terminalInit = File(root.parentFile, "features/terminal/src/main/assets/terminal/init.sh").canonicalFile.readText()
        assertTrue(main.contains("ExpressiveWavyProgressIndicator"))
        assertFalse(main.contains("建议开启 VPN 安装"))
        assertTrue(main.contains("InstallRunningNotice("))
        assertTrue(main.contains("InstallResultNotice("))
        assertTrue(main.contains("Icon(Icons.Default.Close, \"收起安装进度\""))
        assertTrue(main.contains("Modifier.weight(1f).height(4.dp)"))
        assertTrue(main.contains("${'$'}{payload.progress}%"))
        assertFalse(environment.contains("VdsInstallWelcomeCard"))
        assertTrue(terminalInit.contains("VDS_ASCII_ART"))
        assertTrue(terminalInit.contains(".vds_welcome_shown"))
        assertTrue(terminalInit.contains("移动端前端最强IDE，内置终端，支持编辑"))
    }

    @Test
    fun terminalInitAssetRefreshesAfterWelcomeMigration() {
        val terminalFiles = projectSource("features/terminal/src/main/java/com/rk/terminal/TerminalFiles.kt")
        assertTrue(terminalFiles.contains("fileName == \"init\""))
         assertTrue(terminalFiles.contains("移动端前端最强IDE，内置终端，支持编辑"))
    }

    @Test
    fun importedFontSelectionControlsImmediateStatusAndDeleteState() {
        val fontAdapter = source("com/rk/settings/editor/VdsFontAdapter.kt")
        assertTrue(fontAdapter.contains("val inUse = selectedPath == file.absolutePath || isFontInUse(file)"))
        assertTrue(fontAdapter.contains("enabled = !inUse"))
    }

    @Test
    fun runtimeDialogUsesCompactCopyAndProgressiveSections() {
        val source = source("com/zfsn/visiodroidstudio/ui/components/PhpBuildSettingsDialog.kt")
        assertFalse(source.contains("expandVertically("))
        assertFalse(source.contains("shrinkVertically("))
        assertFalse(source.contains("ExpressiveSwitch(checked = nodeIncludeRuntime"))
        assertFalse(source.contains("ExpressiveSwitch(checked = includeRuntime"))
        assertFalse(source.contains("构建后写入壳端 vds_config.json"))
        assertFalse(source.contains("运行时管理支持 arm64、armv7 和 x86_64"))
        assertFalse(source.contains("支持 runtime 目录、zip 包和 ABI 子目录"))
        assertTrue(source.contains("thumbContent = if (includeDatabase)"))
    }

    @Test
    fun runtimePortsAreValidatedOnlyWhenTheirRuntimeIsEnabled() {
        assertTrue(isRuntimeSettingsConfirmEnabled(false, "invalid", false, "invalid", false))
        assertTrue(isRuntimeSettingsConfirmEnabled(false, "invalid", true, "5520", true))
        assertTrue(isRuntimeSettingsConfirmEnabled(true, "5511", false, "invalid", false))
        assertFalse(isRuntimeSettingsConfirmEnabled(true, "invalid", false, "5520", false))
        assertFalse(isRuntimeSettingsConfirmEnabled(false, "5511", true, "invalid", true))
        assertFalse(isRuntimeSettingsConfirmEnabled(false, "5511", true, "5520", false))
    }

    @Test
    fun runtimeStatusReadsAndScansRunOffTheCompositionThread() {
        val node = source("com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt")
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val onboarding = source("com/zfsn/visiodroidstudio/OnboardingScreen.kt")
        val cachedStatus = node.substringAfter("suspend fun cachedMultiStatus").substringBefore("fun invalidateCachedMultiStatus")
        assertTrue(cachedStatus.contains("withContext(Dispatchers.IO)"))
        assertTrue(cachedStatus.contains("multiStatusCache.get(forceRefresh)"))
        assertTrue(node.contains("private val multiStatusCache = RefreshCache<MultiStatus>()"))
        assertFalse(projectList.contains("remember { NodeRuntimeManager.multiStatus(context) }"))
        assertFalse(terminal.contains("remember { mutableStateOf(NodeRuntimeManager.multiStatus(context)) }"))
        assertFalse(terminal.contains("NodeRuntimeManager.multiStatus(context)"))
        assertFalse(source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt").contains("NodeRuntimeManager.multiStatus(context)"))
        val projectClick = main.substringAfter("onProjectClick = { item ->").substringBefore("onDeleteProject =")
        assertTrue(projectClick.contains("projectOpenJob?.cancel()"))
        assertTrue(projectClick.contains("withContext(Dispatchers.IO)"))
        assertTrue(projectClick.contains("projectDir.walkTopDown().firstOrNull { it.isFile }"))
        assertFalse(projectClick.contains("editingFilePath = firstFile ?: \"\""))
        assertTrue(projectClick.contains("if (firstFile == null)"))
        assertFalse(projectClick.contains("projectDir.mkdirs()"))
        assertTrue(projectClick.indexOf("updateProjectLastOpened") > projectClick.indexOf("if (firstFile == null)"))
        assertTrue(main.contains("LaunchedEffect(currentScreen)"))
        assertTrue(main.contains("if (currentScreen != AppScreen.PROJECT_LIST) projectOpenJob?.cancel()"))
        val apkBuild = source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        assertTrue(apkBuild.contains("NodeRuntimeManager.cachedMultiStatus(context).installed"))
        assertTrue(projectList.contains("NodeRuntimeManager.cachedMultiStatus(context).installed"))
        val initialEnvironmentLoad = terminal.substringAfter("LaunchedEffect(Unit)").substringBefore("LaunchedEffect(installing)")
        assertTrue(initialEnvironmentLoad.contains("refreshRuntimeSnapshot(forceRefresh = false)"))
        assertTrue(terminal.contains("withContext(Dispatchers.IO) { scanRuntimeEnvironment(context, forceRefresh) }"))
        val installCompletion = terminal.substringAfter("LaunchedEffect(installing, nodeInstallState.installing)")
            .substringBefore("Scaffold(")
        assertTrue(installCompletion.contains("!installing && !nodeInstallState.installing"))
        assertTrue(installCompletion.contains("refreshRuntimeSnapshot(forceRefresh = true)"))
        assertFalse(onboarding.contains("mutableStateOf(AcsEnvironmentManager.status(context))"))
        assertTrue(onboarding.contains("withContext(Dispatchers.IO) { AcsEnvironmentManager.status(context) }"))
    }

    @Test
    fun nullableRuntimeAndFileDetailsCompileWithoutSmartCasts() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val fileTree = source("com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt")

        assertTrue(terminal.contains("import com.zfsn.visiodroidstudio.AcsEnvironmentStatus"))
        assertTrue(terminal.contains("runtimeStatus?.installed?.isNotEmpty() == true"))
        assertTrue(fileTree.contains("detailText?.let { detail ->"))
        assertTrue(fileTree.contains("text = detail"))
    }

    @Test
    fun runtimeRefreshKeepsStableCardAndCompactCopy() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val nodeCard = terminal.substringAfter("private fun NodeRuntimeCard(").substringBefore("private fun PhpRuntimeCard(")
        assertFalse(terminal.contains("使用官方 nodejs-mobile v18.20.4"))
        assertFalse(terminal.contains("官方 nodejs-mobile v18.20.4 Android zip"))
        assertTrue(terminal.contains("item(key = \"node-runtime\")"))
        val refreshButton = terminal.substringAfter("private fun RuntimeRefreshButton(")
            .substringBefore("private fun LogConsole(")
        assertTrue(refreshButton.contains("Modifier.width(116.dp)"))
        assertTrue(nodeCard.contains("RuntimeRefreshButton"))
        assertTrue(terminal.contains("Text(\"刷新\""))
        assertFalse(terminal.contains("刷新状态"))
    }

    @Test
    fun settingsUsesSixExplicitProductCategories() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        listOf(
            "外观与交互",
            "编辑器",
            "构建与运行时",
            "项目与存储",
            "安全与隐私",
            "备份与维护"
        ).forEach { category -> assertTrue("缺少设置分类：$category", settings.contains("SectionHeader(\"$category\")")) }
    }

    @Test
    fun runtimeSettingsAvoidPerCharacterSharedPreferencesWrites() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val apkBuild = source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        assertFalse(projectList.contains("putInt(\"php_port\", port"))
        assertFalse(projectList.contains("putInt(\"node_port\", port"))
        assertFalse(projectList.contains("putString(\"runtime_selected_abis\", next.joinToString"))
        assertFalse(projectList.contains("putBoolean(\"php_include_runtime\", it).apply()"))
        assertFalse(terminal.contains("putString(NodeRuntimeManager.PREF_MANIFEST_URL, customNodeSourceUrl).apply()"))
        assertFalse(terminal.contains("putString(\"node_runtime_install_abis\", next.joinToString"))
        val phpDialog = apkBuild.substringAfter("if (showPhpSettings)").substringBefore("if (showBuildStats)")
        assertFalse(phpDialog.contains("onPortChange = {\n                phpPort = it.filter(Char::isDigit).take(5)\n                savePrefs()"))
        assertFalse(phpDialog.contains("onNodePortChange = {\n                nodePort = it.filter(Char::isDigit).take(5)\n                savePrefs()"))
        assertTrue(phpDialog.contains("onConfirm = {\n                savePrefs()"))
        assertTrue(phpDialog.indexOf("onConfirm = {") < phpDialog.indexOf("onDismiss = {"))
        assertTrue(terminal.contains("fun persistRuntimeSettings()"))
        val nodeInstall = terminal.substringAfter("item(key = \"node-runtime\")").substringBefore("item(key = \"php-runtime\")")
        assertTrue(nodeInstall.indexOf("persistRuntimeSettings()") < nodeInstall.indexOf("NodeRuntimeBackgroundInstaller.start"))
        val runtimePersistence = terminal.substringAfter("fun persistRuntimeSettings()").substringBefore("fun refreshRuntimeSnapshot")
        assertTrue(runtimePersistence.contains("SettingsRepository.edit(context)"))
        assertTrue(runtimePersistence.contains("putString(\n                NodeRuntimeManager.PREF_MANIFEST_URL"))
        val deleteDialog = terminal.substringAfter("pendingDelete?.let").substringBefore("private fun EnvironmentInstallCard")
        val deleteIo = deleteDialog.substringAfter("withContext(Dispatchers.IO) {").substringBefore("}")
        assertTrue(deleteIo.contains("EnvironmentComponentManager.delete(component)"))
        assertTrue(deleteDialog.contains("enabled = !deleting"))
        assertTrue(deleteDialog.contains("deleting = false"))
    }

    @Test
    fun projectGridAndSearchUseLightweightMotion() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val gridCard = source.substringAfter("fun ProjectGridCard(").substringBefore("fun ProjectCard(")
        val title = source.substringAfter("title = {").substringBefore("navigationIcon =")
        assertTrue(source.contains("ProjectGridCard"))
        assertTrue(source.contains("BasicTextField("))
        assertTrue(title.contains("if (isSearchActive)"))
        assertFalse(title.contains("AnimatedVisibility("))
        assertFalse(source.contains("label = \"search_bar_transition\""))
        assertFalse(source.contains("SearchBarDefaults.InputField("))
        assertTrue(gridCard.contains("label = \"grid_card_selection_scale\""))
        assertTrue(gridCard.contains(".scale(cardScale)"))
        assertTrue(gridCard.contains("MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)"))
        assertTrue(gridCard.contains("BorderStroke(2.dp, MaterialTheme.colorScheme.primary)"))
        assertTrue(gridCard.contains("Checkbox("))
        assertTrue(gridCard.contains("else null"))
        assertTrue(gridCard.contains("CardDefaults.cardElevation(defaultElevation = 0.dp)"))
        assertTrue(source.contains("onShareMultiple(selectedPaths)"))
        assertTrue(source.contains("requestDeleteMultiple()"))
        assertTrue(gridCard.contains("PhpProjectBadge("))
        assertTrue(gridCard.contains("backgroundColor = typeColor"))
        assertTrue(gridCard.contains("contentColor = Color.White"))
        assertTrue(source.contains("size(width = 44.dp, height = 26.dp)"))
        assertTrue(source.contains("fontSize = 14.sp"))
        assertFalse(source.contains("initialScale = 0.97f"))
    }

    @Test
    fun toolboxUsesAnimatedDrawerClippedCardsAndCheckedSwitches() {
        val source = source("com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt")
        assertTrue(source.contains("Icons.Default.Menu"))
        assertTrue(source.contains("slideInHorizontally"))
        assertTrue(source.contains("slideOutHorizontally"))
        assertTrue(source.contains("Surface(onClick = onClick"))
        assertTrue(source.contains("Icons.Default.Check"))
    }

    @Test
    fun previewAndEditorUseRequiredTitlesAndRenameFocusBehavior() {
        val preview = source("com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val editor = source("com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt")
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val dialogs = source("com/zfsn/visiodroidstudio/ui/editor/EditorDialogs.kt")
        val fileNameIndex = preview.indexOf("text = fileName")
        val htmlTitleIndex = preview.indexOf("text = htmlTitle")
        assertTrue(preview.contains("expandedHeight = 64.dp"))
        assertTrue(preview.contains("pageHtmlTitle"))
        assertTrue(preview.contains("LaunchedEffect(previewIdentity, contentRevision)"))
        assertTrue(preview.contains("pageHtmlTitle = previewDocumentState.pageTitle"))
        assertTrue(preview.contains("pageHtmlTitleTargetKey == previewIdentity"))
        assertTrue(preview.contains("PreviewLoadCallback"))
        assertTrue(preview.contains("fun preparePreviewTitleLoad("))
        assertTrue(preview.contains("identity: PreviewIdentity"))
        assertTrue(preview.contains("loadKey: Int"))
        assertTrue(preview.contains("val token = UUID.randomUUID().toString()"))
        assertTrue(preview.contains("appendQueryParameter(\"vds_title_token\", token)"))
        assertTrue(preview.contains("wv.tag = titleSession"))
        assertTrue(preview.contains("preparePreviewTitleLoad(liveUrl, loadIdentity, loadKey)"))
        assertTrue(preview.contains("override fun onPageFinished(view: WebView?, url: String?)"))
        assertTrue(preview.contains("previewSessionTracker.resolveCurrent(url)"))
        assertTrue(preview.contains("previewSessionTracker.isLatest(navigationSession)"))
        assertTrue(preview.contains("titleSession.identity != currentPreviewIdentity"))
        assertTrue(preview.contains("titleSession.loadKey != currentPreviewLoadKey"))
        assertTrue(preview.contains("decodeJavascriptString(rawTitle)"))
        assertFalse(preview.contains("pageHtmlTitle = title\n"))
        assertTrue(fileNameIndex >= 0)
        assertTrue(htmlTitleIndex > fileNameIndex)
        val portChip = preview.substringAfter("if (request.contentType == PreviewContentType.NODEJS || request.contentType == PreviewContentType.PHP) {")
            .substringBefore("if (request.contentType != PreviewContentType.NODEJS || !nodeRunScriptMode)")
        assertTrue(portChip.contains(".wrapContentWidth()"))
        assertTrue(portChip.contains(".widthIn(min = 72.dp, max = 152.dp)"))
        assertFalse(portChip.contains(".width(previewStatusWidth)"))
        assertFalse(preview.contains("title = {}"))
        assertTrue(editor.contains("\"pref_ui_show_filename_in_bar\""))
        assertTrue(editor.contains("prefs.getBoolean(\"pref_ui_show_filename\", true)"))
        assertTrue(editor.contains("text = currentFile.name"))
        assertTrue(editor.contains("RenameDialog("))
        assertTrue(main.contains("RenameDialog("))
        assertTrue(editor.contains("return@rename \"同名项已存在\""))
        assertTrue(main.contains("return@rename \"同名项已存在\""))
        assertFalse(editor.contains("TextFieldValue(file.name"))
        assertFalse(main.contains("newNameInput"))
        assertTrue(dialogs.contains("TextFieldValue(initialName, TextRange(0, initialName.length))"))
        assertTrue(dialogs.contains("FocusRequester()"))
        assertTrue(dialogs.contains("awaitFrame()"))
        assertTrue(dialogs.contains("ImeAction.Done"))
        assertTrue(dialogs.contains("var isSubmitting"))
        assertTrue(dialogs.contains("if (isSubmitting) return"))
        assertTrue(dialogs.contains("trimmedName == initialName"))
        assertTrue(dialogs.contains("enabled = !isSubmitting"))
        assertTrue(dialogs.contains("supportingText"))
        assertFalse(editor.contains("点击图标可导入 SVG 或 PNG"))
    }

    @Test
    fun environmentHeroShowsProgressOnlyForLoadedRuntimeState() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val summary = source.substringAfter("private fun EnvironmentSummaryCard(")
            .substringBefore("private fun StatusLine(")
        assertTrue(summary.contains("status: AcsEnvironmentStatus?"))
        assertTrue(summary.contains("error: String?"))
        assertTrue(summary.contains("if (status == null) \"正在检测\""))
        assertTrue(summary.contains("RuntimeRefreshButton(refreshing, onRefresh)"))
    }

    @Test
    fun acknowledgementsAvoidDuplicateHorizontalDonorListAndDenseMetadataRow() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")
        assertFalse(source.contains("LazyRow("))
        assertTrue(source.contains("val visibleDonors = if (donorsExpanded) donors.take(30) else donors.take(6)"))
        assertFalse(source.contains("donors.sortedByDescending"))
        assertTrue(source.contains("donors.size > 6"))
        assertTrue(source.contains("name = \"灵风\""))
        assertTrue(source.contains("name = \"房管吖\""))
        assertTrue(source.contains("qqUin = \"3925525187\""))
        assertTrue(source.contains("amount = \"¥4.00\""))
        assertTrue(source.contains("amount = \"¥9.00\""))
        assertTrue(source.contains("名称：\\nQQ号：\\n留言：\\n金额："))
        assertTrue(source.contains("赞助截图"))
        assertTrue(source.contains("开源许可证"))
        assertTrue(source.contains("QQ 联系开发者赞助"))
        assertFalse(source.contains("加入官方交流群"))
        assertFalse(source.contains("703978436"))
        assertFalse(source.contains("LibRow("))
    }

    @Test
    fun permissionCatalogCoversModernAndroidCapabilities() {
        val source = source("com/zfsn/visiodroidstudio/AndroidPermissionCatalog.kt")
        assertTrue(source.contains("android.permission.NEARBY_WIFI_DEVICES"))
        assertTrue(source.contains("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"))
        assertTrue(source.contains("android.permission.UWB_RANGING"))
        assertTrue(source.contains("android.permission.READ_BASIC_PHONE_STATE"))
        assertTrue(source.contains("android.permission.health.READ_HEART_RATE"))
    }

    @Test
    fun settingsResetRequiresConfirmationPreservesAssetsAndRefreshesVisibleState() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val topBar = settings.substringAfter("text = \"设置\"").substringBefore("colors = TopAppBarDefaults")
        val resetDialog = settings.substringAfter("if (showResetConfirmation)").substringBefore("if (showAutoProjectDialog)")

        assertTrue(settings.contains("Icons.Default.RestartAlt"))
        assertTrue(topBar.contains("contentDescription = \"恢复默认设置\""))
        assertTrue(topBar.contains("Modifier.size(48.dp)"))
        assertTrue(resetDialog.contains("恢复默认设置？"))
        listOf("项目", "备份", "字体", "配色").forEach {
            assertTrue("重置确认说明缺少：$it", resetDialog.contains(it))
        }
        assertTrue(settings.contains("SettingsRepository.resetToDefaults(context)"))
        assertTrue(settings.contains("resetGeneration++"))
        assertTrue(settings.contains("key(resetGeneration)"))
        assertTrue(settings.contains("SettingsResetResult.PartialFailure"))
        assertTrue(settings.contains("Toast.makeText"))
    }

    @Test
    fun settingsResetPreventsDuplicateConfirmationAndRefreshesAfterPartialFailure() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("var resetInProgress"))
        assertTrue(settings.contains("enabled = !resetInProgress"))
        assertTrue(settings.contains("SettingsResetResult.PartialFailure"))
        assertTrue(settings.substringAfter("SettingsResetResult.Success").contains("resetGeneration++"))
        assertTrue(settings.substringAfter("is SettingsResetResult.PartialFailure").contains("resetGeneration++"))
    }

    @Test
    fun settingsRefreshesKeepAlivePermissionsOnResumeAndStartsNewlyAllowedService() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("Lifecycle.Event.ON_RESUME"))
        assertTrue(settings.contains("LifecycleEventObserver"))
        assertTrue(settings.contains("KeepAliveHelper.startOverlayKeepAlive(context)"))
    }
}
