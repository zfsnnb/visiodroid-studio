package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task2ProjectFlowSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun importsReturnStructuredResultsAndActivityFinishesWithCreatedPath() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val activity = source("com/zfsn/visiodroidstudio/CreateProjectActivity.kt")

        assertTrue(screen.contains("data class ProjectImportResult("))
        assertTrue(screen.contains("val success: Boolean"))
        assertTrue(screen.contains("val projectPath: String?"))
        assertTrue(screen.contains("val message: String"))
        assertFalse(screen.contains("result.contains(\"成功\")"))
        assertTrue(screen.contains("if (result.success && result.projectPath != null)"))
        assertTrue(screen.contains("onProjectImported(result.projectPath)"))
        assertTrue(activity.contains("onProjectImported = ::finishWithProjectPath"))
        assertTrue(activity.contains("Intent().putExtra(EXTRA_CREATED_PROJECT_PATH, projectPath)"))
        assertTrue(Regex("setResult\\(\\s*RESULT_OK").containsMatchIn(activity))
    }

    @Test
    fun homePublishesOneProjectWithoutImmediateFullReconciliation() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")
        val launcher = main.substringAfter("val createProjectLauncher =")
            .substringBefore("val showConsentAfterProjectHome")

        assertTrue(manager.contains("suspend fun publishProject(projectPath: String)"))
        assertTrue(manager.contains("upsertProjectListItem(_projectList.value, project)"))
        assertTrue(launcher.contains("projectManager.publishProjectInBackground(createdProjectPath)"))
        assertFalse(launcher.contains("PROJECT_RECONCILIATION_DELAY_MS"))
        assertFalse(launcher.contains("syncLocalProjects()"))
    }

    @Test
    fun projectListScanReadsMetadataOnceAndNeverMigratesOrWritesConfig() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")
        val scan = manager.substringAfter("private suspend fun scanDisk(")
            .substringBefore("suspend fun syncLocalProjects")
        val metadataReader = manager.substringAfter("private fun readProjectMetadata(")
            .substringBefore("private fun readStringField")
        val typeDetector = manager.substringAfter("private fun determineProjectType(")
            .substringBefore("\n}")

        assertFalse(scan.contains("findIconPath(dir)"))
        assertFalse(scan.contains("determineProjectType(dir)"))
        assertFalse(metadataReader.contains("migrateAndSanitize"))
        assertFalse(metadataReader.contains("writeText"))
        assertFalse(typeDetector.contains("readProjectMetadata"))
        assertTrue(manager.contains("private fun projectListItem(projectDir: File): ProjectListItem"))
        assertTrue(manager.contains("metadata.projectType ?: determineProjectType(projectDir)"))
        assertTrue(manager.contains("metadata.iconPath ?: findIconPath(projectDir)"))
        assertTrue(scan.contains("ProjectPublicationCoordinator.isVisibleProjectDirectory"))
        assertFalse(manager.contains("ProjectConfigSigningSanitizer"))
    }

    @Test
    fun createSubmissionIsSingleShotAndRecoversAfterFailure() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val activity = source("com/zfsn/visiodroidstudio/CreateProjectActivity.kt")
        val createButton = screen.substringAfter("private fun FloatingCreateButton(")
            .substringBefore("// ════════════════════════════════════════════════════════════")

        assertTrue(screen.contains("var isCreating by mutableStateOf(false)"))
        assertTrue(createButton.contains("if (!state.isFormValid || state.isCreating) return@Surface"))
        assertTrue(createButton.contains("state.isCreating = true"))
        assertTrue(createButton.contains("ExpressiveLoadingIndicator"))
        assertTrue(activity.contains("onProjectCreationFailed"))
        assertTrue(screen.contains("state.isCreating = false"))
        assertFalse(activity.contains("if (projectDir.exists())"))
    }

    @Test
    fun createSubmissionSnapshotsAllMutableProjectInfoInputsBeforeNameResolution() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val createButton = screen.substringAfter("private fun FloatingCreateButton(")
            .substringBefore("// ════════════════════════════════════════════════════════════")
        val beforeNameResolution = createButton.substringBefore("resolveCreateNames(")
        val afterNameResolution = createButton.substringAfter("resolveCreateNames(")

        assertTrue(beforeNameResolution.contains("val splashImagePathSnapshot = state.splashImagePath"))
        assertTrue(beforeNameResolution.contains("val selectedPermissionsSnapshot = state.selectedPermissions.toList()"))
        assertTrue(beforeNameResolution.contains("val apkCrashReportSnapshot = state.apkCrashReport"))
        assertTrue(beforeNameResolution.contains("val wvCrashReportSnapshot = state.wvCrashReport"))
        assertTrue(afterNameResolution.contains("splashImagePath = splashImagePathSnapshot"))
        assertTrue(afterNameResolution.contains("selectedPermissions = if (typeSnapshot == ProjectType.WEB) emptyList() else selectedPermissionsSnapshot"))
        assertTrue(afterNameResolution.contains("apkCrashReport = apkCrashReportSnapshot"))
        assertTrue(afterNameResolution.contains("webViewCrashReport = wvCrashReportSnapshot"))
        assertFalse(afterNameResolution.contains("state.splashImagePath"))
        assertFalse(afterNameResolution.contains("state.selectedPermissions"))
        assertFalse(afterNameResolution.contains("state.apkCrashReport"))
        assertFalse(afterNameResolution.contains("state.wvCrashReport"))
    }

    @Test
    fun advancedSectionsHaveNoRedundantOuterVisibilityWrapper() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val form = screen.substringAfter("BasicInfoSection(state = state)")
            .substringBefore("private fun ConfigTopBar(")

        assertFalse(form.contains("AnimatedVisibility(visible = state.selectedProjectType != ProjectType.WEB)"))
        assertTrue(form.contains("FeatureSwitchesSection("))
        assertTrue(form.contains("ProjectPermissionsSection(state = state)"))
        assertTrue(form.contains("StorageLocationSection(homeDirectory = homeDirectory)"))
    }

    @Test
    fun createButtonFloatsOverContentWithoutScaffoldBackground() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val scaffold = screen.substringAfter("Scaffold(")
            .substringBefore("private fun ConfigTopBar(")
        val button = screen.substringAfter("private fun FloatingCreateButton(")
            .substringBefore("// ════════════════════════════════════════════════════════════")

        assertFalse(scaffold.contains("bottomBar = {"))
        assertTrue(scaffold.contains("FloatingCreateButton("))
        assertTrue(scaffold.contains(".padding(paddingValues)"))
        assertTrue(scaffold.contains("Spacer(Modifier.height(96.dp))"))
        assertTrue(scaffold.contains("Modifier.align(Alignment.BottomCenter)"))
        assertTrue(button.contains(".navigationBarsPadding()"))
        assertTrue(button.contains(".imePadding()"))
        assertFalse(button.contains(".padding(bottom = 28.dp)"))
        assertTrue(button.contains("Box(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)"))
        assertFalse(button.contains("Box(modifier = Modifier.fillMaxSize()"))
    }

    @Test
    fun creationAndImportsPublishOnlyFromHiddenStagingDirectories() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")

        assertTrue(manager.contains("ProjectPublicationCoordinator.createWorkspace"))
        assertTrue(manager.contains("projectCreator.createProject(projectConfig, activeWorkspace.stagingDirectory)"))
        assertTrue(manager.contains("ProjectPublicationCoordinator.publish(activeWorkspace)"))
        assertTrue(screen.contains("ProjectPublicationCoordinator.createWorkspace"))
        assertTrue(screen.contains("ProjectPublicationCoordinator.publish(workspace)"))
        assertTrue(screen.contains("ProjectPublicationCoordinator.markFailed"))
        assertFalse(screen.contains("catch (_: Exception) {}"))
        val zipImport = screen.substringAfter("private suspend fun importProjectZip(")
            .substringBefore("private fun copyDocumentFolder")
        assertTrue(zipImport.indexOf("openInputStream(zipUri)") < zipImport.indexOf("createWorkspace"))
    }

    @Test
    fun importsReuseUnifiedLayoutAndSafeProviderChildResolution() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val ensureConfig = screen.substringAfter("private fun ensureProjectConfig(")
            .substringBefore("\n}")
        val folderCopy = screen.substringAfter("private fun copyDocumentFolder(")
            .substringBefore("// ════════════════════════════════════════════════════════════\n//  确保项目有配置文件")

        assertTrue(ensureConfig.contains("ProjectPublicationCoordinator.detectProjectLayout(projectDir)"))
        assertFalse(screen.contains("private fun readExistingProjectLayout"))
        assertTrue(folderCopy.contains("ProjectPublicationCoordinator.resolveImportChild"))
        assertTrue(folderCopy.contains("stagingRoot"))
        assertTrue(folderCopy.contains("destination.exists()"))
        assertTrue(screen.contains("MAX_ZIP_ENTRY_BYTES"))
        assertTrue(screen.contains("MAX_ZIP_TOTAL_BYTES"))
        assertTrue(screen.contains("MAX_ZIP_ENTRIES"))
        assertTrue(screen.contains("MAX_ZIP_DEPTH"))
    }

    @Test
    fun createButtonUsesOneMeaningfulContentTransitionWithoutGeometryAnimationStack() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val button = screen.substringAfter("private fun FloatingCreateButton(")
            .substringBefore("// ════════════════════════════════════════════════════════════")

        assertTrue(button.contains("AnimatedContent("))
        assertFalse(button.contains("animateFloatAsState"))
        assertFalse(button.contains("animateColorAsState"))
        assertFalse(button.contains("animateDpAsState"))
        assertFalse(button.contains("animateContentSize"))
        assertTrue(button.contains(".heightIn(min = 56.dp)"))
    }

    @Test
    fun managerMarksAccessibleWorkspaceAndReportsMarkerFailure() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")
        val create = manager.substringAfter("suspend fun createProject(projectInfo: ProjectInfo)")
            .substringBefore("private fun launchCreationBackup")

        assertTrue(create.indexOf("var workspace: ProjectPublicationWorkspace? = null") < create.indexOf("try {"))
        assertTrue(create.contains("workspace?.let"))
        assertTrue(create.contains("markFailed"))
        assertTrue(create.contains("markerResult.message"))
    }

    @Test
    fun formSectionsAvoidContentSizeAndVisibilityAnimationStacking() {
        val screen = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val basic = screen.substringAfter("private fun BasicInfoSection(")
            .substringBefore("private fun WebSourceFields")
        val expandable = screen.substringAfter("private fun ExpandableFeatureSwitchRow(")
            .substringBefore("private fun PackageProtectionSubPanel")

        assertFalse(basic.contains("animateContentSize"))
        assertTrue(basic.contains("AnimatedContent("))
        assertFalse(expandable.contains("animateContentSize"))
        assertTrue(expandable.contains("AnimatedVisibility("))
    }
}
