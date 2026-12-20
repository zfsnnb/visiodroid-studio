package com.zfsn.visiodroidstudio.ui.tools

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DeveloperTool(val title: String, val description: String, val category: String, val keywords: String, val icon: ImageVector, val open: () -> Unit)

private fun categoryIcon(category: String): ImageVector = when (category) {
    "数据处理" -> Icons.Default.DataObject
    "编码转换" -> Icons.Default.Transform
    "安全工具" -> Icons.Default.Security
    "时间工具" -> Icons.Default.Schedule
    "生成工具" -> Icons.Default.AutoAwesome
    "调试工具" -> Icons.Default.BugReport
    "转换工具" -> Icons.Default.SwapHoriz
    "文本工具" -> Icons.Default.TextFields
    "系统工具" -> Icons.Default.Memory
    "前端工具" -> Icons.Default.Code
    "Web 调试" -> Icons.Default.Web
    else -> Icons.Default.Apps
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperToolboxScreen(
    onBack: () -> Unit,
    gridState: LazyGridState,
    query: String,
    onQueryChange: (String) -> Unit,
    category: String,
    onCategoryChange: (String) -> Unit,
    onOpenJsonTool: () -> Unit,
    onOpenBase64Tool: () -> Unit,
    onOpenUrlTool: () -> Unit,
    onOpenHashTool: () -> Unit,
    onOpenTimestampTool: () -> Unit,
    onOpenUuidTool: () -> Unit,
    onOpenJwtTool: () -> Unit,
    onOpenRegexTool: () -> Unit,
    onOpenColorTool: () -> Unit,
    onOpenPasswordTool: () -> Unit,
    onOpenTextStatsTool: () -> Unit,
    onOpenUnixPermissionTool: () -> Unit,
    onOpenCssGradientTool: () -> Unit,
    onOpenCssUnitTool: () -> Unit,
    onOpenXmlTool: () -> Unit,
    onOpenRadixTool: () -> Unit,
    onOpenStringEscapeTool: () -> Unit,
    onOpenTextCaseTool: () -> Unit,
    onOpenUnicodeTool: () -> Unit,
    onOpenSemVerTool: () -> Unit,
    onOpenIpv4CidrTool: () -> Unit,
    onOpenTextDiffTool: () -> Unit,
    onOpenUrlAnalyzerTool: () -> Unit,
    onOpenHmacTool: () -> Unit,
    onOpenLineTool: () -> Unit,
    onOpenDateTool: () -> Unit,
    onOpenCertificateTool: () -> Unit,
    onOpenHtmlEntityTool: () -> Unit,
    onOpenAesGcmTool: () -> Unit,
    onOpenPbkdf2Tool: () -> Unit,
    onOpenPemKeyTool: () -> Unit,
    onOpenDigestVerifyTool: () -> Unit,
    onOpenJsonPathTool: () -> Unit,
    onOpenQueryStringTool: () -> Unit,
    onOpenHttpStatusTool: () -> Unit,
    onOpenMimeTypeTool: () -> Unit,
    onOpenHttpHeaderTool: () -> Unit,
    onOpenDotenvTool: () -> Unit,
    onOpenHexUtf8Tool: () -> Unit,
    onOpenJsonLinesTool: () -> Unit,
    onOpenCronNormalizeTool: () -> Unit,
    onOpenUrlPathNormalizeTool: () -> Unit,
    onOpenCookieParserTool: () -> Unit,
    onOpenByteCapacityTool: () -> Unit,
    onOpenUserAgentSummaryTool: () -> Unit,
    onOpenJsonPointerTool: () -> Unit,
    onOpenJsonKeySortTool: () -> Unit,
    onOpenLineEndingTool: () -> Unit,
    onOpenWhitespaceTool: () -> Unit,
    onOpenTextChunkTool: () -> Unit,
    onOpenCrc32Tool: () -> Unit,
    onOpenAdler32Tool: () -> Unit,
    onOpenBase64UrlTool: () -> Unit,
    onOpenMarkdownEscapeTool: () -> Unit,
    onOpenUrlComposerTool: () -> Unit,
    onOpenBase32Tool: () -> Unit,
    onOpenBase58Tool: () -> Unit,
    onOpenUlidTool: () -> Unit,
    onOpenNanoIdTool: () -> Unit,
    onOpenIpv6Tool: () -> Unit,
    onOpenTimeZoneTool: () -> Unit,
    onOpenSqlFormatterTool: () -> Unit
) {
    var searchExpanded by remember { mutableStateOf(query.isNotEmpty()) }
    var categoryDrawerOpen by remember { mutableStateOf(false) }
    val tools = listOf(
        DeveloperTool("JSON 工具", "格式化、压缩与校验 JSON", "数据处理", "json 格式化 压缩 校验", Icons.Default.DataObject, onOpenJsonTool),
        DeveloperTool("Base64 工具", "编码与解码 UTF-8 文本", "编码转换", "base64 编码 解码 文本", Icons.Default.Transform, onOpenBase64Tool),
        DeveloperTool("URL 编解码", "处理查询参数与 URL 特殊字符", "编码转换", "url uri percent 编码 解码 查询参数", Icons.Default.Link, onOpenUrlTool),
        DeveloperTool("哈希生成器", "生成 MD5 与 SHA 系列摘要", "安全工具", "hash md5 sha1 sha256 sha512 摘要 校验", Icons.Default.Fingerprint, onOpenHashTool),
        DeveloperTool("时间戳转换", "秒、毫秒时间戳与日期互转", "时间工具", "timestamp unix epoch 时间戳 日期 秒 毫秒", Icons.Default.Schedule, onOpenTimestampTool),
        DeveloperTool("UUID 生成器", "批量生成并定制 UUID 格式", "生成工具", "uuid guid 随机 唯一标识 批量", Icons.Default.AutoAwesome, onOpenUuidTool),
        DeveloperTool("JWT 解析器", "查看 Header 与 Payload 内容", "调试工具", "jwt token header payload bearer", Icons.Default.VpnKey, onOpenJwtTool),
        DeveloperTool("正则测试器", "测试表达式并定位匹配区间", "调试工具", "regex regexp 正则 匹配", Icons.Default.Rule, onOpenRegexTool),
        DeveloperTool("颜色转换", "解析 HEX 或 RGB 并输出三种格式", "转换工具", "color hex rgb hsl 颜色", Icons.Default.Palette, onOpenColorTool),
        DeveloperTool("密码生成器", "生成可定制的高强度随机密码", "生成工具", "password 密码 随机 安全", Icons.Default.Password, onOpenPasswordTool),
        DeveloperTool("文本统计", "统计字符、单词、行和字节", "文本工具", "text count word line byte 文本 字数", Icons.Default.TextFields, onOpenTextStatsTool),
        DeveloperTool("Unix 权限计算", "计算 chmod 八进制与符号权限", "系统工具", "unix linux chmod permission 权限", Icons.Default.AdminPanelSettings, onOpenUnixPermissionTool),
        DeveloperTool("CSS 渐变生成器", "预览并生成 linear-gradient 代码", "前端工具", "css gradient linear 渐变 background", Icons.Default.Gradient, onOpenCssGradientTool),
        DeveloperTool("CSS 单位转换", "换算 px、rem 与 em", "前端工具", "css px rem em unit 单位 字号", Icons.Default.Straighten, onOpenCssUnitTool),
        DeveloperTool("XML 格式化", "安全校验并缩进 XML 内容", "数据处理", "xml format pretty 格式化 校验", Icons.Default.Code, onOpenXmlTool),
        DeveloperTool("进制转换", "二、八、十与十六进制互转", "转换工具", "binary octal decimal hex 进制", Icons.Default.Calculate, onOpenRadixTool),
        DeveloperTool("字符串转义", "处理换行、制表符与引号", "编码转换", "escape unescape string 转义", Icons.Default.Translate, onOpenStringEscapeTool),
        DeveloperTool("命名转换", "转换常用代码命名风格", "文本工具", "camel pascal snake kebab case 命名", Icons.Default.TextFormat, onOpenTextCaseTool),
        DeveloperTool("Unicode 转换", "文本与 Unicode 码点互转", "编码转换", "unicode code point 码点 字符", Icons.Default.Language, onOpenUnicodeTool),
        DeveloperTool("语义版本比较", "按 SemVer 规则比较版本优先级", "调试工具", "semver version 版本 比较", Icons.Default.CompareArrows, onOpenSemVerTool),
        DeveloperTool("IPv4 CIDR 计算", "计算掩码、网络与广播地址", "系统工具", "ipv4 cidr subnet mask 子网", Icons.Default.Router, onOpenIpv4CidrTool),
        DeveloperTool("文本差异比较", "按行查看两段文本的差异", "文本工具", "text diff compare 文本 差异", Icons.Default.Compare, onOpenTextDiffTool),
        DeveloperTool("URL 分析器", "拆解协议、主机、路径与参数", "调试工具", "url uri parse query host 参数 分析", Icons.Default.TravelExplore, onOpenUrlAnalyzerTool),
        DeveloperTool("HMAC 生成器", "生成 SHA-256 或 SHA-512 消息认证码", "安全工具", "hmac sha256 sha512 secret 签名", Icons.Default.Key, onOpenHmacTool),
        DeveloperTool("行处理工具", "排序、去重并清理空行", "文本工具", "line sort unique deduplicate 行 排序 去重", Icons.Default.FormatLineSpacing, onOpenLineTool),
        DeveloperTool("日期计算", "计算日期间隔或顺延天数", "时间工具", "date days interval shift 日期 天数 间隔", Icons.Default.DateRange, onOpenDateTool),
        DeveloperTool("证书查看器", "读取 X.509 证书主题与有效期", "安全工具", "certificate x509 pem ssl tls 证书", Icons.Default.VerifiedUser, onOpenCertificateTool),
        DeveloperTool("HTML 实体转换", "编码与解码 HTML 保留字符", "编码转换", "html entity encode decode 实体 转义", Icons.Default.Html, onOpenHtmlEntityTool),
        DeveloperTool("AES-GCM 加解密", "使用本地密钥和 nonce 加解密文本", "安全工具", "aes gcm encrypt decrypt 加密 解密", Icons.Default.EnhancedEncryption, onOpenAesGcmTool),
        DeveloperTool("PBKDF2 密钥派生", "使用 HMAC-SHA256 从密码派生密钥", "安全工具", "pbkdf2 password salt 密钥 派生", Icons.Default.Password, onOpenPbkdf2Tool),
        DeveloperTool("RSA/PEM 信息", "读取 X.509 公钥或 PKCS#8 私钥元数据", "安全工具", "rsa pem x509 pkcs8 key 密钥", Icons.Default.Key, onOpenPemKeyTool),
        DeveloperTool("摘要校验", "安全比较文本与预期摘要", "安全工具", "digest hash verify sha 摘要 校验", Icons.Default.FactCheck, onOpenDigestVerifyTool),
        DeveloperTool("JSONPath", "按路径查询本地 JSON", "Web 调试", "jsonpath json 查询 路径", Icons.Default.DataObject, onOpenJsonPathTool),
        DeveloperTool("Query String", "解析与生成 URL 查询参数", "Web 调试", "query string url 参数", Icons.Default.Link, onOpenQueryStringTool),
        DeveloperTool("HTTP 状态码", "查询常见 HTTP 状态码含义", "Web 调试", "http status code 状态码", Icons.Default.Http, onOpenHttpStatusTool),
        DeveloperTool("MIME 类型", "扩展名与 MIME 类型互查", "Web 调试", "mime content type 扩展名", Icons.Default.InsertDriveFile, onOpenMimeTypeTool),
        DeveloperTool("HTTP Header 分析", "规范化名称并合并重复 Header", "Web 调试", "http header headers 请求头 响应头", Icons.Default.Http, onOpenHttpHeaderTool),
        DeveloperTool(".env 转换", "环境变量与 JSON 双向转换", "数据处理", "dotenv env environment json 环境变量", Icons.Default.Settings, onOpenDotenvTool),
        DeveloperTool("HEX / UTF-8", "文本与十六进制字节互转", "编码转换", "hex utf8 bytes 十六进制 文本", Icons.Default.Transform, onOpenHexUtf8Tool),
        DeveloperTool("JSON Lines", "逐行校验并格式化 JSON", "数据处理", "json lines ndjson 行号 校验", Icons.Default.DataObject, onOpenJsonLinesTool),
        DeveloperTool("Cron 字段规范化", "整理 5 或 6 字段 Cron 表达式", "时间工具", "cron schedule 定时 字段 规范化", Icons.Default.Schedule, onOpenCronNormalizeTool),
        DeveloperTool("URL 路径规范化", "清理重复分隔符与点路径", "Web 调试", "url path normalize 路径 规范化", Icons.Default.Route, onOpenUrlPathNormalizeTool),
        DeveloperTool("Cookie 解析", "按行查看 Cookie 名称、值与标记", "Web 调试", "cookie header parse 解析", Icons.Default.Cookie, onOpenCookieParserTool),
        DeveloperTool("字节容量转换", "换算字节与常用二进制容量", "转换工具", "byte kib mib gib 字节 容量 转换", Icons.Default.SdStorage, onOpenByteCapacityTool),
        DeveloperTool("User-Agent 摘要", "识别浏览器、系统与设备类型", "Web 调试", "user agent ua browser os device 摘要", Icons.Default.Devices, onOpenUserAgentSummaryTool),
        DeveloperTool("JSON Pointer", "按 RFC 6901 指针查询 JSON", "数据处理", "json pointer rfc6901 查询 数组", Icons.Default.DataObject, onOpenJsonPointerTool),
        DeveloperTool("JSON 键排序", "递归排序键并输出 pretty JSON", "数据处理", "json key sort pretty 递归 排序", Icons.Default.SortByAlpha, onOpenJsonKeySortTool),
        DeveloperTool("换行检测与转换", "检测并转换 LF、CRLF 与 CR", "文本工具", "line ending lf crlf cr 换行", Icons.Default.FormatLineSpacing, onOpenLineEndingTool),
        DeveloperTool("空白可视化", "辨识 space、tab、CR 与 LF", "文本工具", "whitespace space tab cr lf 空白 可视化", Icons.Default.Visibility, onOpenWhitespaceTool),
        DeveloperTool("文本分块", "按字符、UTF8 byte 或行分块", "文本工具", "chunk text character utf8 byte line 分块", Icons.Default.ViewStream, onOpenTextChunkTool),
        DeveloperTool("CRC32", "计算 UTF-8 文本 CRC32 checksum", "数据处理", "crc32 checksum 校验和", Icons.Default.Fingerprint, onOpenCrc32Tool),
        DeveloperTool("Adler32", "计算 UTF-8 文本 Adler32 checksum", "数据处理", "adler32 checksum 校验和", Icons.Default.Fingerprint, onOpenAdler32Tool),
        DeveloperTool("Base64 URL-safe", "无 padding 编码并兼容解码", "编码转换", "base64 urlsafe padding 编码 解码", Icons.Default.Transform, onOpenBase64UrlTool),
        DeveloperTool("Markdown 转义", "转义 Markdown 特殊字符", "文本工具", "markdown escape 特殊字符 转义", Icons.Default.Code, onOpenMarkdownEscapeTool),
        DeveloperTool("URL 组成器", "由 scheme host 等组成合法 URL", "Web 调试", "url composer scheme host port path query fragment", Icons.Default.Link, onOpenUrlComposerTool),
        DeveloperTool("Base32 编解码", "RFC 4648 编码与解码", "编码转换", "base32 rfc4648 编码 解码", Icons.Default.Transform, onOpenBase32Tool),
        DeveloperTool("Base58 编解码", "适合短标识的无歧义编码", "编码转换", "base58 bitcoin 编码 解码", Icons.Default.Transform, onOpenBase58Tool),
        DeveloperTool("ULID 生成", "生成可排序的 26 位标识", "生成工具", "ulid sortable id 标识", Icons.Default.AutoAwesome, onOpenUlidTool),
        DeveloperTool("Nano ID 生成", "生成 URL-safe 随机标识", "生成工具", "nano id nanoid random 标识", Icons.Default.AutoAwesome, onOpenNanoIdTool),
        DeveloperTool("IPv6 工具", "压缩、展开并识别地址类型", "系统工具", "ipv6 address compress expand 地址", Icons.Default.Router, onOpenIpv6Tool),
        DeveloperTool("时区转换", "在 IANA 时区之间转换时间", "时间工具", "timezone zoneid iana utc 时区 转换", Icons.Default.Schedule, onOpenTimeZoneTool),
        DeveloperTool("SQL 基础格式化", "整理常用 SQL 子句与空白", "数据处理", "sql format select insert 格式化", Icons.Default.Storage, onOpenSqlFormatterTool)
    )
    val visible = tools.filter { tool ->
        (category == "全部" || tool.category == category) && query.trim().let { it.isEmpty() || listOf(tool.title, tool.description, tool.keywords).any { value -> value.contains(it, true) } }
    }
    val categories = listOf("全部") + tools.map(DeveloperTool::category).distinct()
    Box(Modifier.fillMaxSize()) {
        Scaffold(topBar = { TopAppBar(
            title = { Text("工具箱", fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
            actions = {
                IconButton(onClick = { searchExpanded = !searchExpanded }) { Icon(Icons.Default.Search, "搜索") }
                IconButton(onClick = { categoryDrawerOpen = true }) { Icon(Icons.Default.Menu, "分类") }
            }
        ) }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(query, onQueryChange, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), label = { Text("搜索 ${tools.size} 个工具") }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (query.isNotEmpty()) IconButton({ onQueryChange("") }) { Icon(Icons.Default.Close, "清除搜索") } }, singleLine = true, shape = RoundedCornerShape(18.dp))
            }
            if (visible.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TextButton(onClick = { onQueryChange(""); onCategoryChange("全部") }) { Text("未找到工具，清除筛选") } }
            else LazyVerticalGrid(state = gridState, columns = GridCells.Adaptive(156.dp), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                gridItems(visible, key = { it.title }) { tool -> ToolCatalogCard(tool) }
            }
        }
        }
        AnimatedVisibility(
            visible = categoryDrawerOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150))
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)).clickable { categoryDrawerOpen = false })
        }
        AnimatedVisibility(
            visible = categoryDrawerOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(240)) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(150))
        ) {
            Surface(
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.78f),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                tonalElevation = 8.dp
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item { Text("工具分类", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { Text("${tools.size} 个工具", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(categories) { item ->
                        val count = if (item == "全部") tools.size else tools.count { it.category == item }
                        NavigationDrawerItem(
                            label = { Text("$item ($count)") },
                            selected = category == item,
                            onClick = { onCategoryChange(item); categoryDrawerOpen = false },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            icon = { Icon(categoryIcon(item), null) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCatalogCard(tool: DeveloperTool) {
    val onClick = tool.open
    Surface(onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 148.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(tool.icon, null, Modifier.padding(9.dp).size(23.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ArrowOutward, "打开", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(tool.title, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Text(tool.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable fun JsonToolScreen(onBack: () -> Unit) = TransformToolScreen("JSON 工具", "输入 JSON 内容", onBack, listOf("格式化" to ::formatJson, "压缩" to ::minifyJson))
@Composable fun Base64ToolScreen(onBack: () -> Unit) = TransformToolScreen("Base64 工具", "输入文本或 Base64 内容", onBack, listOf("编码" to ::encodeBase64, "解码" to ::decodeBase64))
@Composable fun UrlToolScreen(onBack: () -> Unit) = TransformToolScreen("URL 编解码", "输入文本或 URL 编码内容", onBack, listOf("编码" to ::encodeUrl, "解码" to ::decodeUrl))
@Composable fun JsonPathToolScreen(onBack: () -> Unit) = TransformToolScreen("JSONPath", "第一行输入路径，第二行输入 JSON", onBack, listOf("查询" to ::queryJsonPath))
@Composable fun QueryStringToolScreen(onBack: () -> Unit) = TransformToolScreen("Query String", "解析时输入参数串，生成时每行输入 key=value", onBack, listOf("解析" to ::parseQueryString, "生成" to ::buildQueryString))
@Composable fun HttpStatusToolScreen(onBack: () -> Unit) = TransformToolScreen("HTTP 状态码", "输入数字状态码", onBack, listOf("查询" to ::lookupHttpStatus))
@Composable fun MimeTypeToolScreen(onBack: () -> Unit) = TransformToolScreen("MIME 类型", "输入扩展名或 MIME 类型", onBack, listOf("查询" to ::lookupMimeType))
@Composable fun HttpHeaderToolScreen(onBack: () -> Unit) = TransformToolScreen("HTTP Header 分析", "每行输入一个 Header，例如 Content-Type: application/json", onBack, listOf("分析" to ::analyzeHttpHeaders))
@Composable fun DotenvToolScreen(onBack: () -> Unit) = TransformToolScreen(".env 转换", "输入 .env 内容或 JSON 对象", onBack, listOf(".env 转 JSON" to ::dotenvToJson, "JSON 转 .env" to ::jsonToDotenv))
@Composable fun HexUtf8ToolScreen(onBack: () -> Unit) = TransformToolScreen("HEX / UTF-8", "输入文本或 HEX 字节", onBack, listOf("UTF-8 转 HEX" to ::utf8ToHex, "HEX 转 UTF-8" to ::hexToUtf8), runInBackground = true)
@Composable fun JsonLinesToolScreen(onBack: () -> Unit) = TransformToolScreen("JSON Lines", "每行输入一个 JSON 值", onBack, listOf("逐行校验" to ::parseJsonLines), runInBackground = true)
@Composable fun CronNormalizeToolScreen(onBack: () -> Unit) = TransformToolScreen("Cron 字段规范化", "输入 5 或 6 字段 Cron 表达式", onBack, listOf("规范化" to ::normalizeCronFields))
@Composable fun UrlPathNormalizeToolScreen(onBack: () -> Unit) = TransformToolScreen("URL 路径规范化", "输入 URL 或路径", onBack, listOf("规范化" to ::normalizeUrlPath))
@Composable fun CookieParserToolScreen(onBack: () -> Unit) = TransformToolScreen("Cookie 解析", "输入 Cookie Header 内容", onBack, listOf("解析" to ::parseCookieHeader))
@Composable fun ByteCapacityToolScreen(onBack: () -> Unit) = TransformToolScreen("字节容量转换", "输入字节数或容量，例如 1.5 MiB", onBack, listOf("转换" to ::convertByteCapacity))
@Composable fun UserAgentSummaryToolScreen(onBack: () -> Unit) = TransformToolScreen("User-Agent 摘要", "输入 User-Agent 字符串", onBack, listOf("生成摘要" to ::summarizeUserAgent))

@Composable fun JsonPointerToolScreen(onBack: () -> Unit) = TransformToolScreen("JSON Pointer", "第一行输入 Pointer，第二行输入 JSON；空 Pointer 查询根", onBack, listOf("查询" to ::queryJsonPointer))
@Composable fun JsonKeySortToolScreen(onBack: () -> Unit) = TransformToolScreen("JSON 键排序", "输入 JSON 内容", onBack, listOf("递归排序" to ::sortJsonKeys))
@Composable fun LineEndingToolScreen(onBack: () -> Unit) = TransformToolScreen("换行检测与转换", "输入待检测或转换的文本", onBack, listOf(
    "检测" to ::detectLineEndings,
    "转 LF" to { convertLineEndings(it, LineEnding.LF) },
    "转 CRLF" to { convertLineEndings(it, LineEnding.CRLF) },
    "转 CR" to { convertLineEndings(it, LineEnding.CR) }
))
@Composable fun WhitespaceToolScreen(onBack: () -> Unit) = TransformToolScreen("空白可视化", "space 显示为 ·，tab 显示为 →，CR/LF 显示为控制符", onBack, listOf("可视化" to ::visualizeWhitespace))
@Composable fun TextChunkToolScreen(onBack: () -> Unit) = TransformToolScreen("文本分块", "第一行输入正整数块大小，第二行开始输入文本", onBack, listOf(
    "按字符" to { chunkTextInput(it, ChunkMode.CHARACTERS) },
    "按 UTF-8 字节" to { chunkTextInput(it, ChunkMode.UTF8_BYTES) },
    "按行" to { chunkTextInput(it, ChunkMode.LINES) }
))
@Composable fun Crc32ToolScreen(onBack: () -> Unit) = TransformToolScreen("CRC32", "输入 UTF-8 文本", onBack, listOf("计算" to ::calculateCrc32))
@Composable fun Adler32ToolScreen(onBack: () -> Unit) = TransformToolScreen("Adler32", "输入 UTF-8 文本", onBack, listOf("计算" to ::calculateAdler32))
@Composable fun Base64UrlToolScreen(onBack: () -> Unit) = TransformToolScreen("Base64 URL-safe", "输入文本或 URL-safe Base64", onBack, listOf("编码" to ::encodeBase64UrlSafe, "解码" to ::decodeBase64UrlSafe))
@Composable fun MarkdownEscapeToolScreen(onBack: () -> Unit) = TransformToolScreen("Markdown 转义", "输入 Markdown 文本", onBack, listOf("转义" to ::escapeMarkdown))
@Composable fun UrlComposerToolScreen(onBack: () -> Unit) = TransformToolScreen("URL 组成器", "每行输入 key=value；支持 scheme、host、port、path、query、fragment", onBack, listOf("组成 URL" to ::composeUrl))
@Composable fun Base32ToolScreen(onBack: () -> Unit) = TransformToolScreen("Base32", "输入文本或 Base32 内容", onBack, listOf("编码" to ::encodeBase32, "解码" to ::decodeBase32))
@Composable fun Base58ToolScreen(onBack: () -> Unit) = TransformToolScreen("Base58", "输入文本或 Base58 内容", onBack, listOf("编码" to ::encodeBase58, "解码" to ::decodeBase58))
@Composable fun Ipv6ToolScreen(onBack: () -> Unit) = TransformToolScreen("IPv6 工具", "输入 IPv6 地址", onBack, listOf("分析地址" to ::analyzeIpv6))
@Composable fun SqlFormatterToolScreen(onBack: () -> Unit) = TransformToolScreen("SQL 格式化", "输入 SELECT 或 INSERT SQL", onBack, listOf("格式化" to ::formatSqlBasic), runInBackground = true)

@Composable fun UlidToolScreen(onBack: () -> Unit) {
    var count by remember { mutableStateOf("10") }
    TransformToolScreen("ULID 生成器", "生成数量", onBack, listOf("生成 ULID" to { generateUlids(count.toIntOrNull() ?: 0) }), showInput = false, options = {
        OutlinedTextField(count, { count = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("数量（1-100）") }, singleLine = true)
    })
}

@Composable fun NanoIdToolScreen(onBack: () -> Unit) {
    var count by remember { mutableStateOf("10") }; var length by remember { mutableStateOf("21") }
    TransformToolScreen("Nano ID 生成器", "生成参数", onBack, listOf("生成 Nano ID" to { generateNanoIds(count.toIntOrNull() ?: 0, length.toIntOrNull() ?: 0) }), showInput = false, options = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(count, { count = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("数量") }, singleLine = true)
            OutlinedTextField(length, { length = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("长度") }, singleLine = true)
        }
    })
}

@Composable fun TimeZoneToolScreen(onBack: () -> Unit) {
    var source by remember { mutableStateOf("UTC") }; var target by remember { mutableStateOf("Asia/Shanghai") }
    TransformToolScreen("时区转换", "输入 yyyy-MM-dd HH:mm:ss", onBack, listOf("转换" to { convertTimeZone(it, source, target) }), options = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(source, { source = it }, Modifier.fillMaxWidth(), label = { Text("源时区") }, singleLine = true)
            OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), label = { Text("目标时区") }, singleLine = true)
        }
    })
}

private fun chunkTextInput(input: String, mode: ChunkMode): ToolTransformResult {
    val parts = input.split("\n", limit = 2)
    if (parts.size < 2) return ToolTransformResult.Error("请用第一行输入块大小，第二行开始输入文本")
    val size = parts[0].trim().toIntOrNull() ?: return ToolTransformResult.Error("块大小必须是正整数")
    return chunkText(parts[1], mode, size)
}

@Composable fun UrlAnalyzerToolScreen(onBack: () -> Unit) = TransformToolScreen(
    "URL 分析器", "输入完整 URL，例如 https://example.com/path?q=1", onBack,
    listOf("分析 URL" to ::analyzeUrl)
)

@Composable
fun HmacToolScreen(onBack: () -> Unit) {
    var secret by remember { mutableStateOf("") }
    var algorithm by remember { mutableStateOf(HmacAlgorithm.SHA256) }
    TransformToolScreen(
        title = "HMAC 生成器",
        hint = "输入需要签名的文本",
        onBack = onBack,
        actions = listOf("生成 ${algorithm.displayName}" to { generateHmac(it, secret, algorithm) }),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(secret, { secret = it }, Modifier.fillMaxWidth(), label = { Text("密钥") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HmacAlgorithm.entries.forEach { item -> FilterChip(algorithm == item, { algorithm = item }, { Text(item.displayName) }) }
                }
            }
        }
    )
}

@Composable fun LineToolScreen(onBack: () -> Unit) = TransformToolScreen(
    "行处理工具", "每行输入一项内容", onBack,
    listOf(
        "升序排列" to { sortLines(it, descending = false) },
        "降序排列" to { sortLines(it, descending = true) },
        "按首次出现去重" to ::deduplicateLines,
        "移除空行" to ::removeEmptyLines
    )
)

@Composable
fun DateToolScreen(onBack: () -> Unit) {
    var secondDate by remember { mutableStateOf("") }
    var shiftDays by remember { mutableStateOf("1") }
    TransformToolScreen(
        title = "日期计算",
        hint = "输入起始日期 yyyy-MM-dd",
        onBack = onBack,
        actions = listOf(
            "计算日期间隔" to { calculateDateDifference(it, secondDate) },
            "顺延天数" to { input ->
                val days = shiftDays.toLongOrNull()
                if (days == null) ToolTransformResult.Error("天数格式无效") else shiftDate(input, days)
            }
        ),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(secondDate, { secondDate = it }, Modifier.fillMaxWidth(), label = { Text("结束日期") }, placeholder = { Text("yyyy-MM-dd") }, singleLine = true)
                OutlinedTextField(shiftDays, { shiftDays = it }, Modifier.fillMaxWidth(), label = { Text("顺延天数，可为负数") }, singleLine = true)
            }
        }
    )
}

@Composable fun CertificateToolScreen(onBack: () -> Unit) = TransformToolScreen(
    "证书查看器", "粘贴 PEM 格式的 X.509 证书", onBack,
    listOf("读取证书" to ::inspectCertificate)
)

@Composable fun HtmlEntityToolScreen(onBack: () -> Unit) = TransformToolScreen(
    "HTML 实体转换", "输入 HTML 文本或实体", onBack,
    listOf("编码实体" to ::encodeHtmlEntities, "解码实体" to ::decodeHtmlEntities)
)

@Composable
fun AesGcmToolScreen(onBack: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var nonce by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }
    TransformToolScreen(
        "AES-GCM 加解密", "输入明文或 Base64 密文", onBack,
        listOf(
            "加密" to { encryptAesGcm(it, key, nonce) },
            "解密" to { decryptAesGcm(it, key, nonce) }
        ),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SensitiveToolField("Base64 密钥（16/24/32 字节）", key, { key = it }, revealKey) { revealKey = !revealKey }
                OutlinedTextField(nonce, { nonce = it }, Modifier.fillMaxWidth(), label = { Text("Base64 nonce（加密时自动生成）") }, singleLine = true)
            }
        },
        sensitiveResult = true,
        onClear = { key = ""; nonce = ""; revealKey = false },
        prepareAction = { index ->
            val actionKey = key
            val actionNonce = if (index == 0) generateAesGcmNonce().also { nonce = it } else nonce
            if (index == 0) {
                { input -> encryptAesGcm(input, actionKey, actionNonce) }
            } else {
                { input -> decryptAesGcm(input, actionKey, actionNonce) }
            }
        },
        runInBackground = true
    )
}

@Composable
fun Pbkdf2ToolScreen(onBack: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf("") }
    var iterations by remember { mutableStateOf("100000") }
    var outputLength by remember { mutableStateOf("32") }
    var revealPassword by remember { mutableStateOf(false) }
    TransformToolScreen(
        "PBKDF2 密钥派生", "密码在本地内存中处理", onBack,
        listOf("派生密钥" to {
            val rounds = iterations.toIntOrNull() ?: return@to ToolTransformResult.Error("迭代次数格式无效")
            val length = outputLength.toIntOrNull() ?: return@to ToolTransformResult.Error("输出长度格式无效")
            derivePbkdf2(password, salt, rounds, length)
        }),
        showInput = false,
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SensitiveToolField("密码", password, { password = it }, revealPassword) { revealPassword = !revealPassword }
                OutlinedTextField(salt, { salt = it }, Modifier.fillMaxWidth(), label = { Text("Base64 盐值") }, singleLine = true)
                OutlinedTextField(iterations, { iterations = it }, Modifier.fillMaxWidth(), label = { Text("迭代次数（1..1000000）") }, singleLine = true)
                OutlinedTextField(outputLength, { outputLength = it }, Modifier.fillMaxWidth(), label = { Text("输出长度（1..64 字节）") }, singleLine = true)
            }
        },
        sensitiveResult = true,
        onClear = { password = ""; salt = ""; revealPassword = false },
        prepareAction = action@{
            val actionPassword = password
            val actionSalt = salt
            val rounds = iterations.toIntOrNull()
                ?: return@action { ToolTransformResult.Error("迭代次数格式无效") }
            val length = outputLength.toIntOrNull()
                ?: return@action { ToolTransformResult.Error("输出长度格式无效") }
            { _: String ->
                derivePbkdf2(actionPassword, actionSalt, rounds, length)
            }
        },
        runInBackground = true
    )
}

