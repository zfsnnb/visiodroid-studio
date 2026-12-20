package com.zfsn.visiodroidstudio.ui.tools

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperToolboxNavigationSourceTest {
    private val root = File(System.getProperty("user.dir"))

    private fun functionBody(source: String, signature: String): String {
        val signatureStart = source.indexOf(signature)
        require(signatureStart >= 0) { "Missing function signature: $signature" }
        val bodyStart = source.indexOf('{', signatureStart)
        require(bodyStart >= 0) { "Missing function body: $signature" }
        var depth = 0
        for (index in bodyStart until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(bodyStart + 1, index)
                }
            }
        }
        error("Unclosed function body: $signature")
    }

    @Test
    fun topBarUsesAccountEntryAndSidebarOwnsToolboxEntry() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt").readText()
        assertTrue(source.contains("onOpenToolbox: () -> Unit"))
        assertEquals(1, Regex("onClick = onOpenToolbox").findAll(source).count())
        assertTrue(source.contains("IconButton(onClick = onOpenAccount)"))
        assertTrue(source.contains("contentDescription = \"账户信息\""))
        assertTrue(source.contains("SidebarSectionHeader(title = \"更多功能\")"))
        assertTrue(source.contains("title = \"开发者工具箱\""))
        assertFalse(source.contains("onOpenAIConfig"))
        assertFalse(source.contains("ExternalAiInstallDialog"))
        assertFalse(source.contains("Icons.Default.SmartToy"))
        assertFalse(source.contains("ExternalAiAssistant.launch"))
        assertFalse(source.contains("Intent.ACTION_VIEW"))
        assertFalse(source.contains("market://details?id="))
        assertFalse(source.contains("ExternalAiAssistant.PACKAGE_NAME"))
        assertTrue(root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ExternalAiAssistant.kt").exists())
        assertTrue(!source.contains("title = \"格式转换\""))
        assertTrue(!source.contains("title = \"二维码生成\""))
    }

    @Test
    fun mainNavigationIncludesToolboxAndAllTools() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        assertTrue(source.contains("TOOLBOX"))
        assertTrue(source.contains("JSON_TOOL"))
        assertTrue(source.contains("BASE64_TOOL"))
        assertTrue(source.contains("DeveloperToolboxScreen("))
        assertTrue(source.contains("JsonToolScreen("))
        assertTrue(source.contains("Base64ToolScreen("))
        assertTrue(source.contains("UrlToolScreen("))
        assertTrue(source.contains("HashToolScreen("))
        assertTrue(source.contains("TimestampToolScreen("))
        assertTrue(source.contains("UuidToolScreen("))
        assertTrue(source.contains("JwtToolScreen("))
        assertTrue(source.contains("RegexToolScreen("))
        assertTrue(source.contains("ColorToolScreen("))
        assertTrue(source.contains("PasswordToolScreen("))
        assertTrue(source.contains("TextStatsToolScreen("))
        assertTrue(source.contains("UnixPermissionToolScreen("))
        assertTrue(source.contains("CssGradientToolScreen("))
        assertTrue(source.contains("CssUnitToolScreen("))
        assertTrue(source.contains("XmlToolScreen("))
        assertTrue(source.contains("RadixToolScreen("))
        assertTrue(source.contains("StringEscapeToolScreen("))
        assertTrue(source.contains("TextCaseToolScreen("))
        assertTrue(source.contains("UnicodeToolScreen("))
        assertTrue(source.contains("SemVerToolScreen("))
        assertTrue(source.contains("Ipv4CidrToolScreen("))
        assertTrue(source.contains("TextDiffToolScreen("))
        assertTrue(source.contains("UrlAnalyzerToolScreen("))
        assertTrue(source.contains("HmacToolScreen("))
        assertTrue(source.contains("LineToolScreen("))
        assertTrue(source.contains("DateToolScreen("))
        assertTrue(source.contains("CertificateToolScreen("))
        assertTrue(source.contains("HtmlEntityToolScreen("))
        assertTrue(source.contains("AesGcmToolScreen("))
        assertTrue(source.contains("Pbkdf2ToolScreen("))
        assertTrue(source.contains("PemKeyToolScreen("))
        assertTrue(source.contains("DigestVerifyToolScreen("))
    }

    @Test
    fun toolboxRestoresCatalogStateAfterToolBackNavigation() {
        val main = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        val toolbox = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        assertTrue(main.contains("toolboxGridState"))
        assertTrue(main.contains("toolboxQuery"))
        assertTrue(main.contains("toolboxCategory"))
        assertTrue(toolbox.contains("gridState: LazyGridState"))
        assertTrue(toolbox.contains("query: String"))
        assertTrue(toolbox.contains("category: String"))
    }

    @Test
    fun projectCardLayoutUsesFixedTwoColumnSquareGrid() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt").readText()
        assertTrue(source.contains("CARD(\"四宫格\")"))
        assertTrue(source.contains("GridCells.Fixed(2)"))
        assertTrue(source.contains(".aspectRatio(1f)"))
    }

    @Test
    fun projectLayoutSwitchRestoresHistoricalAnimationAndStableAnchor() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt").readText()
        val applyLayoutMode = functionBody(source, "fun applyLayoutMode(mode: ProjectLayoutMode)")
        val projectContent = source.substringAfter("displayedProjects.isNotEmpty() -> {")
            .substringBefore("displayedProjects.isEmpty() -> {")
        assertTrue(projectContent.contains("AnimatedContent("))
        assertTrue(projectContent.contains("targetState = projectLayoutMode"))
        assertTrue(projectContent.contains("when (layoutMode)"))
        val anchorCapture = applyLayoutMode.indexOf("captureProjectLayoutAnchor(paths, visibleIndex)")
        val modeAssignment = applyLayoutMode.indexOf("projectLayoutMode = mode")
        val requestSubmit = applyLayoutMode.indexOf("positionRequest = PositionRequest.RestoreLayout(positionGeneration, anchor.path, mode.name)")
        assertTrue(anchorCapture >= 0)
        assertTrue(modeAssignment > anchorCapture)
        assertTrue(requestSubmit > modeAssignment)
        assertFalse(applyLayoutMode.contains("scrollCurrentLayoutToItem("))
        assertFalse(applyLayoutMode.contains("positionJob ="))
        assertTrue(source.contains("positionJob = coroutineScope.launch"))
        assertTrue(source.contains("if (decision.awaitMount) awaitLayoutMount(targetMode)"))
        assertTrue(source.contains("canApplyProjectLayoutRestore("))
        assertTrue(source.contains("resolveProjectLayoutAnchorIndex("))
        assertTrue(source.contains("scrollCurrentLayoutToItem(targetIndex, targetMode)"))
    }

    @Test
    fun toolboxUsesAnimatedSearchAndCategoryDrawer() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        assertTrue(source.contains("GridCells.Adaptive"))
        assertTrue(source.contains("Text(\"工具箱\""))
        assertTrue(source.contains("AnimatedVisibility"))
        assertTrue(source.contains("searchExpanded"))
        assertTrue(source.contains("categoryDrawerOpen"))
        assertTrue(source.contains("NavigationDrawerItem"))
        assertTrue(source.contains("fun categoryIcon(category: String)"))
        listOf("DataObject", "Transform", "Security", "Schedule", "Code", "TextFields", "Web").forEach {
            assertTrue(source.contains("Icons.Default.$it"))
        }
        assertTrue(source.contains("搜索 ${'$'}{tools.size} 个工具"))
        assertTrue(!source.contains("ToolboxOverview"))
        assertTrue(!source.contains("随手即用的开发工具"))
        assertTrue(source.contains("XML 格式化"))
        assertTrue(source.contains("进制转换"))
        assertTrue(source.contains("字符串转义"))
        assertTrue(source.contains("命名转换"))
        assertTrue(source.contains("Unicode 转换"))
        assertTrue(source.contains("语义版本比较"))
        assertTrue(source.contains("IPv4 CIDR 计算"))
        assertTrue(source.contains("文本差异比较"))
        assertTrue(source.contains("URL 分析器"))
        assertTrue(source.contains("HMAC 生成器"))
        assertTrue(source.contains("行处理工具"))
        assertTrue(source.contains("日期计算"))
        assertTrue(source.contains("证书查看器"))
        assertTrue(source.contains("HTML 实体转换"))
        assertTrue(source.contains("AES-GCM 加解密"))
        assertTrue(source.contains("PBKDF2 密钥派生"))
        assertTrue(source.contains("RSA/PEM 信息"))
        assertTrue(source.contains("摘要校验"))
        assertTrue(source.contains("HTTP Header 分析"))
        assertTrue(source.contains(".env 转换"))
        assertTrue(source.contains("Cron 字段规范化"))
        assertTrue(source.contains("URL 路径规范化"))
        assertTrue(source.contains("Cookie 解析"))
        assertTrue(source.contains("字节容量转换"))
        assertTrue(source.contains("User-Agent 摘要"))
        assertTrue(source.contains("PasswordVisualTransformation"))
        assertTrue(source.contains("listOf(\"读取元数据\" to ::inspectPemKey), sensitiveInput = true"))
        assertTrue(source.contains("ClipDescription.EXTRA_IS_SENSITIVE"))
        assertTrue(source.contains("sensitiveResult = true"))
        assertTrue(source.contains("val actionNonce = if (index == 0) generateAesGcmNonce().also { nonce = it } else nonce"))
        assertTrue(source.contains("onClear = { key = \"\"; nonce = \"\"; revealKey = false }"))
        assertTrue(source.contains("onClear = { password = \"\"; salt = \"\"; revealPassword = false }"))
        assertTrue(source.contains("onClear?.invoke()"))
        assertTrue(source.contains("operationGeneration++; input = \"\"; output = \"\"; error = null; revealInput = false; onClear?.invoke()"))
        assertFalse(source.contains("operationJob?.cancel()"))
        assertTrue(source.contains("rememberCoroutineScope()"))
        assertTrue(source.contains("withContext(Dispatchers.Default)"))
        assertTrue(source.contains("catch (cancelled: CancellationException) { throw cancelled }"))
        assertTrue(source.contains("if (running) return"))
        assertTrue(source.contains("enabled = !running"))
        assertTrue(source.contains("prepareAction = { index ->"))
        assertTrue(source.contains("actions.withIndex().chunked(2)"))
        assertTrue(source.contains("if (rowActions.size == 1) Spacer(Modifier.weight(1f))"))

        val main = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        val routes = mapOf(
            "UrlAnalyzer" to "URL_ANALYZER_TOOL",
            "Hmac" to "HMAC_TOOL",
            "Line" to "LINE_TOOL",
            "Date" to "DATE_TOOL",
            "Certificate" to "CERTIFICATE_TOOL",
            "HtmlEntity" to "HTML_ENTITY_TOOL",
            "AesGcm" to "AES_GCM_TOOL",
            "Pbkdf2" to "PBKDF2_TOOL",
            "PemKey" to "PEM_KEY_TOOL",
            "DigestVerify" to "DIGEST_VERIFY_TOOL",
            "CronNormalize" to "CRON_NORMALIZE_TOOL",
            "UrlPathNormalize" to "URL_PATH_NORMALIZE_TOOL",
            "CookieParser" to "COOKIE_PARSER_TOOL",
            "ByteCapacity" to "BYTE_CAPACITY_TOOL",
            "UserAgentSummary" to "USER_AGENT_SUMMARY_TOOL"
        )
        routes.forEach { (callback, screen) ->
            assertTrue(main.contains("onOpen${callback}Tool = { currentScreen = AppScreen.$screen }"))
            assertTrue(main.contains("AppScreen.$screen ->"))
            assertTrue(main.contains("${callback}ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })"))
        }
    }

    @Test
    fun task7ToolsAreCataloguedSearchableAndFullyRouted() {
        val toolbox = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        val main = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        val routes = mapOf(
            "JsonPointer" to "JSON_POINTER_TOOL",
            "JsonKeySort" to "JSON_KEY_SORT_TOOL",
            "LineEnding" to "LINE_ENDING_TOOL",
            "Whitespace" to "WHITESPACE_TOOL",
            "TextChunk" to "TEXT_CHUNK_TOOL",
            "Crc32" to "CRC32_TOOL",
            "Adler32" to "ADLER32_TOOL",
            "Base64Url" to "BASE64_URL_TOOL",
            "MarkdownEscape" to "MARKDOWN_ESCAPE_TOOL",
            "UrlComposer" to "URL_COMPOSER_TOOL"
        )
        listOf(
            "JSON Pointer", "JSON 键排序", "换行检测与转换", "空白可视化", "文本分块",
            "CRC32", "Adler32", "Base64 URL-safe", "Markdown 转义", "URL 组成器"
        ).forEach { assertTrue("missing catalog title: $it", toolbox.contains(it)) }
        listOf("rfc6901", "pretty", "crlf", "whitespace", "utf8 byte", "checksum", "urlsafe", "markdown", "scheme host").forEach {
            assertTrue("missing search keyword: $it", toolbox.contains(it))
        }
        routes.forEach { (callback, screen) ->
            assertTrue(toolbox.contains("onOpen${callback}Tool: () -> Unit"))
            assertTrue(main.contains("onOpen${callback}Tool = { currentScreen = AppScreen.$screen }"))
            assertTrue(main.contains("AppScreen.$screen -> ${callback}ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })"))
            assertTrue(main.contains("currentScreen == AppScreen.$screen"))
        }
    }

    @Test
    fun task2ToolsAreCataloguedSearchableAndFullyRouted() {
        val toolbox = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        val main = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        val routes = mapOf(
            "Base32" to "BASE32_TOOL",
            "Base58" to "BASE58_TOOL",
            "Ulid" to "ULID_TOOL",
            "NanoId" to "NANO_ID_TOOL",
            "Ipv6" to "IPV6_TOOL",
            "TimeZone" to "TIME_ZONE_TOOL",
            "SqlFormatter" to "SQL_FORMATTER_TOOL"
        )
        listOf("Base32 编解码", "Base58 编解码", "ULID 生成", "Nano ID 生成", "IPv6 工具", "时区转换", "SQL 基础格式化").forEach {
            assertTrue("missing catalog title: $it", toolbox.contains(it))
        }
        listOf("base32 rfc4648", "base58 bitcoin", "ulid", "nano id", "ipv6", "timezone zoneid", "sql format").forEach {
            assertTrue("missing search keyword: $it", toolbox.contains(it))
        }
        routes.forEach { (callback, screen) ->
            assertTrue(toolbox.contains("onOpen${callback}Tool: () -> Unit"))
            assertTrue(main.contains("onOpen${callback}Tool = { currentScreen = AppScreen.$screen }"))
            assertTrue(main.contains("AppScreen.$screen -> ${callback}ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })"))
            assertTrue(main.contains("currentScreen == AppScreen.$screen"))
        }
    }

    @Test
    fun toolDetailsUseMaterialThreeSectionsAndResultActions() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        assertTrue(source.contains("fun ToolIntroductionCard("))
        assertTrue(source.contains("Icons.Default.OfflineBolt"))
        assertFalse(source.contains("Text(\"本地处理\""))
        assertTrue(source.contains("ToolSection(\"输入内容\""))
        assertTrue(source.contains("ToolSection(\"参数设置\""))
        assertTrue(source.contains("Text(\"处理结果\""))
        assertTrue(source.contains("fun KeyValueRow("))
        assertTrue(source.contains("FontFamily.Monospace"))
        assertTrue(source.contains("Intent.ACTION_SEND"))
        assertTrue(source.contains("Text(\"分享\")"))
        assertTrue(source.contains("Text(\"复制\")"))
        assertTrue(source.contains("Text(\"清空\")"))
    }
}
