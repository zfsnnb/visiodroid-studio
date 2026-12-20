package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Test

class ProjectConfigStateTest {
    private val projectConfigSource = File(
        requireNotNull(System.getProperty("user.dir")),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectConfigScreen.kt"
    ).readText()

    @Test
    fun webShowsOnlyBasicSection() {
        assertEquals(
            setOf(ProjectConfigSection.BASIC),
            visibleProjectConfigSections(ProjectType.WEB)
        )
        assertFalse(projectConfigSource.contains("WEB_TECHNOLOGY"))
        assertFalse(projectConfigSource.contains("WebTechnologySection"))
    }

    @Test
    fun apkShowsOnlyAndroidPackagingAndSigningProtectionSections() {
        assertEquals(
            setOf(
                ProjectConfigSection.BASIC,
                ProjectConfigSection.ANDROID,
                ProjectConfigSection.ENTRY_AND_PACKAGING,
                ProjectConfigSection.SIGNING_AND_PROTECTION
            ),
            visibleProjectConfigSections(ProjectType.APK)
        )
    }

    @Test
    fun phpShowsOnlyBasicEntryAndRelatedPackagingSections() {
        assertEquals(
            setOf(
                ProjectConfigSection.BASIC,
                ProjectConfigSection.ENTRY_AND_PACKAGING,
                ProjectConfigSection.SIGNING_AND_PROTECTION
            ),
            visibleProjectConfigSections(ProjectType.PHP)
        )
        assertFalse(projectConfigSource.contains("PHP Runtime 与 WebView 壳"))
    }

    @Test
    fun phpProjectSourceCopyUsesNeutralProjectLanguage() {
        val copy = listOf(
            projectTypeDisplayDescription(ProjectType.PHP),
            projectSourceSummary(ProjectType.PHP),
            projectEntryDescription(ProjectType.PHP),
            projectQuickPackagingTitle(ProjectType.PHP),
            projectQuickPackagingDescription(ProjectType.PHP),
            projectCompilePackagingDescription(ProjectType.PHP),
            projectBundledResourceTitle(ProjectType.PHP),
            projectBundledResourceDescription(ProjectType.PHP),
            projectSdkDescription(ProjectType.PHP, ApkPackagingMode.SHELL)
        ).joinToString(" ")

        assertEquals("指定 PHP 项目的资源目录与入口文件", projectSourceSummary(ProjectType.PHP))
        assertEquals("项目启动时使用的入口文件", projectEntryDescription(ProjectType.PHP))
        assertEquals("PHP 项目", projectTypeDisplayDescription(ProjectType.PHP))
        assertEquals("随应用发布", projectBundledResourceTitle(ProjectType.PHP))
        listOf("APK", "Node", "壳", "Runtime", "WebView").forEach { forbidden ->
            assertFalse("PHP copy contains $forbidden", copy.contains(forbidden, ignoreCase = true))
        }
    }

    @Test
    fun createActionFloatsOverScrollableContentWithoutScaffoldBottomBar() {
        assertFalse(projectConfigSource.contains("bottomBar ="))
        assertTrue(projectConfigSource.contains("modifier         = Modifier.align(Alignment.BottomCenter)"))
        assertTrue(projectConfigSource.contains("Spacer(Modifier.height(96.dp))"))
    }

    @Test
    fun scrollContentConsumesImeInsetAlongsideFloatingAction() {
        assertTrue(
            projectConfigSource.contains(
                ".padding(paddingValues)\n                                    .consumeWindowInsets(paddingValues)\n                                    .imePadding()\n                                    .verticalScroll(rememberScrollState())"
            )
        )
        assertEquals(1, Regex("navigationBarsPadding\\(\\)").findAll(projectConfigSource).count())
    }

    @Test
    fun createAndImportSafetyWiringIsPreserved() {
        listOf(
            "if (!state.isFormValid || state.isCreating) return@Surface",
            "state.isCreating = true",
            "typeSnapshot",
            "appNameSnapshot",
            "ProjectImportResult",
            "onProjectImported(result.projectPath)",
            "stagingDirectory",
            "ProjectPublicationCoordinator.publish"
        ).forEach { expected -> assertTrue("Missing $expected", projectConfigSource.contains(expected)) }
    }

    @Test
    fun nodeShowsOnlyRuntimeEntryAndRelatedPackagingSections() {
        assertEquals(
            setOf(
                ProjectConfigSection.BASIC,
                ProjectConfigSection.NODE_RUNTIME,
                ProjectConfigSection.ENTRY_AND_PACKAGING,
                ProjectConfigSection.SIGNING_AND_PROTECTION
            ),
            visibleProjectConfigSections(ProjectType.NODEJS)
        )
    }

    @Test
    fun switchingThroughWebPreservesManuallyEnteredPackageName() {
        val state = ProjectConfigState()
        state.applyFastProjectTypeDefaults(ProjectType.APK)
        state.packageName = "dev.example.handwritten"

        state.applyFastProjectTypeDefaults(ProjectType.WEB)
        state.applyFastProjectTypeDefaults(ProjectType.NODEJS)

        assertEquals("dev.example.handwritten", state.packageName)
    }

    @Test
    fun switchingTypesStillReplacesAutomaticallyGeneratedPackageName() {
        val state = ProjectConfigState()

        state.applyFastProjectTypeDefaults(ProjectType.APK)
        state.applyFastProjectTypeDefaults(ProjectType.PHP)

        assertEquals("com.example.phpapp", state.packageName)
    }

    @Test
    fun clearingRestoredManualPackageReturnsToTypeDefaults() {
        val state = ProjectConfigState()
        state.applyFastProjectTypeDefaults(ProjectType.APK)
        state.packageName = "dev.example.handwritten"
        state.applyFastProjectTypeDefaults(ProjectType.WEB)
        state.applyFastProjectTypeDefaults(ProjectType.APK)
        state.packageName = ""

        state.applyFastProjectTypeDefaults(ProjectType.PHP)

        assertEquals("com.example.phpapp", state.packageName)
    }
}
