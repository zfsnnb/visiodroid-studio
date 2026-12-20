package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task3RegistrationUiSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun captchaKeepsImageAndWeightedInputOnOneRow() {
        val source = source("com/zfsn/visiodroidstudio/LeaderboardScreen.kt")
        val captcha = source.substringAfter("private fun CaptchaRow(")
            .substringBefore("// ============================================================================\n// 登录页")

        assertTrue(captcha.contains("Modifier.width(120.dp).height(52.dp)"))
        assertTrue(captcha.contains("Row("))
        assertTrue(captcha.contains("Modifier.weight(1f)"))
        assertFalse(captcha.contains("refreshButton"))
        assertFalse(captcha.contains("Icons.Default.Refresh"))
        assertTrue(captcha.contains("maxLines = 1, softWrap = false"))
    }

    @Test
    fun loggedOutLeaderboardActionUsesInsetMaterialBadgeAndAccessibleTouchTarget() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val action = source.substringAfter("onClick = onOpenLeaderboard")
            .substringBefore("} else if (searchQuery.isNotEmpty())")

        assertTrue(action.contains("Modifier.size(48.dp)"))
        assertTrue(action.contains("BadgedBox"))
        assertTrue(action.contains("Badge("))
        assertTrue(action.contains("Modifier.size(48.dp)"))
        assertTrue(action.contains("padding(top = 2.dp, end = 2.dp)"))
        assertTrue(action.contains("\"排行榜，未登录\""))
        assertFalse(action.contains(".align(Alignment.TopEnd)"))
    }

    @Test
    fun registrationResponsesRefreshTheCachedCompletePolicy() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")
        val register = auth.substringAfter("suspend fun register(")
            .substringBefore("// ── 登录")
        val screen = source("com/zfsn/visiodroidstudio/LeaderboardScreen.kt")

        assertTrue(auth.contains("fun updateRegistrationPolicy(json: JSONObject)"))
        assertTrue(register.contains("updateRegistrationPolicy(json)"))
        assertTrue(auth.contains("userLimitEnabled"))
        assertTrue(auth.contains("maxRegisteredUsers"))
        assertTrue(auth.contains("registrationEnabled"))
        assertTrue(auth.contains("val errorCode: String = \"\""))
        assertTrue(register.contains("json.optString(\"code\""))
        assertTrue(screen.contains("registrationPolicy by UserAuthManager.registrationPolicyFlow.collectAsState()"))
        assertFalse(screen.contains("每台设备最多注册 3 个账号"))
    }

    @Test
    fun registrationPolicyUsesObservableUnknownStateUntilServerResponse() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")
        val screen = source("com/zfsn/visiodroidstudio/LeaderboardScreen.kt")

        assertTrue(auth.contains("registrationPolicyFlow"))
        assertTrue(auth.contains("MutableStateFlow(RegistrationPolicy())"))
        assertTrue(screen.contains("registrationPolicyFlow.collectAsState"))
        assertTrue(screen.contains("正在获取注册额度"))
        assertTrue(screen.contains("当前暂未开放注册"))
        assertTrue(screen.contains("registrationPolicy.registrationEnabled"))
        assertTrue(auth.contains("maxAccountsPerDevice: Int?"))
        assertTrue(auth.contains("registrationEnabled: Boolean = true"))
    }

    @Test
    fun registrationKeepsPasswordExactlyAsEntered() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")
        val register = auth.substringAfter("suspend fun register(")
            .substringBefore("// ── 登录")

        assertTrue(register.contains("val p  = password"))
        assertTrue(register.contains("errorCode = json.optString(\"code\""))
        assertTrue(register.contains("username.trim()"))
        assertFalse(register.contains("password.trim()"))
        assertTrue(register.contains("INVALID_DEVICE_INFO"))
    }

    @Test
    fun loginKeepsPasswordWhitespaceAndUsesStableFallbackCodes() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")
        val login = auth.substringAfter("suspend fun login(")
            .substringBefore("// ── ★ 修改用户名")

        assertTrue(login.contains("val u = username.trim()"))
        assertTrue(login.contains("val p = password"))
        assertFalse(login.contains("password.trim()"))
        assertTrue(login.contains("errorCode = \"INTERNAL_ERROR\""))
        assertTrue(auth.contains("fun stableAuthErrorCode"))
        assertTrue(auth.contains("\"PROTOCOL_ERROR\""))
    }

    @Test
    fun registrationPolicyDefaultsMatchBackendContract() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")

        assertTrue(auth.contains("deviceLimitEnabled = policy.optBoolean(\"deviceLimitEnabled\", true)"))
    }
}