@Composable fun PemKeyToolScreen(onBack: () -> Unit) = TransformToolScreen(
    "RSA/PEM 信息", "粘贴 X.509 PUBLIC KEY 或 PKCS#8 PRIVATE KEY", onBack,
    listOf("读取元数据" to ::inspectPemKey), sensitiveInput = true, runInBackground = true
)

@Composable
fun DigestVerifyToolScreen(onBack: () -> Unit) {
    var expected by remember { mutableStateOf("") }
    var algorithm by remember { mutableStateOf(HashAlgorithm.SHA256) }
    TransformToolScreen(
        "摘要校验", "输入需要校验的文本", onBack,
        listOf("校验 ${algorithm.displayName}" to { verifyDigest(it, expected, algorithm) }),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(expected, { expected = it }, Modifier.fillMaxWidth(), label = { Text("预期十六进制摘要") }, singleLine = true)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HashAlgorithm.entries) { item -> FilterChip(algorithm == item, { algorithm = item }, { Text(item.displayName) }) }
                }
            }
        },
        prepareAction = {
            val actionExpected = expected
            val actionAlgorithm = algorithm
            { input -> verifyDigest(input, actionExpected, actionAlgorithm) }
        },
        runInBackground = true
    )
}

@Composable
private fun SensitiveToolField(label: String, value: String, onValueChange: (String) -> Unit, revealed: Boolean, onToggle: () -> Unit) {
    OutlinedTextField(
        value, onValueChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconButton(onClick = onToggle) { Icon(if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (revealed) "隐藏" else "显示") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HashToolScreen(onBack: () -> Unit) {
    var algorithm by remember { mutableStateOf(HashAlgorithm.SHA256) }
    TransformToolScreen(
        title = "哈希生成器",
        hint = "输入需要生成摘要的文本",
        onBack = onBack,
        actions = listOf("生成 ${algorithm.displayName}" to { input -> generateHash(input, algorithm) }),
        options = {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HashAlgorithm.entries) { item -> FilterChip(algorithm == item, { algorithm = item }, { Text(item.displayName) }) }
            }
        }
    )
}

@Composable
fun TimestampToolScreen(onBack: () -> Unit) {
    var unit by remember { mutableStateOf(TimestampUnit.SECONDS) }
    TransformToolScreen(
        title = "时间戳转换",
        hint = "输入时间戳或 yyyy-MM-dd HH:mm:ss",
        onBack = onBack,
        actions = listOf(
            "转为日期" to { input -> timestampToDateTime(input, unit) },
            "转为时间戳" to { input -> dateTimeToTimestamp(input, unit) }
        ),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("单位（使用系统时区）", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimestampUnit.entries.forEach { item -> FilterChip(unit == item, { unit = item }, { Text(item.displayName) }) }
                }
            }
        }
    )
}

