package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentSettingsNavigationContractTest {
    private val sourceRoot = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    private fun source(path: String) = sourceRoot.resolve(path).readText()

    @Test
    fun buildEnvironmentRemainsAnIndependentScreen() {
        val main = source("MainActivity.kt")
        val environment = source("ui/screens/TerminalEnvironmentScreen.kt")
        val route = main.substringAfter("AppScreen.TERMINAL_ENVIRONMENT ->")
            .substringBefore("AppScreen.TERMINAL_SETTINGS ->")

        assertTrue(route.contains("TerminalEnvironmentScreen("))
        assertFalse(route.contains("TerminalIntents.create"))
        listOf("SDK", "JDK", "Gradle", "NDK", "CMake", "Node.js", "PHP").forEach {
            assertTrue("编译环境缺少组件契约：$it", environment.contains(it))
        }
        listOf(
            "private object RuntimeEnvironmentScanCache",
            "BuildResourceVerifier.verify",
            "DownloadSourceCard(",
            "FullEnvironmentCleanupCard("
        ).forEach {
            assertTrue("编译环境缺少基线结构：$it", environment.contains(it))
        }
        assertFalse(environment.contains("TerminalRootfsCard()"))
        assertFalse(environment.contains("TerminalEnvironmentManagementCard()"))
        listOf(
            "RootFS安装状态",
            "RootFS下载地址",
            "终端环境备份与维护",
            "导出环境",
            "导入并恢复",
            "卸载终端环境"
        ).forEach { legacyCopy ->
            assertFalse("编译环境仍包含重复终端功能：$legacyCopy", environment.contains(legacyCopy))
        }
    }

    @Test
    fun terminalSettingsBackReturnsToSettings() {
        val main = source("MainActivity.kt")
        val route = main.substringAfter("AppScreen.TERMINAL_SETTINGS ->")
            .substringBefore("AppScreen.ONBOARDING_PREVIEW ->")

        assertTrue(route.contains("SettingsTerminalScreen(onBack = { currentScreen = AppScreen.SETTINGS })"))
    }

    @Test
    fun settingsResetIsDrivenByExternalScreenTransition() {
        val main = source("MainActivity.kt")

        assertTrue(main.contains("var previousScreen by remember"))
        assertTrue(main.contains("var resetSettingsOnNextEntry by remember"))
        assertTrue(main.contains("previousScreen == AppScreen.SETTINGS && !isSettingsDestination(currentScreen)"))
        assertTrue(main.contains("currentScreen == AppScreen.SETTINGS && resetSettingsOnNextEntry"))
        assertTrue(main.contains("settingsRoute = \"all\""))
        assertTrue(main.contains("settingsScrollState.scrollToItem(0)"))
        assertTrue(main.contains("settingsRoute = \"all_backup\""))
        assertTrue(main.contains("backupScrollState = settingsBackupScrollState"))
    }
}
