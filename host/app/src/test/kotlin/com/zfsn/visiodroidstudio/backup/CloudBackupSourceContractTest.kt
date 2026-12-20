package com.zfsn.visiodroidstudio.backup

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudBackupSourceContractTest {
    private val root = File("src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun localPruningExplicitlyExcludesCloudUploadDirectory() {
        val source = File(root, "BackupManager.kt").readText()
        val pruning = source.substringAfter("private fun pruneOldBackups(")
            .substringBefore("private fun pruneOldBackupsForProject")

        assertTrue(pruning.contains("it.name != CLOUD_UPLOADS_DIRECTORY"))
    }

    @Test
    fun screenUsesListItemsSinglePrimaryActionAndCollapsedTutorial() {
        val source = File(root, "ui/screens/CloudBackupScreen.kt").readText()

        assertTrue(source.contains("enum class CloudBackupRoute"))
        assertTrue(source.contains("AnimatedContent("))
        assertTrue(source.contains("transitionSpec = { VdsMotion.fadeContent }"))
        assertTrue(source.contains("CloudBackupConfigScreen("))
        assertTrue(source.contains("bottomBar ="))
        assertTrue(source.contains("Icons.Default.Help"))
        assertTrue(source.contains("CloudBackupTutorialDialog("))
        assertTrue(source.contains("ListItem("))
        assertTrue(source.contains("PasswordVisualTransformation"))
        assertTrue(source.contains("VisualTransformation.None"))
        assertTrue(source.contains("CloudBackupManager.validateConfig(draft)"))
        assertFalse(source.contains("CloudConfigDialog("))
        assertFalse(source.contains("CloudSection(\"配置教程\""))
        assertFalse(source.contains("AssistChip("))
        assertFalse(source.contains("CloudSectionCard("))
        assertTrue(source.contains("CloudBackupActivityCard("))
        assertTrue(source.contains("OutlinedCard("))
        assertTrue(source.contains("containerColor = Color.Transparent"))
        assertTrue(source.contains("shape = RoundedCornerShape(24.dp)"))
        assertTrue(source.contains("Modifier.fillMaxWidth()"))
        assertTrue(source.contains("verticalScroll(rememberScrollState())"))
        assertTrue(source.contains("VdsMotion.fadeContent"))
        assertFalse(source.contains("color = MaterialTheme.colorScheme.surfaceContainerLow\n        ) {\n            Column(Modifier.padding(12.dp)"))
    }

    @Test
    fun cloudBackupUsesFourPurposeBuiltVisualSections() {
        val source = File(root, "ui/screens/CloudBackupScreen.kt").readText()
        listOf("CloudBackupSummarySection(", "CloudBackupConfigurationSection(", "CloudBackupScopeSection(", "CloudBackupUploadSection(").forEach {
            assertTrue("云备份缺少结构：$it", source.contains(it))
        }
        assertTrue(source.contains("Modifier.heightIn(min = 48.dp)"))
        val main = source.substringAfter("LazyColumn(").substringBefore("item { Spacer")
        listOf("CloudBackupSummarySection", "CloudBackupConfigurationSection", "CloudBackupScopeSection", "CloudBackupUploadSection").forEach {
            assertTrue(Regex("item\\s*\\{\\s*$it").containsMatchIn(main))
        }
    }

    @Test
    fun betaOptInUsesExpressiveSwitchWithCheckedThumb() {
        val updateSource = File(root, "ui/screens/UpdateScreen.kt").readText()
        val expressiveSource = File(root, "ui/expressive/ExpressiveComponents.kt").readText()
        val betaCard = updateSource.substringAfter("private fun BetaProgramCard(")
            .substringBefore("// ============================================================================\n// 公告弹窗")

        assertTrue(betaCard.contains("ExpressiveSwitch("))
        assertTrue(betaCard.contains("BetaStatusSummary("))
        assertFalse(Regex("\\bSwitch\\(").containsMatchIn(betaCard))
        assertTrue(expressiveSource.contains("Icons.Default.Check"))
        assertTrue(expressiveSource.contains("thumbContent = if (checked)"))
    }

    @Test
    fun uploadFlowPersistsResultChecksNetworkAndPrunesOnSuccess() {
        val source = File(root, "CloudBackupManager.kt").readText()

        assertTrue(source.contains("ConnectivityManager"))
        assertTrue(source.contains("NET_CAPABILITY_NOT_METERED"))
        assertTrue(source.contains("TRANSPORT_WIFI"))
        assertTrue(source.contains("saveLastUploadResult"))
        assertTrue(source.contains("pruneCloudArchives"))
    }
}