@Composable
fun UuidToolScreen(onBack: () -> Unit) {
    var count by remember { mutableIntStateOf(5) }
    var uppercase by remember { mutableStateOf(false) }
    var includeHyphens by remember { mutableStateOf(true) }
    TransformToolScreen(
        title = "UUID 生成器",
        hint = "UUID 无需输入内容",
        onBack = onBack,
        actions = listOf("生成 $count 个 UUID" to { generateUuids(count, uppercase, includeHyphens) }),
        showInput = false,
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("生成数量", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf(1, 5, 10, 20)) { item -> FilterChip(count == item, { count = item }, { Text(item.toString()) }) } }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("大写字母", Modifier.weight(1f)); ToolboxSwitch(uppercase) { uppercase = it } }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("保留连字符", Modifier.weight(1f)); ToolboxSwitch(includeHyphens) { includeHyphens = it } }
            }
        }
    )
}

@Composable
fun JwtToolScreen(onBack: () -> Unit) = TransformToolScreen(
    title = "JWT 解析器",
    hint = "粘贴 JWT Token",
    onBack = onBack,
    actions = listOf("解析 Token" to ::decodeJwt)
)

@Composable
fun RegexToolScreen(onBack: () -> Unit) {
    var pattern by remember { mutableStateOf("") }
    var ignoreCase by remember { mutableStateOf(false) }
    TransformToolScreen(
        title = "正则测试器",
        hint = "输入需要匹配的文本",
        onBack = onBack,
        actions = listOf("执行匹配" to { input -> testRegex(pattern, input, ignoreCase) }),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pattern, { pattern = it }, Modifier.fillMaxWidth(), label = { Text("正则表达式") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Text("忽略大小写", Modifier.weight(1f)); ToolboxSwitch(ignoreCase) { ignoreCase = it } }
            }
        }
    )
}

