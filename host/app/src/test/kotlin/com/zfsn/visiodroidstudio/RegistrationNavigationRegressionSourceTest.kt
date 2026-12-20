package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationNavigationRegressionSourceTest {
    private val root = File("src/main/kotlin/com/zfsn/visiodroidstudio")

    private fun source(relativePath: String): String =
        root.resolve(relativePath).readText()

    @Test
    fun registrationAcceptsAllCollectedDeviceSignals() {
        val auth = source("UserAuthManager.kt")
        val backend = File("../../../backend/VisioDroidStudio/leaderboard_handler.php").readText()

        assertTrue(auth.contains("deviceIds.size > 10"))
        assertTrue(backend.contains("define('MAX_DEVICE_IDS',            10)"))
    }

    @Test
    fun registrationHasOneFeedbackSurfaceAndNoSecurityDisclosure() {
        val authScreen = source("ui/screens/AccountAuthScreen.kt")
        val registerSection = authScreen.substringAfter("private fun AccountRegisterFields")
            .substringBefore("@Composable\nprivate fun AccountTextField")

        assertTrue(registerSection.contains("FeedbackText(feedback)"))
        assertFalse(registerSection.contains("captchaError ="))
        assertFalse(registerSection.contains("注册时会采集 Root"))
    }

    @Test
    fun homeAccountEntryReturnsWithDrawerClosed() {
        val main = source("MainActivity.kt")
        val homeEntry = main.substringAfter("onOpenAccount = {")
            .substringBefore("},", missingDelimiterValue = "")

        assertTrue(homeEntry.contains("accountReturnTarget = AccountReturnTarget.PROJECT_LIST"))
        assertFalse(homeEntry.contains("PROJECT_LIST_DRAWER_OPEN"))
        val projectList = source("ui/screens/ProjectListScreen.kt")
        assertTrue(projectList.contains("SidebarSectionHeader(title = \"更多功能\")"))
    }
}
