package com.zfsn.visiodroidstudio.mcp

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpUiIntegrationSourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun kotlinSource(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    private fun balancedBlock(source: String, anchor: String): String {
        val start = source.indexOf(anchor)
        require(start >= 0) { "Missing source anchor: $anchor" }
        val openingBrace = source.indexOf('{', start)
        require(openingBrace >= 0) { "Missing opening brace after: $anchor" }
        var depth = 0
        for (index in openingBrace until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(start, index + 1)
            }
        }
        error("Unclosed source block after: $anchor")
    }

    private fun sourceSection(source: String, startAnchor: String, endAnchor: String): String {
        val start = source.indexOf(startAnchor)
        require(start >= 0) { "Missing source anchor: $startAnchor" }
        val end = source.indexOf(endAnchor, start + startAnchor.length)
        require(end >= 0) { "Missing source anchor: $endAnchor" }
        return source.substring(start, end)
    }

    private fun animatedContentBlock(source: String, targetState: String): String {
        val target = "targetState = $targetState"
        val targetIndex = source.indexOf(target)
        require(targetIndex >= 0) { "Missing AnimatedContent target: $target" }
        val start = source.lastIndexOf("AnimatedContent(", targetIndex)
        require(start >= 0) { "Missing AnimatedContent before: $target" }
        val openingParenthesis = source.indexOf('(', start)
        var depth = 0
        var closingParenthesis = -1
        for (index in openingParenthesis until source.length) {
            when (source[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) {
                    closingParenthesis = index
                    break
                }
            }
        }
        require(closingParenthesis >= 0) { "Unclosed AnimatedContent arguments for: $target" }
        val contentStart = source.indexOf('{', closingParenthesis)
        require(contentStart >= 0) { "Missing AnimatedContent content for: $target" }
        val content = balancedBlock(source.substring(contentStart), "{")
        return source.substring(start, contentStart) + content
    }

    @Test
    fun balancedBlockRejectsMissingAnchor() {
        val failure = runCatching { balancedBlock("content", "missing") }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun settingsExposesOneDedicatedMcpEntry() {
        val settings = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")

        assertTrue(settings.contains("PreferenceGroup(heading = \"MCP 管理器\")"))
        assertTrue(settings.contains("\"打开 MCP 管理器\""))
        assertTrue(settings.contains("onOpenMcp"))
        assertFalse(settings.contains("McpManagerActivity::class.java"))
        assertFalse(settings.contains("\"启用 MCP 扩展\""))
        assertFalse(settings.contains("\"显示独立桌面图标\""))
        assertFalse(settings.contains("外部 Agent"))
    }

    @Test
    fun mcpUsesEndpointOnlyUntilServiceStops() {
        val controller = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpServerController.kt")
        val service = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpServerService.kt")
        val coordinator = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpServiceSessionCoordinator.kt")

        listOf(controller, service).forEach { source ->
            assertFalse(source.contains("token", ignoreCase = true))
            assertFalse(source.contains("Authorization"))
            assertFalse(source.contains("Bearer"))
            assertFalse(source.contains("expires", ignoreCase = true))
            assertFalse(source.contains("expiry", ignoreCase = true))
        }
        assertTrue(controller.contains("http://127.0.0.1:${'$'}port/mcp"))
        assertTrue(coordinator.contains("McpSessionGeneration(sessionId)"))
        assertTrue(service.contains("host = \"127.0.0.1\""))
        assertTrue(service.contains("ACTION_STOP"))
        assertFalse(controller.contains("ServerSocket(0)"))
        assertTrue(service.contains("port = port"))
        assertTrue(service.contains("markRunning(sessionId"))
        assertTrue(service.contains("127.0.0.1"))
    }

    @Test
    fun managerOwnsAllMcpControlsInCompactSingleColumnLayout() {
        val manager = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt")

        assertTrue(manager.contains("\"启动 MCP 服务\""))
        assertTrue(manager.contains("\"停止 MCP 服务\""))
        assertTrue(manager.contains("\"Endpoint\""))
        assertTrue(manager.contains("\"显示独立桌面图标\""))
        assertTrue(manager.contains("\"在项目长按菜单中显示\""))
        assertTrue(manager.contains("McpFeatureSettings.setLauncherEnabled"))
        assertTrue(manager.contains("McpFeatureSettings.setProjectMenuEnabled"))
        assertTrue(manager.contains("Modifier.heightIn(min = 48.dp)"))
        assertFalse(manager.contains("ExternalAiAssistant"))
        assertFalse(manager.contains("Authorization"))
        assertFalse(manager.contains("Agent"))
    }

    @Test
    fun endpointCopyActionsAreOnlyRenderedForRunningConnections() {
        val manager = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt")
        val projects = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val managerCard = balancedBlock(manager, "private fun McpConnectionCard(")
        val projectDialog = balancedBlock(projects, "private fun McpConnectionDialog(")

        assertTrue(managerCard.contains("connection.takeIf { it.running }?.let"))
        assertTrue(managerCard.contains("McpCopyRow(\"Endpoint\""))
        assertTrue(projectDialog.contains("state?.takeIf { it.running }?.let"))
        assertTrue(projectDialog.contains("McpConnectionValue("))
    }

    @Test
    fun projectMenuMcpEntryIsOptionalAndDoesNotLaunchAgent() {
        val projects = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val settings = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpFeatureSettings.kt")

        assertTrue(settings.contains("KEY_PROJECT_MENU_ENABLED"))
        assertTrue(settings.contains("fun isProjectMenuEnabled"))
        assertTrue(settings.contains("fun setProjectMenuEnabled"))
        assertTrue(projects.contains("McpFeatureSettings.isProjectMenuEnabled(context)"))
        assertTrue(projects.contains("label = \"启动 MCP 服务\""))
        assertFalse(projects.contains("ExternalAiAssistant"))
        assertFalse(projects.contains("打开 Agent"))
        assertFalse(projects.contains("AI Agent"))
        assertFalse(projects.contains("30 分钟"))
    }

    @Test
    fun productionSourcesContainNoFixedAgentLaunchContract() {
        val productionSources = File(root, "src/main/kotlin")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .associateWith(File::readText)
        val forbidden = listOf(
            "com.zfsn.vdsassistant",
            "ExternalAiAssistant.launch",
            "mcpToken",
            "MCP_TOKEN"
        )

        forbidden.forEach { contract ->
            val matches = productionSources.filterValues { it.contains(contract) }.keys
            assertTrue("Forbidden fixed Agent contract '$contract' found in $matches", matches.isEmpty())
        }
        assertTrue(File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ExternalAiAssistant.kt").exists())
    }

    @Test
    fun serviceUsesStartIdSafeFailureStop() {
        val service = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpServerService.kt")
        val lifecycle = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpEngineLifecycle.kt")

        assertTrue(service.contains("McpServiceSessionCoordinator"))
        assertTrue(service.contains("McpEngineLifecycle"))
        assertTrue(lifecycle.contains("Mutex()"))
        assertTrue(lifecycle.contains("stopRunning()"))
        assertTrue(lifecycle.indexOf("stopRunning()") < lifecycle.indexOf("val engine = try"))
        assertTrue(service.contains("stopSelfResult(failedStartId)"))
        assertTrue(service.contains("if (stopSelfResult(failedStartId))"))
        assertTrue(service.indexOf("if (stopSelfResult(failedStartId))") < service.indexOf("McpServerController.markFailed"))
        assertTrue(service.contains("McpServerController.markStopped(stoppedSessionId)"))
        assertFalse(service.contains("markFailed(sessionId, error.message ?: \"MCP 服务启动失败\")\n                    stopSelf()"))
    }

    @Test
    fun mcpUsesMainNavigationAndLauncherForwarding() {
        val manifest = File(root, "src/main/AndroidManifest.xml").readText()
        val activity = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpManagerActivity.kt")
        val main = kotlinSource("com/zfsn/visiodroidstudio/MainActivity.kt")
        val motion = kotlinSource("com/zfsn/visiodroidstudio/ui/motion/VdsMotion.kt")
        val manager = kotlinSource("com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt")
        val mainScreenContent = animatedContentBlock(main, "currentScreen")
        val fadeEnter = sourceSection(
            motion,
            "val fadeEnter: EnterTransition =",
            "val fadeExit: ExitTransition ="
        )
        val fadeExit = sourceSection(
            motion,
            "val fadeExit: ExitTransition =",
            "val fadeContent: ContentTransform ="
        )
        val editorContent = balancedBlock(motion, "fun editorContent(")

        assertTrue(manifest.contains(".mcp.McpManagerActivity"))
        assertTrue(manifest.contains("android.intent.category.LAUNCHER"))
        assertTrue(activity.contains("MainActivity::class.java"))
        assertTrue(activity.contains("ACTION_OPEN_MCP"))
        assertTrue(activity.contains("finish()"))
        assertTrue(mainScreenContent.contains("AppScreen.MCP"))
        assertTrue(main.contains("McpManagerScreen("))
        assertTrue(main.contains("mcpReturnScreen"))
        assertTrue(main.contains("currentScreen = mcpReturnScreen"))
        assertTrue(mainScreenContent.contains("VdsMotion.settingsRouteContent(settingsNavigationForward(initialState, targetState))"))
        assertTrue(mainScreenContent.contains("VdsMotion.fadeContent"))
        assertFalse(main.contains("appScreenDepth("))
        assertFalse(motion.contains("fun screenContent("))
        assertTrue(manager.contains("ExpressiveSwitch("))
        assertTrue(manager.contains("enabled = selectedProjectPath != null && configuredPort != null"))
        assertTrue(manager.contains("connection.error != null -> \"服务启动失败\""))
        assertTrue(manager.contains("McpToolRegistry.toolNames.size"))
        assertTrue(manager.contains("文件删除"))
        assertTrue(manager.contains("批量范围读取"))
        assertTrue(fadeEnter.contains(") + scaleIn("))
        assertTrue(fadeEnter.contains("initialScale = 0.985f"))
        assertTrue(fadeExit.contains(") + scaleOut("))
        assertTrue(fadeExit.contains("targetScale = 0.995f"))
        val settingsMotion = motion.substringAfter("fun settingsRouteContent")
            .substringBefore("fun editorContent")
        assertTrue(settingsMotion.contains("initialScale = 0.992f"))
        assertTrue(editorContent.contains(") + scaleIn("))
        assertTrue(editorContent.contains("initialScale = 0.992f"))
        assertTrue(editorContent.contains("fadeExit + scaleOut("))
        assertTrue(editorContent.contains("targetScale = 0.998f"))
    }

    @Test
    fun settingsKeepsMcpEntryWithoutSearchLayoutAnchors() {
        val settings = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")

        assertFalse(settings.contains("BringIntoViewRequester"))
        assertFalse(settings.contains("SearchableSettingsSection("))
        val mcpSection = settings.substringAfter("PreferenceGroup(heading = \"MCP 管理器\")")
            .substringBefore("\"all_backup\" ->")
        assertTrue(mcpSection.contains("SettingsInfoCard("))
        assertTrue(mcpSection.contains("onClick = onOpenMcp"))
    }

    @Test
    fun settingsSearchDialogAndStateAreRemoved() {
        val settings = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")

        assertFalse(settings.contains("var settingsSearchDraft by remember { mutableStateOf(\"\") }"))
        assertFalse(settings.contains("var submittedSettingsSearchQuery by remember { mutableStateOf(\"\") }"))
        assertFalse(settings.contains("SettingSearchIndex.search(submittedSettingsSearchQuery)"))
        assertFalse(settings.contains("settingsSearchDraft = submittedSettingsSearchQuery"))
        assertFalse(settings.contains("contentDescription = \"搜索设置\""))
        assertFalse(settings.contains("submitSettingsSearch"))
        assertFalse(settings.contains("dismissSettingsSearch"))
    }

    @Test
    fun launcherUsesSharedIconAndMainAppProvidesLongPressShortcuts() {
        val manifest = File(root, "src/main/AndroidManifest.xml").readText()
        val shortcuts = File(root, "src/main/res/xml/shortcuts.xml").readText()
        val strings = File(root, "src/main/res/values/strings.xml").readText()

        assertTrue(manifest.contains("android:resource=\"@xml/shortcuts\""))
        assertTrue(manifest.contains("android:icon=\"@drawable/ic_launcher\""))
        assertTrue(manifest.contains("android:label=\"@string/mcp_tool_name\""))
        assertTrue(strings.contains("<string name=\"mcp_tool_name\">MCP 工具</string>"))
        assertTrue(shortcuts.contains("android:shortcutId=\"mcp_tools\""))
        assertTrue(shortcuts.contains("android:shortcutId=\"create_project\""))
        assertTrue(shortcuts.contains("android:shortcutId=\"developer_toolbox\""))
        assertTrue(shortcuts.contains("vds.action.OPEN_MCP"))
        assertTrue(shortcuts.contains("vds.action.CREATE_PROJECT"))
        assertTrue(shortcuts.contains("vds.action.OPEN_TOOLBOX"))
    }

    @Test
    fun leaderboardCaptchaAndLoginIndicatorKeepStableBounds() {
        val leaderboard = kotlinSource("com/zfsn/visiodroidstudio/LeaderboardScreen.kt")
        val captcha = leaderboard.substringAfter("private fun CaptchaRow(").substringBefore("private fun LoginPage(")
        val home = kotlinSource("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val leaderboardAction = home.substringAfter("onClick = onOpenLeaderboard").substringBefore("} else if (searchQuery.isNotEmpty())")

        assertTrue(captcha.contains("contentDescription = \"点击刷新验证码\""))
        assertTrue(Regex("Modifier\\s*\\.width\\(120\\.dp\\)\\s*\\.height\\(52\\.dp\\)").containsMatchIn(captcha))
        assertTrue(captcha.contains("Modifier.weight(1f)"))
        assertFalse(captcha.contains("Icons.Default.Refresh"))
        assertTrue(captcha.contains("maxLines = 1"))
        assertTrue(captcha.contains("softWrap = false"))
        assertFalse(leaderboardAction.contains("contentDescription = \"未登录\""))
        assertTrue(leaderboardAction.contains("BadgedBox("))
        assertTrue(leaderboardAction.contains("Badge("))
        assertTrue(leaderboardAction.contains("\"排行榜，未登录\""))
        assertTrue(leaderboardAction.contains("Modifier.size(48.dp)"))
    }
}