@Composable
fun ColorToolScreen(onBack: () -> Unit) = TransformToolScreen(
    title = "颜色转换",
    hint = "输入 #336699 或 rgb(51, 102, 153)",
    onBack = onBack,
    actions = listOf("转换颜色" to ::convertColor)
)

@Composable
fun PasswordToolScreen(onBack: () -> Unit) {
    var length by remember { mutableIntStateOf(20) }
    var uppercase by remember { mutableStateOf(true) }
    var lowercase by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    TransformToolScreen(
        title = "密码生成器",
        hint = "无需输入内容",
        onBack = onBack,
        actions = listOf("生成 $length 位密码" to { generatePassword(length, uppercase, lowercase, digits, symbols) }),
        showInput = false,
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("密码长度", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf(12, 16, 20, 32, 64)) { item -> FilterChip(length == item, { length = item }, { Text(item.toString()) }) } }
                ToolSwitchRow("大写字母", uppercase) { uppercase = it }
                ToolSwitchRow("小写字母", lowercase) { lowercase = it }
                ToolSwitchRow("数字", digits) { digits = it }
                ToolSwitchRow("特殊符号", symbols) { symbols = it }
            }
        }
    )
}

@Composable
fun TextStatsToolScreen(onBack: () -> Unit) = TransformToolScreen(
    title = "文本统计",
    hint = "输入需要统计的文本",
    onBack = onBack,
    actions = listOf("开始统计" to ::textStatistics)
)

@Composable
fun UnixPermissionToolScreen(onBack: () -> Unit) {
    var owner by remember { mutableIntStateOf(7) }
    var group by remember { mutableIntStateOf(5) }
    var others by remember { mutableIntStateOf(5) }
    TransformToolScreen(
        title = "Unix 权限计算",
        hint = "无需输入内容",
        onBack = onBack,
        actions = listOf("计算 chmod $owner$group$others" to { calculateUnixPermission(owner, group, others) }),
        showInput = false,
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PermissionSelector("所有者", owner) { owner = it }
                PermissionSelector("用户组", group) { group = it }
                PermissionSelector("其他用户", others) { others = it }
            }
        }
    )
}

@Composable
fun CssGradientToolScreen(onBack: () -> Unit) {
    var startColor by remember { mutableStateOf("#336699") }
    var endColor by remember { mutableStateOf("#FF6B6B") }
    var angle by remember { mutableIntStateOf(135) }
    val previewColors = listOfNotNull(parseHexColor(startColor), parseHexColor(endColor)).takeIf { it.size == 2 }
    TransformToolScreen(
        title = "CSS 渐变生成器",
        hint = "无需输入内容",
        onBack = onBack,
        actions = listOf("生成 CSS" to { generateCssGradient(startColor, endColor, angle) }),
        showInput = false,
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (previewColors != null) {
                    Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.linearGradient(previewColors), RoundedCornerShape(18.dp)))
                }
                OutlinedTextField(startColor, { startColor = it }, Modifier.fillMaxWidth(), label = { Text("起始颜色") }, singleLine = true)
                OutlinedTextField(endColor, { endColor = it }, Modifier.fillMaxWidth(), label = { Text("结束颜色") }, singleLine = true)
                Text("渐变角度", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf(0, 45, 90, 135, 180, 225, 270, 315)) { item -> FilterChip(angle == item, { angle = item }, { Text("$item°") }) } }
            }
        }
    )
}

@Composable
fun CssUnitToolScreen(onBack: () -> Unit) {
    var from by remember { mutableStateOf(CssUnit.PX) }
    var to by remember { mutableStateOf(CssUnit.REM) }
    var baseSize by remember { mutableStateOf("16") }
    TransformToolScreen(
        title = "CSS 单位转换",
        hint = "输入需要换算的数值",
        onBack = onBack,
        actions = listOf("开始换算" to { input ->
            val base = baseSize.toDoubleOrNull() ?: return@to ToolTransformResult.Error("基准字号格式无效")
            convertCssUnit(input, from, to, base)
        }),
        options = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("原单位", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CssUnit.entries.forEach { item -> FilterChip(from == item, { from = item }, { Text(item.suffix) }) } }
                Text("目标单位", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CssUnit.entries.forEach { item -> FilterChip(to == item, { to = item }, { Text(item.suffix) }) } }
                OutlinedTextField(baseSize, { baseSize = it }, Modifier.fillMaxWidth(), label = { Text("基准字号（px）") }, singleLine = true)
            }
        }
    )
}

@Composable fun XmlToolScreen(onBack: () -> Unit) = TransformToolScreen("XML 格式化", "输入 XML 内容", onBack, listOf("格式化 XML" to ::formatXml))

@Composable
fun RadixToolScreen(onBack: () -> Unit) {
    var from by remember { mutableStateOf(NumberBase.DECIMAL) }
    var to by remember { mutableStateOf(NumberBase.HEXADECIMAL) }
    TransformToolScreen("进制转换", "输入需要转换的数值", onBack, listOf("开始转换" to { convertRadix(it, from, to) }), options = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("原进制", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(NumberBase.entries) { item -> FilterChip(from == item, { from = item }, { Text(item.label) }) } }
            Text("目标进制", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(NumberBase.entries) { item -> FilterChip(to == item, { to = item }, { Text(item.label) }) } }
        }
    })
}

@Composable fun StringEscapeToolScreen(onBack: () -> Unit) = TransformToolScreen("字符串转义", "输入原始文本或转义字符串", onBack, listOf("转义" to ::escapeString, "还原" to ::unescapeString))

@Composable
fun TextCaseToolScreen(onBack: () -> Unit) {
    var target by remember { mutableStateOf(TextCase.CAMEL) }
    TransformToolScreen("命名转换", "输入文本或代码标识符", onBack, listOf("转换为 ${target.label}" to { convertTextCase(it, target) }), options = {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(TextCase.entries) { item -> FilterChip(target == item, { target = item }, { Text(item.label) }) } }
    })
}

@Composable fun UnicodeToolScreen(onBack: () -> Unit) = TransformToolScreen("Unicode 转换", "输入文本或 U+XXXX 码点", onBack, listOf("转为码点" to ::textToUnicodeCodePoints, "还原文本" to ::unicodeCodePointsToText))

@Composable fun SemVerToolScreen(onBack: () -> Unit) = TransformToolScreen("语义版本比较", "每行输入一个语义版本", onBack, listOf("比较版本" to { input ->
    val versions = input.lines().filter(String::isNotBlank)
    if (versions.size != 2) ToolTransformResult.Error("请分两行输入两个语义版本") else compareSemanticVersions(versions[0], versions[1])
}))

@Composable fun Ipv4CidrToolScreen(onBack: () -> Unit) = TransformToolScreen("IPv4 CIDR 计算", "输入 IPv4 CIDR，例如 192.168.1.10/24", onBack, listOf("开始计算" to ::calculateIpv4Cidr))

@Composable fun TextDiffToolScreen(onBack: () -> Unit) = TransformToolScreen("文本差异比较", "使用单独一行 --- 分隔原文本和新文本", onBack, listOf("比较差异" to { input ->
    val parts = input.split(Regex("(?m)^---$"), limit = 2)
    if (parts.size != 2) ToolTransformResult.Error("请使用单独一行 --- 分隔两段文本") else compareTextLines(parts[0].trimEnd('\n', '\r'), parts[1].trimStart('\n', '\r'))
}))

private fun parseHexColor(value: String): Color? {
    val normalized = value.trim().removePrefix("#")
    return normalized.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }?.let { Color((0xFF000000 or it.toLong(16)).toInt()) }
}

@Composable
private fun ToolSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        ToolboxSwitch(checked, onCheckedChange)
    }
}

@Composable
private fun ToolboxSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
        } else null
    )
}

@Composable
private fun PermissionSelector(label: String, value: Int, onValueChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label：$value", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items((0..7).toList()) { item -> FilterChip(value == item, { onValueChange(item) }, { Text(item.toString()) }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransformToolScreen(title: String, hint: String, onBack: () -> Unit, actions: List<Pair<String, (String) -> ToolTransformResult>>, options: (@Composable () -> Unit)? = null, showInput: Boolean = true, sensitiveInput: Boolean = false, sensitiveResult: Boolean = false, onClear: (() -> Unit)? = null, prepareAction: ((Int) -> ((String) -> ToolTransformResult)?)? = null, runInBackground: Boolean = false) {
    var input by remember { mutableStateOf("") }; var output by remember { mutableStateOf("") }; var error by remember { mutableStateOf<String?>(null) }; var revealInput by remember { mutableStateOf(false) }; var running by remember { mutableStateOf(false) }; var operationGeneration by remember { mutableIntStateOf(0) }; val context = LocalContext.current; val coroutineScope = rememberCoroutineScope()
    fun run(index: Int, action: (String) -> ToolTransformResult) {
        if (running) return
        val preparedAction = prepareAction?.invoke(index) ?: action
        val requestInput = input
        val requestGeneration = ++operationGeneration
        running = true
        coroutineScope.launch {
            val result = try {
                if (runInBackground) withContext(Dispatchers.Default) { preparedAction(requestInput) } else preparedAction(requestInput)
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
                ToolTransformResult.Error("处理失败")
            }
            if (requestGeneration == operationGeneration) {
                when (result) {
                    is ToolTransformResult.Success -> { output = result.value; error = null }
                    is ToolTransformResult.Error -> { output = ""; error = result.message }
                }
            }
            running = false
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            options?.let { content -> item { ToolSection("参数设置") { content() } } }
            if (showInput) item {
                ToolSection("输入内容") { OutlinedTextField(
                    input,
                    { input = it; error = null },
                    Modifier.fillMaxWidth().heightIn(min = 180.dp),
                    label = { Text(hint) },
                    placeholder = { Text(hint) },
                    isError = error != null,
                    supportingText = { if (error != null) Text(error.orEmpty()) },
                    visualTransformation = if (sensitiveInput && !revealInput) PasswordVisualTransformation() else VisualTransformation.None,
                    trailingIcon = if (sensitiveInput) {
                        { IconButton(onClick = { revealInput = !revealInput }) { Icon(if (revealInput) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (revealInput) "隐藏" else "显示") } }
                    } else null
                ) }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions.withIndex().chunked(2).forEach { rowActions ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowActions.forEach { indexedAction ->
                                val action = indexedAction.value
                                if (indexedAction.index == 0) {
                                    Button({ run(indexedAction.index, action.second) }, Modifier.weight(1f), enabled = !running) { Text(action.first) }
                                } else {
                                    OutlinedButton({ run(indexedAction.index, action.second) }, Modifier.weight(1f), enabled = !running) { Text(action.first) }
                                }
                            }
                            if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("处理结果", fontWeight = FontWeight.Bold); if (running) Text("处理中", Modifier.padding(start = 8.dp).weight(1f), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) else Spacer(Modifier.weight(1f)); TextButton({ operationGeneration++; input = ""; output = ""; error = null; revealInput = false; onClear?.invoke() }) { Text("清空") }; TextButton({ if (output.isNotEmpty()) shareToolResult(context, title, output) }) { Text("分享") }; TextButton({ if (output.isNotEmpty()) { val clip = ClipData.newPlainText(title, output); if (sensitiveResult) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }; (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip); Toast.makeText(context, "结果已复制", Toast.LENGTH_SHORT).show() } }) { Text("复制") } } }
            item { ToolResultCard(output) }
        }
    }
}

@Composable private fun ToolSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold); content() }
}

@Composable private fun ToolResultCard(output: String) {
    Surface(Modifier.fillMaxWidth().heightIn(min = 160.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        if (output.isEmpty()) Text("处理结果将在这里显示", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val lines = output.lines(); val structured = lines.isNotEmpty() && lines.all { it.isBlank() || it.contains(':') }
            if (structured) lines.filter(String::isNotBlank).forEach { line -> val parts = line.split(':', limit = 2); KeyValueRow(parts[0], parts.getOrElse(1) { "" }.trim()) }
            else SelectionContainer { Text(output, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun ToolIntroductionCard(title: String, hint: String) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Default.OfflineBolt, null, Modifier.padding(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.38f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.62f), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun shareToolResult(context: Context, title: String, output: String) {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, title); putExtra(Intent.EXTRA_TEXT, output) }, "分享结果"))
}
