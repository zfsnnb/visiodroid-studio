@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.zfsn.visiodroidstudio
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import android.view.WindowManager
import com.rk.utils.openUrl
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zfsn.visiodroidstudio.backup.BackupManager
import com.zfsn.visiodroidstudio.manager.ProjectListItem
import com.zfsn.visiodroidstudio.manager.ProjectManager
import com.zfsn.visiodroidstudio.terminal.TerminalIntents
import com.zfsn.visiodroidstudio.ui.editor.EditorScreen
import com.zfsn.visiodroidstudio.ui.editor.RenameDialog
import com.zfsn.visiodroidstudio.ui.editor.VisualConfigScreen
import com.zfsn.visiodroidstudio.ui.editor.database.DatabaseSessionCoordinator
import com.zfsn.visiodroidstudio.ui.editor.database.ExitStopPolicy
import com.zfsn.visiodroidstudio.ui.tools.Base64ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.DeveloperToolboxScreen
import com.zfsn.visiodroidstudio.ui.tools.JsonToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HashToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UrlToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TimestampToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UuidToolScreen
import com.zfsn.visiodroidstudio.ui.tools.JwtToolScreen
import com.zfsn.visiodroidstudio.ui.tools.RegexToolScreen
import com.zfsn.visiodroidstudio.ui.tools.ColorToolScreen
import com.zfsn.visiodroidstudio.ui.tools.PasswordToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TextStatsToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UnixPermissionToolScreen
import com.zfsn.visiodroidstudio.ui.tools.CssGradientToolScreen
import com.zfsn.visiodroidstudio.ui.tools.CssUnitToolScreen
import com.zfsn.visiodroidstudio.ui.tools.XmlToolScreen
import com.zfsn.visiodroidstudio.ui.tools.RadixToolScreen
import com.zfsn.visiodroidstudio.ui.tools.StringEscapeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TextCaseToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UnicodeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.SemVerToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Ipv4CidrToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TextDiffToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UrlAnalyzerToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HmacToolScreen
import com.zfsn.visiodroidstudio.ui.tools.LineToolScreen
import com.zfsn.visiodroidstudio.ui.tools.DateToolScreen
import com.zfsn.visiodroidstudio.ui.tools.CertificateToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HtmlEntityToolScreen
import com.zfsn.visiodroidstudio.ui.tools.AesGcmToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Pbkdf2ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.PemKeyToolScreen
import com.zfsn.visiodroidstudio.ui.tools.DigestVerifyToolScreen
import com.zfsn.visiodroidstudio.ui.tools.JsonPathToolScreen
import com.zfsn.visiodroidstudio.ui.tools.QueryStringToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HttpStatusToolScreen
import com.zfsn.visiodroidstudio.ui.tools.MimeTypeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HttpHeaderToolScreen
import com.zfsn.visiodroidstudio.ui.tools.DotenvToolScreen
import com.zfsn.visiodroidstudio.ui.tools.HexUtf8ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.JsonLinesToolScreen
import com.zfsn.visiodroidstudio.ui.tools.CronNormalizeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UrlPathNormalizeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.CookieParserToolScreen
import com.zfsn.visiodroidstudio.ui.tools.JsonPointerToolScreen
import com.zfsn.visiodroidstudio.ui.tools.JsonKeySortToolScreen
import com.zfsn.visiodroidstudio.ui.tools.LineEndingToolScreen
import com.zfsn.visiodroidstudio.ui.tools.WhitespaceToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TextChunkToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Crc32ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Adler32ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Base64UrlToolScreen
import com.zfsn.visiodroidstudio.ui.tools.MarkdownEscapeToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UrlComposerToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Base32ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Base58ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UlidToolScreen
import com.zfsn.visiodroidstudio.ui.tools.NanoIdToolScreen
import com.zfsn.visiodroidstudio.ui.tools.Ipv6ToolScreen
import com.zfsn.visiodroidstudio.ui.tools.TimeZoneToolScreen
import com.zfsn.visiodroidstudio.ui.tools.SqlFormatterToolScreen
import com.zfsn.visiodroidstudio.ui.tools.ByteCapacityToolScreen
import com.zfsn.visiodroidstudio.ui.tools.UserAgentSummaryToolScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.zfsn.visiodroidstudio.ui.screens.AboutUsScreen
import com.zfsn.visiodroidstudio.ui.screens.TroubleshootScreen
import com.zfsn.visiodroidstudio.ui.screens.PrivacyPolicyScreen
import com.zfsn.visiodroidstudio.ui.screens.ConsentGateScreen
import com.zfsn.visiodroidstudio.ui.screens.ProjectListScreen
import com.zfsn.visiodroidstudio.ui.screens.HomeRefreshState
import com.zfsn.visiodroidstudio.ui.screens.RemoteAnnouncement
import com.zfsn.visiodroidstudio.ui.screens.RemoteUpdateInfo
import com.zfsn.visiodroidstudio.ui.screens.SettingsScreen
import com.zfsn.visiodroidstudio.ui.screens.BackgroundKeepAliveScreen
import com.zfsn.visiodroidstudio.ui.screens.TerminalEnvironmentScreen
import com.rk.settings.terminal.SettingsTerminalScreen
import com.zfsn.visiodroidstudio.ui.screens.UPDATE_CURRENT_VERSION_CODE
import com.zfsn.visiodroidstudio.ui.screens.StartupUpdateDecision
import com.zfsn.visiodroidstudio.ui.screens.StartupUpdateGateState
import com.zfsn.visiodroidstudio.ui.screens.beginStartupUpdateCheck
import com.zfsn.visiodroidstudio.ui.screens.completeStartupUpdateCheck
import com.zfsn.visiodroidstudio.ui.screens.decideStartupUpdate
import com.zfsn.visiodroidstudio.ui.screens.failStartupUpdateCheck
import com.zfsn.visiodroidstudio.ui.screens.UpdateDialog
import com.zfsn.visiodroidstudio.ui.screens.AnnouncementDialog
import com.zfsn.visiodroidstudio.ui.screens.UpdateRemoteClient
import com.zfsn.visiodroidstudio.ui.screens.UpdateScreen
import com.zfsn.visiodroidstudio.ui.screens.CloudBackupScreen
import com.zfsn.visiodroidstudio.ui.screens.DonateScreen
import com.zfsn.visiodroidstudio.ui.screens.OpenSourceLicensesScreen
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository
import com.zfsn.visiodroidstudio.ui.theme.ComposeEmptyActivityTheme
import com.zfsn.visiodroidstudio.ui.theme.ThemeMode
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.mcp.McpManagerActivity
import com.zfsn.visiodroidstudio.mcp.McpManagerScreen
import com.zfsn.visiodroidstudio.ads.AdsRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
private const val ACTION_OPEN_TOOLBOX = "vds.action.OPEN_TOOLBOX"
private const val ACTION_OPEN_MCP = McpManagerActivity.ACTION_OPEN_MCP
private const val ACTION_OPEN_ADS_DIAGNOSTICS = "vds.action.OPEN_ADS_DIAGNOSTICS"

private fun ComponentActivity.finishApplication() {
    lifecycleScope.launch(Dispatchers.IO) {
        val outcome = ExitStopPolicy.run(
            stop = {
                DatabaseSessionCoordinator.stopActiveSession(applicationContext).let {
                    ExitStopPolicy.StopResult(it.stopped, it.detail)
                }
            },
        )
        withContext(Dispatchers.Main) {
            if (outcome.shouldFinish) {
                finishAffinity()
            } else {
                val message = "数据库服务未能安全关闭：${outcome.detail}"
                android.util.Log.e("MainActivity", message)
                Toast.makeText(this@finishApplication, message, Toast.LENGTH_LONG).show()
            }
        }
    }
}

@dagger.hilt.android.AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var projectManager: ProjectManager
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        // ── 全局沉浸式：状态栏完全透明，内容延伸到顶部 ──
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false  // 白色图标，适配背景图场景
        }

        // ── 提前激活硬件加速渲染线程，避免首帧卡顿 ──
        window.decorView.apply {
            post { invalidate() }
        }

        super.onCreate(savedInstanceState)
        projectManager = ProjectManager(this)
        val settingsPrefs = getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
        if (KeepAliveHelper.isOverlayKeepAliveEnabled(this)) {
            KeepAliveHelper.startOverlayKeepAlive(this)
        }
        val storedThemeMode = settingsPrefs.getString("app_theme_mode", null)
        AppThemeState.themeMode = storedThemeMode?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: if (settingsPrefs.getBoolean("force_dark_mode", false)) ThemeMode.DARK else SettingsDefaults.APP_THEME_MODE
        if (storedThemeMode == null) SettingsRepository.edit(this) { putString("app_theme_mode", AppThemeState.themeMode.name) }
        AppThemeState.editorTheme = when (val storedEditorTheme = settingsPrefs.getString("pref_theme", SettingsDefaults.EDITOR_THEME)) {
            "Default" -> "FOLLOW_APP"
            "Darcula" -> "DARCULA"
            else -> storedEditorTheme ?: "FOLLOW_APP"
        }
        if (AppThemeState.editorTheme != settingsPrefs.getString("pref_theme", SettingsDefaults.EDITOR_THEME)) {
            SettingsRepository.edit(this) { putString("pref_theme", AppThemeState.editorTheme) }
        }
        AppThemeState.editorTabWidth  = settingsPrefs.getInt("pref_tab_width", SettingsDefaults.EDITOR_TAB_WIDTH)
        AppThemeState.editorFontSize = settingsPrefs
            .getFloat("pref_font_size", SettingsDefaults.EDITOR_FONT_SIZE)
            .coerceIn(SettingsDefaults.EDITOR_FONT_SIZE_MIN, SettingsDefaults.EDITOR_FONT_SIZE_MAX)
        AppThemeState.globalFontKey   = settingsPrefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY) ?: SettingsDefaults.GLOBAL_FONT_KEY
        // ── 配色方案持久化恢复：必须检查开关状态，关闭时不恢复配色
        val colorSchemeEnabled = settingsPrefs.getBoolean("color_scheme_enabled", false)
        if (colorSchemeEnabled) {
            AppThemeState.colorSchemeKey  = settingsPrefs.getString("color_scheme_key", SettingsDefaults.COLOR_SCHEME_KEY) ?: SettingsDefaults.COLOR_SCHEME_KEY
            AppThemeState.customPrimary   = settingsPrefs.getLong("custom_color_primary",   0L)
            AppThemeState.customSecondary = settingsPrefs.getLong("custom_color_secondary", 0L)
            AppThemeState.customTertiary  = settingsPrefs.getLong("custom_color_tertiary",  0L)
        } else {
            AppThemeState.colorSchemeKey  = "system_default"
            AppThemeState.customPrimary   = 0L
            AppThemeState.customSecondary = 0L
            AppThemeState.customTertiary  = 0L
        }
        setContent {
            ComposeEmptyActivityTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot(
                        projectManager = projectManager,
                        onShare = ::shareProjectsAsZip,
                        initialAction = intent?.action
                    )
                }
            }
        }
    }
    override fun onResume() {
        super.onResume()
        if (isChangingConfigurations) return
        AdsRuntime.requestSplash(this)
        AdsRuntime.tryShowPending(this)
    }

    private fun shareProjectsAsZip(paths: Set<String>) {
        if (paths.isEmpty()) return
        lifecycleScope.launch {
            try {
                val uriList = ArrayList<Uri>()
                withContext(Dispatchers.IO) {
                    cacheDir.listFiles { f -> f.name.endsWith(".zip") }?.forEach { it.delete() }
                    paths.forEach { path ->
                        val folder = File(path)
                        if (!folder.exists() || !folder.isDirectory) return@forEach
                        val zipFile = File(cacheDir, "${folder.name}.zip")
                        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                            addFolderToZip(folder, folder.name, zos)
                        }
                        uriList.add(
                            FileProvider.getUriForFile(
                                this@MainActivity,
                                "${packageName}.fileprovider",
                                zipFile
                            )
                        )
                    }
                }
                if (uriList.isEmpty()) return@launch
                val shareIntent = if (uriList.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uriList[0])
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "application/zip"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriList)
                    }
                }
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(shareIntent, "分享项目"))
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "分享失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    private fun addFolderToZip(file: File, fileName: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            val files = file.listFiles() ?: return
            if (files.isEmpty()) {
                zos.putNextEntry(ZipEntry("$fileName/"))
                zos.closeEntry()
            } else {
                for (child in files) addFolderToZip(child, "$fileName/${child.name}", zos)
            }
        } else {
            zos.putNextEntry(ZipEntry(fileName))
            file.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }
}
@Composable
fun AppRoot(
    projectManager: ProjectManager,
    onShare: (Set<String>) -> Unit,
    initialAction: String? = null
) {
    val context = LocalContext.current
    val restriction by SessionRestrictionManager.state.collectAsState()
    val prefs = remember { context.getSharedPreferences("VisioDroid_Prefs", Context.MODE_PRIVATE) }
    var onboardingDone by remember { mutableStateOf(prefs.getBoolean("onboarding_done", false)) }
    var consentGranted by remember {
        mutableStateOf(!ConsentGateState.requiresConsent(
            prefs.getInt("accepted_consent_version", 0),
            CURRENT_CONSENT_VERSION
        ))
    }
    val appLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(consentGranted, appLifecycleOwner) {
        if (!consentGranted) return@LaunchedEffect
        (context as? ComponentActivity)?.let { activity -> AdsRuntime.tryShowPending(activity) }
        SessionRestrictionManager.bootstrap(context)
        appLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            runCatchingNetwork { UserAuthManager.refreshRestrictionFromServer(context) }
            runCatchingNetwork { UserAuthManager.notifyAppForeground(context) }
            while (isActive) {
                delay(20_000L)
                runCatchingNetwork { UserAuthManager.keepAppOnline(context) }
                runCatchingNetwork { UserAuthManager.refreshRestrictionFromServer(context) }
            }
        }
    }
    LaunchedEffect(consentGranted) {
        if (consentGranted) {
            YunJuStatsManager.addStartup()
            UserAuthManager.recordTaskEvent(context, "app_launches")
        }
    }
    // ★ 应用前后台切换：前台恢复上线，退到后台立即下线，保证在线人数准确
    DisposableEffect(appLifecycleOwner, consentGranted) {
        val observer = LifecycleEventObserver { _, event ->
            if (!consentGranted) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> {
                    (context as? ComponentActivity)?.lifecycleScope?.launch {
                        UserAuthManager.notifyAppForeground(context)
                        UserAuthManager.refreshRestrictionFromServer(context)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    (context as? ComponentActivity)?.lifecycleScope?.launch {
                        UserAuthManager.flushEditorSession(context)
                        UserAuthManager.notifyAppBackground(context)
                    }
                }
                else -> Unit
            }
        }
        appLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { appLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        if (onboardingDone) key(consentGranted) {
            MainScreen(
                projectManager = projectManager,
                onShare = onShare,
                initialAction = initialAction,
                onboardingDone = onboardingDone,
                consentRequired = !consentGranted,
                onConsentAgree = {
                    prefs.edit().putInt("accepted_consent_version", CURRENT_CONSENT_VERSION).commit() &&
                        prefs.getInt("accepted_consent_version", 0) == CURRENT_CONSENT_VERSION
                },
                onConsentDecline = { (context as? ComponentActivity)?.finishApplication() },
                onConsentGranted = { consentGranted = true },
                onOnboardingFinished = {
                    onboardingDone = true
                    prefs.edit().putBoolean("onboarding_done", true).apply()
                }
            )
        } else {
            MainScreen(
                projectManager = projectManager,
                onShare = onShare,
                initialAction = initialAction,
                onboardingDone = false,
                consentRequired = !consentGranted,
                onOnboardingFinished = {
                    onboardingDone = true
                    prefs.edit().putBoolean("onboarding_done", true).apply()
                }
            )
        }
        // 全局封禁：覆盖整个屏幕（页面形式，非弹窗）
        if (consentGranted && restriction.banned) {
            GlobalBanPage(
                reason = restriction.reason,
                appealQq = restriction.appealQq,
                bannedUntil = restriction.bannedUntil
            )
        }
    }
}
private enum class AppScreen {
    FEEDBACK,
    ACCOUNT,
    PROJECT_LIST, SETTINGS, MCP, CLOUD_BACKUP, ABOUT, PRIVACY, UPDATE, UPDATE_HISTORY, LEADERBOARD, TROUBLESHOOT, DONATE, OPEN_SOURCE_LICENSES, TERMINAL_ENVIRONMENT, TERMINAL_SETTINGS, BACKGROUND_KEEPALIVE, ONBOARDING_PREVIEW, TOOLBOX, JSON_TOOL, BASE64_TOOL, URL_TOOL, HASH_TOOL, TIMESTAMP_TOOL, UUID_TOOL, JWT_TOOL, REGEX_TOOL, COLOR_TOOL, PASSWORD_TOOL, TEXT_STATS_TOOL, UNIX_PERMISSION_TOOL, CSS_GRADIENT_TOOL, CSS_UNIT_TOOL, XML_TOOL, RADIX_TOOL, STRING_ESCAPE_TOOL, TEXT_CASE_TOOL, UNICODE_TOOL, SEMVER_TOOL, IPV4_CIDR_TOOL, TEXT_DIFF_TOOL, URL_ANALYZER_TOOL, HMAC_TOOL, LINE_TOOL, DATE_TOOL, CERTIFICATE_TOOL, HTML_ENTITY_TOOL, AES_GCM_TOOL, PBKDF2_TOOL, PEM_KEY_TOOL, DIGEST_VERIFY_TOOL, JSON_PATH_TOOL, QUERY_STRING_TOOL, HTTP_STATUS_TOOL, MIME_TYPE_TOOL, HTTP_HEADER_TOOL, DOTENV_TOOL, HEX_UTF8_TOOL, JSON_LINES_TOOL, CRON_NORMALIZE_TOOL, URL_PATH_NORMALIZE_TOOL, COOKIE_PARSER_TOOL, BYTE_CAPACITY_TOOL, USER_AGENT_SUMMARY_TOOL, JSON_POINTER_TOOL, JSON_KEY_SORT_TOOL, LINE_ENDING_TOOL, WHITESPACE_TOOL, TEXT_CHUNK_TOOL, CRC32_TOOL, ADLER32_TOOL, BASE64_URL_TOOL, MARKDOWN_ESCAPE_TOOL, URL_COMPOSER_TOOL, BASE32_TOOL, BASE58_TOOL, ULID_TOOL, NANO_ID_TOOL, IPV6_TOOL, TIME_ZONE_TOOL, SQL_FORMATTER_TOOL
}

private enum class AccountReturnTarget { PROJECT_LIST, PROJECT_LIST_DRAWER_OPEN }

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MainScreen(
    projectManager: ProjectManager,
    onShare: (Set<String>) -> Unit,
    initialAction: String? = null,
    onboardingDone: Boolean = true,
    consentRequired: Boolean = false,
    onConsentAgree: () -> Boolean = { true },
    onConsentDecline: () -> Unit = {},
    onConsentGranted: () -> Unit = {},
    onOnboardingFinished: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val projects by projectManager.projectListFlow.collectAsState()
    val restriction by SessionRestrictionManager.state.collectAsState()
    val settingsScrollState = rememberLazyListState()
    val settingsBackupScrollState = rememberScrollState()
    var settingsRoute by rememberSaveable {
        mutableStateOf(if (initialAction == ACTION_OPEN_ADS_DIAGNOSTICS) "all_ads_diagnostics" else "all")
    }
    val toolboxGridState = rememberLazyGridState()
    var toolboxQuery by remember { mutableStateOf("") }
    var toolboxCategory by remember { mutableStateOf("全部") }
    var pendingAnnouncement by remember { mutableStateOf<RemoteAnnouncement?>(null) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var updateGateState by remember { mutableStateOf(StartupUpdateGateState()) }
    var startupUpdateCheckKey by remember { mutableIntStateOf(0) }
    var crashReport by remember { mutableStateOf<String?>(null) }
    fun openInBrowser(url: String) {
        context.openUrl(url)
    }
    var refreshState by remember { mutableStateOf(HomeRefreshState(initialLoading = true)) }
    LaunchedEffect(Unit) {
        try {
            projectManager.syncLocalProjects()
        } finally {
            refreshState = refreshState.completeInitialLoad()
        }
    }
    LaunchedEffect(Unit) {
        crashReport = GlobalCrashReporter.latestReport(context)?.takeIf { it.isNotBlank() }
    }
    LaunchedEffect(consentRequired, startupUpdateCheckKey) {
        if (consentRequired) return@LaunchedEffect
        val generation = updateGateState.generation + 1
        updateGateState = beginStartupUpdateCheck(updateGateState, generation)
        // ★ 启动检查支持 Beta 渠道：审批通过且加入 Beta 时用 beta 渠道拉取
        val useBeta = try {
            val betaStatus = UserAuthManager.fetchBetaStatus(context)
            betaStatus.status == "approved" && betaStatus.optIn
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) { false }
        val channel = if (useBeta) "beta" else "stable"
        val homeResult = try { UpdateRemoteClient.fetchHome(channel) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) { null to (e.message.orEmpty()) }
        val home = homeResult.first
        if (home == null) {
            updateGateState = failStartupUpdateCheck(updateGateState, generation)
            return@LaunchedEffect
        }
        pendingAnnouncement = home.announcement
        showAnnouncementDialog = false
        home.announcement?.let { ann ->
            pendingAnnouncement = ann
            showAnnouncementDialog = true
        }
        val blockingMessage = pendingAnnouncement?.let { announcement ->
            listOf(announcement.title, announcement.content).filter(String::isNotBlank).joinToString("\n\n")
        }?.takeIf(String::isNotBlank)
            ?: "当前版本已停用，下载地址暂不可用。请稍后重新检查。"
        updateGateState = completeStartupUpdateCheck(
            state = updateGateState,
            generation = generation,
            update = home.update,
            isBeta = useBeta,
            hasAnnouncement = home.announcement != null,
            blockingMessage = blockingMessage,
        )
        if (updateGateState.pendingUpdate?.isForce == true || updateGateState.blockingError != null) {
            showAnnouncementDialog = false
        }
    }
    var editingFilePath    by remember { mutableStateOf<String?>(null) }
    var currentProjectPath by remember { mutableStateOf<String?>(null) }
    var projectOpenJob by remember { mutableStateOf<Job?>(null) }
    var showRenameDialog  by remember { mutableStateOf(false) }
    var projectToRename   by remember { mutableStateOf<ProjectListItem?>(null) }
    var currentScreen by rememberSaveable {
        mutableStateOf(
            when {
                !onboardingDone -> AppScreen.ONBOARDING_PREVIEW
                initialAction == ACTION_OPEN_TOOLBOX -> AppScreen.TOOLBOX
                initialAction == ACTION_OPEN_MCP -> AppScreen.MCP
                initialAction == ACTION_OPEN_ADS_DIAGNOSTICS -> AppScreen.SETTINGS
                else -> AppScreen.PROJECT_LIST
            }
        )
    }
    var cloudBackupReturnScreen by rememberSaveable { mutableStateOf(AppScreen.PROJECT_LIST) }
    val projectDrawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var accountReturnTarget by rememberSaveable { mutableStateOf(AccountReturnTarget.PROJECT_LIST) }
    var mcpReturnScreen by remember {
        mutableStateOf(if (initialAction == ACTION_OPEN_MCP) AppScreen.PROJECT_LIST else AppScreen.SETTINGS)
    }
    val createProjectLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val createdProjectPath = result.data
            ?.getStringExtra(CreateProjectActivity.EXTRA_CREATED_PROJECT_PATH)
            ?.takeIf { it.isNotBlank() }
        if (result.resultCode == Activity.RESULT_OK && createdProjectPath != null) {
            projectManager.publishProjectInBackground(createdProjectPath)
        }
    }
    val showConsentAfterProjectHome = consentRequired && onboardingDone && currentScreen == AppScreen.PROJECT_LIST
    var previousScreen by remember { mutableStateOf(currentScreen) }
    var resetSettingsOnNextEntry by remember { mutableStateOf(false) }
    LaunchedEffect(currentScreen) {
        if (previousScreen == AppScreen.SETTINGS && !isSettingsDestination(currentScreen)) {
            resetSettingsOnNextEntry = true
        }
        if (currentScreen == AppScreen.SETTINGS && resetSettingsOnNextEntry) {
            settingsRoute = "all"
            settingsScrollState.scrollToItem(0)
            resetSettingsOnNextEntry = false
        }
        previousScreen = currentScreen
        if (currentScreen != AppScreen.PROJECT_LIST) projectOpenJob?.cancel()
    }
    var onboardingInitialPage by remember { mutableStateOf(0) }
    val environmentInstallCoordinator = TerminalEnvironmentInstallCoordinator
    val terminalInstallState = environmentInstallCoordinator.state
    val settingsPrefs = remember { context.getSharedPreferences("VisioDroid_Settings_Prefs", Context.MODE_PRIVATE) }
    val backgroundEnvironmentInstallEnabled = settingsPrefs.getBoolean("background_environment_install_enabled", true)
    fun startTerminalEnvironmentInstall() {
        if (environmentInstallCoordinator.job?.isActive == true) return
        if (!AcsEnvironmentManager.prepareInstallEnvironment()) {
            terminalInstallState.installing.value = true
            terminalInstallState.currentStep.value = "已有安装任务正在运行"
            return
        }
        val generation = environmentInstallCoordinator.beginGeneration()
        terminalInstallState.installing.value = true
        terminalInstallState.progress.value = 0
        terminalInstallState.currentStep.value = "开始安装自托管构建环境"
        terminalInstallState.noticeAllowed.value = false
        terminalInstallState.notice.value = null
        terminalInstallState.lastResult.value = null
        terminalInstallState.logs.clear()
        terminalInstallState.logs.add(formatEnvironmentInstallLog("开始安装自托管构建环境"))
        val applicationContext = context.applicationContext
        EnvironmentInstallNotifier.showProgress(applicationContext, 0, terminalInstallState.currentStep.value)
        environmentInstallCoordinator.job = environmentInstallCoordinator.scope.launch {
            val result = withContext(Dispatchers.IO) {
                AcsEnvironmentManager.installEnvironment(applicationContext) { line ->
                    environmentInstallCoordinator.scope.launch output@{
                        if (!environmentInstallCoordinator.isCurrent(generation)) return@output
                        terminalInstallState.logs.add(formatEnvironmentInstallLog(line))
                        if (environmentInstallCoordinator.wasCancelled(generation)) return@output
                        terminalInstallState.currentStep.value = line.trim().ifBlank { "正在安装" }
                        terminalInstallState.progress.value = estimateEnvironmentInstallProgress(
                            line,
                            terminalInstallState.progress.value,
                        )
                        EnvironmentInstallNotifier.showProgress(
                            applicationContext,
                            terminalInstallState.progress.value,
                            terminalInstallState.currentStep.value,
                        )
                    }
                }
            }
            if (!environmentInstallCoordinator.isCurrent(generation)) return@launch
            val interrupted = environmentInstallCoordinator.wasCancelled(generation) || result.message.contains("中断")
            val finalResult = if (interrupted) AcsEnvironmentInstallResult(false, "自托管环境安装已中断。") else result
            terminalInstallState.lastResult.value = finalResult
            terminalInstallState.progress.value = if (finalResult.success) 100 else terminalInstallState.progress.value.coerceAtLeast(1)
            terminalInstallState.currentStep.value = when {
                interrupted -> "安装已中断"
                finalResult.success -> "环境安装完成"
                else -> "环境安装失败"
            }
            terminalInstallState.logs.add(formatEnvironmentInstallLog(finalResult.message))
            terminalInstallState.installing.value = false
            terminalInstallState.noticeAllowed.value = interrupted || backgroundEnvironmentInstallEnabled
            terminalInstallState.notice.value = when {
                interrupted -> "构建环境安装已中断"
                finalResult.success -> "构建环境已安装完成"
                else -> "构建环境安装失败，请查看日志"
            }
            EnvironmentInstallNotifier.showFinished(
                applicationContext,
                finalResult.success,
                terminalInstallState.notice.value ?: finalResult.message,
            )
        }
    }
    fun cancelTerminalEnvironmentInstall() {
        if (environmentInstallCoordinator.job?.isActive != true && !AcsEnvironmentManager.isInstallEnvironmentRunning()) return
        environmentInstallCoordinator.cancelCurrentGeneration()
        AcsEnvironmentManager.cancelInstallEnvironment()
        terminalInstallState.currentStep.value = "正在停止安装"
        terminalInstallState.logs.add(formatEnvironmentInstallLog("正在停止自托管环境安装"))
    }
    LaunchedEffect(Unit) {
        if (environmentInstallCoordinator.job?.isActive != true && AcsEnvironmentManager.isInstallEnvironmentRunning()) {
            terminalInstallState.installing.value = true
            terminalInstallState.currentStep.value = "安装任务正在后台运行"
            while (AcsEnvironmentManager.isInstallEnvironmentRunning()) delay(250)
            terminalInstallState.installing.value = false
            terminalInstallState.currentStep.value = "安装任务已结束"
        }
    }
    LaunchedEffect(currentScreen, terminalInstallState.installing.value) {
        if (terminalInstallState.installing.value && currentScreen != AppScreen.TERMINAL_ENVIRONMENT) {
            if (backgroundEnvironmentInstallEnabled) terminalInstallState.noticeAllowed.value = true
            else cancelTerminalEnvironmentInstall()
        }
    }
    DisposableEffect(currentProjectPath) {
        com.rk.VdsTerminalAdapter.bind(
            currentProject = { currentProjectPath },
            openFile = { file ->
                currentProjectPath = currentProjectPath ?: file.parent
                editingFilePath = file.absolutePath
            },
            currentActivity = { context as? Activity },
        )
        onDispose { com.rk.VdsTerminalAdapter.clear() }
    }
    val showEditor = editingFilePath != null && currentProjectPath != null
    // ── 全局返回键处理（双击退出） ────────────────────────────────────────────
    var backPressedOnce by remember { mutableStateOf(false) }
    fun leaveAccount() {
        currentScreen = AppScreen.PROJECT_LIST
        if (accountReturnTarget == AccountReturnTarget.PROJECT_LIST_DRAWER_OPEN) {
            coroutineScope.launch {
                projectDrawerState.open()
                accountReturnTarget = AccountReturnTarget.PROJECT_LIST
            }
        } else {
            accountReturnTarget = AccountReturnTarget.PROJECT_LIST
        }
    }
    BackHandler {
        when {
            // 编辑器页面：不在此拦截，由 EditorScreen 内部处理返回
            showEditor -> { /* EditorScreen 自己处理返回 */ }
            // 设置的子页面：返回到设置页
            currentScreen == AppScreen.ABOUT ||
            currentScreen == AppScreen.PRIVACY ||
            currentScreen == AppScreen.UPDATE ||
            currentScreen == AppScreen.FEEDBACK ||
            currentScreen == AppScreen.TROUBLESHOOT ||
            currentScreen == AppScreen.DONATE ||
            currentScreen == AppScreen.TERMINAL_ENVIRONMENT ||
            currentScreen == AppScreen.TERMINAL_SETTINGS ||
            currentScreen == AppScreen.BACKGROUND_KEEPALIVE ||
            currentScreen == AppScreen.ONBOARDING_PREVIEW -> {
                if (!onboardingDone && currentScreen == AppScreen.TERMINAL_ENVIRONMENT) {
                    onboardingInitialPage = 2
                    currentScreen = AppScreen.ONBOARDING_PREVIEW
                } else {
                    currentScreen = AppScreen.SETTINGS
                }
            }
            currentScreen == AppScreen.OPEN_SOURCE_LICENSES -> currentScreen = AppScreen.DONATE
            currentScreen == AppScreen.UPDATE_HISTORY -> {
                currentScreen = AppScreen.PROJECT_LIST
            }
            currentScreen == AppScreen.CLOUD_BACKUP -> {
                currentScreen = cloudBackupReturnScreen
            }
            // 设置页 / 排行榜：返回到项目列表主页
            currentScreen == AppScreen.MCP -> {
                currentScreen = mcpReturnScreen
            }
            currentScreen == AppScreen.ACCOUNT -> leaveAccount()
            currentScreen == AppScreen.SETTINGS || currentScreen == AppScreen.LEADERBOARD || currentScreen == AppScreen.TOOLBOX -> {
                currentScreen = AppScreen.PROJECT_LIST
            }
            currentScreen == AppScreen.JSON_TOOL || currentScreen == AppScreen.BASE64_TOOL || currentScreen == AppScreen.URL_TOOL || currentScreen == AppScreen.HASH_TOOL || currentScreen == AppScreen.TIMESTAMP_TOOL || currentScreen == AppScreen.UUID_TOOL || currentScreen == AppScreen.JWT_TOOL || currentScreen == AppScreen.REGEX_TOOL || currentScreen == AppScreen.COLOR_TOOL || currentScreen == AppScreen.PASSWORD_TOOL || currentScreen == AppScreen.TEXT_STATS_TOOL || currentScreen == AppScreen.UNIX_PERMISSION_TOOL || currentScreen == AppScreen.CSS_GRADIENT_TOOL || currentScreen == AppScreen.CSS_UNIT_TOOL || currentScreen == AppScreen.XML_TOOL || currentScreen == AppScreen.RADIX_TOOL || currentScreen == AppScreen.STRING_ESCAPE_TOOL || currentScreen == AppScreen.TEXT_CASE_TOOL || currentScreen == AppScreen.UNICODE_TOOL || currentScreen == AppScreen.SEMVER_TOOL || currentScreen == AppScreen.IPV4_CIDR_TOOL || currentScreen == AppScreen.TEXT_DIFF_TOOL || currentScreen == AppScreen.URL_ANALYZER_TOOL || currentScreen == AppScreen.HMAC_TOOL || currentScreen == AppScreen.LINE_TOOL || currentScreen == AppScreen.DATE_TOOL || currentScreen == AppScreen.CERTIFICATE_TOOL || currentScreen == AppScreen.HTML_ENTITY_TOOL || currentScreen == AppScreen.AES_GCM_TOOL || currentScreen == AppScreen.PBKDF2_TOOL || currentScreen == AppScreen.PEM_KEY_TOOL || currentScreen == AppScreen.DIGEST_VERIFY_TOOL || currentScreen == AppScreen.JSON_PATH_TOOL || currentScreen == AppScreen.QUERY_STRING_TOOL || currentScreen == AppScreen.HTTP_STATUS_TOOL || currentScreen == AppScreen.MIME_TYPE_TOOL -> currentScreen = AppScreen.TOOLBOX
            // 主页（PROJECT_LIST）：双击退出
             currentScreen == AppScreen.HTTP_HEADER_TOOL || currentScreen == AppScreen.DOTENV_TOOL || currentScreen == AppScreen.HEX_UTF8_TOOL || currentScreen == AppScreen.JSON_LINES_TOOL || currentScreen == AppScreen.CRON_NORMALIZE_TOOL || currentScreen == AppScreen.URL_PATH_NORMALIZE_TOOL || currentScreen == AppScreen.COOKIE_PARSER_TOOL || currentScreen == AppScreen.BYTE_CAPACITY_TOOL || currentScreen == AppScreen.USER_AGENT_SUMMARY_TOOL || currentScreen == AppScreen.JSON_POINTER_TOOL || currentScreen == AppScreen.JSON_KEY_SORT_TOOL || currentScreen == AppScreen.LINE_ENDING_TOOL || currentScreen == AppScreen.WHITESPACE_TOOL || currentScreen == AppScreen.TEXT_CHUNK_TOOL || currentScreen == AppScreen.CRC32_TOOL || currentScreen == AppScreen.ADLER32_TOOL || currentScreen == AppScreen.BASE64_URL_TOOL || currentScreen == AppScreen.MARKDOWN_ESCAPE_TOOL || currentScreen == AppScreen.URL_COMPOSER_TOOL || currentScreen == AppScreen.BASE32_TOOL || currentScreen == AppScreen.BASE58_TOOL || currentScreen == AppScreen.ULID_TOOL || currentScreen == AppScreen.NANO_ID_TOOL || currentScreen == AppScreen.IPV6_TOOL || currentScreen == AppScreen.TIME_ZONE_TOOL || currentScreen == AppScreen.SQL_FORMATTER_TOOL -> currentScreen = AppScreen.TOOLBOX
            currentScreen == AppScreen.PROJECT_LIST -> {
                if (backPressedOnce) {
                    (context as? ComponentActivity)?.finishApplication()
                } else {
                    backPressedOnce = true
                    Toast.makeText(context, "再按一次退出VisioDroidStudio", Toast.LENGTH_SHORT).show()
                    coroutineScope.launch {
                        delay(2000)
                        backPressedOnce = false
                    }
                }
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(showEditor, currentProjectPath) {
        if (!showEditor || !UserAuthManager.isLoggedIn(context)) return@LaunchedEffect
        UserAuthManager.markEditorSessionStart(context)
        UserAuthManager.notifyEditorOpen(context)
        UserAuthManager.recordTaskEvent(context, "editor_opened")
        while (isActive && showEditor && UserAuthManager.isLoggedIn(context)) {
            // 服务端有效保活最小间隔为 10s，20s 周期避免大量“过于频繁”响应
            delay(20_000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                UserAuthManager.flushEditorSession(context)
                UserAuthManager.markEditorSessionStart(context)
                UserAuthManager.keepEditorOnline(context)
            }
        }
    }
    DisposableEffect(lifecycleOwner, showEditor) {
        val observer = LifecycleEventObserver { _, event ->
            if (!showEditor || !UserAuthManager.isLoggedIn(context)) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> coroutineScope.launch { UserAuthManager.notifyEditorOpen(context) }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP   -> coroutineScope.launch {
                    UserAuthManager.flushEditorSession(context)
                    UserAuthManager.notifyEditorClose(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (showEditor && editingFilePath != null && currentProjectPath != null) {
            EditorScreen(
                projectPath = currentProjectPath!!,
                initialFilePath = editingFilePath!!,
                onBack = {
                    coroutineScope.launch {
                        UserAuthManager.flushEditorSession(context)
                        UserAuthManager.notifyEditorClose(context)
                    }
                    editingFilePath = null
                    currentProjectPath = null
                    coroutineScope.launch(Dispatchers.IO) { projectManager.syncLocalProjects() }
                }
            )
    } else {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = { VdsMotion.fadeContent },
                label = "screen_transition"
            ) { screen ->
                when (screen) {
                    // 开源版：账号 / 反馈 / 排行榜入口已移除
                    AppScreen.ACCOUNT, AppScreen.FEEDBACK, AppScreen.LEADERBOARD -> Unit
                    AppScreen.PROJECT_LIST -> {
                        ProjectListScreen(
                            projects = projects,
                            isLoading = refreshState.showInitialLoading,
                            isRefreshing = refreshState.showPullToRefresh,
                            onCreateProject = {
                                try {
                                    createProjectLauncher.launch(
                                        Intent(context, CreateProjectActivity::class.java)
                                    )
                                } catch (_: Exception) {
                                    Toast.makeText(context, "无法启动创建页面", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onProjectClick = { item ->
                                projectOpenJob?.cancel()
                                projectOpenJob = coroutineScope.launch {
                                    val firstFile = projectManager.findFirstEditableFile(item.path)
                                    if (firstFile == null) {
                                        Toast.makeText(context, "项目中没有可编辑文件", Toast.LENGTH_SHORT).show()
                                        return@launch
                                    }
                                    currentProjectPath = item.path
                                    editingFilePath = firstFile
                                    // 时间戳写入不是打开项目的关键路径，避免阻塞编辑器首帧。
                                    launch(Dispatchers.IO) {
                                        projectManager.updateProjectLastOpened(item.path)
                                    }
                                }
                            },
                            onDeleteProject = { item ->
                                coroutineScope.launch {
                                    withContext(Dispatchers.IO) { File(item.path).deleteRecursively() }
                                    projectManager.syncLocalProjects()
                                    Toast.makeText(context, "项目已删除", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRenameProject = { item ->
                                projectToRename = item
                                showRenameDialog = true
                            },
                            onDeleteMultiple = { paths ->
                                if (paths.isNotEmpty()) {
                                    coroutineScope.launch {
                                        withContext(Dispatchers.IO) { paths.forEach { File(it).deleteRecursively() } }
                                        projectManager.syncLocalProjects()
                                        Toast.makeText(context, "已删除 ${paths.size} 个项目", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onShareMultiple = onShare,
                            onOpenSettings = {
                                projectOpenJob?.cancel()
                                currentScreen = AppScreen.SETTINGS
                            },
                            onOpenLeaderboard = {
                                projectOpenJob?.cancel()
                                currentScreen = AppScreen.LEADERBOARD
                            },
                            onOpenUpdateHistory = {
                                projectOpenJob?.cancel()
                                currentScreen = AppScreen.UPDATE_HISTORY
                            },
                            onOpenTerminal = {
                                try {
                                    context.startActivity(TerminalIntents.create(context))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "无法打开终端", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenToolbox = {
                                projectOpenJob?.cancel()
                                currentScreen = AppScreen.TOOLBOX
                            },
                            onOpenWorkbench = {},
                            onOpenAccount = {
                                accountReturnTarget = AccountReturnTarget.PROJECT_LIST
                                projectOpenJob?.cancel()
                                currentScreen = AppScreen.ACCOUNT
                            },
                            drawerState = projectDrawerState,
                            onOpenCloudBackup = {
                                projectOpenJob?.cancel()
                                cloudBackupReturnScreen = AppScreen.PROJECT_LIST
                                currentScreen = AppScreen.CLOUD_BACKUP
                            },
                            onSilentSyncProjects = {
                                coroutineScope.launch {
                                    projectManager.invalidateAllProjectMetadata()
                                    projectManager.syncLocalProjects()
                                }
                            },
                            onRefreshProjects = {
                                if (!refreshState.manualRefreshing) {
                                    refreshState = refreshState.beginManualRefresh()
                                    coroutineScope.launch {
                                        try {
                                            projectManager.invalidateAllProjectMetadata()
                                            projectManager.syncLocalProjects()
                                        } finally {
                                            refreshState = refreshState.completeManualRefresh()
                                        }
                                    }
                                }
                            }
                        )
                    }
                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            onBack = { currentScreen = AppScreen.PROJECT_LIST },
                            onOpenAboutUs = { currentScreen = AppScreen.ABOUT },
                            onOpenPrivacyPolicy = { currentScreen = AppScreen.PRIVACY },
                            onOpenUpdate = { currentScreen = AppScreen.UPDATE },
                            onOpenFeedback = { currentScreen = AppScreen.FEEDBACK },
                            onOpenTroubleshoot = { currentScreen = AppScreen.TROUBLESHOOT },
                            onOpenDonate = { currentScreen = AppScreen.DONATE },
                            onOpenTerminalEnvironment = { currentScreen = AppScreen.TERMINAL_ENVIRONMENT },
                            onOpenTerminalSettings = { currentScreen = AppScreen.TERMINAL_SETTINGS },
                            onOpenBackground = { currentScreen = AppScreen.BACKGROUND_KEEPALIVE },
                            onOpenOnboarding = { currentScreen = AppScreen.ONBOARDING_PREVIEW },
                            onOpenCloudBackup = {
                                settingsRoute = "all_backup"
                                cloudBackupReturnScreen = AppScreen.SETTINGS
                                currentScreen = AppScreen.CLOUD_BACKUP
                            },
                            onOpenMcp = {
                                mcpReturnScreen = AppScreen.SETTINGS
                                currentScreen = AppScreen.MCP
                            },
                            onRequestBackupNow = { selectedProjects ->
                                coroutineScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        BackupManager.performBackupNow(context, selectedProjects)
                                    }
                                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            initialRoute = settingsRoute,
                            onRouteChange = { settingsRoute = it },
                            backupScrollState = settingsBackupScrollState,
                            scrollState = settingsScrollState
                        )
                    }
                    AppScreen.CLOUD_BACKUP -> {
                        CloudBackupScreen(onBack = { currentScreen = cloudBackupReturnScreen })
                    }
                    AppScreen.MCP -> McpManagerScreen(onBack = { currentScreen = mcpReturnScreen })
                    AppScreen.ABOUT    -> AboutUsScreen(
                        onBack = { currentScreen = AppScreen.SETTINGS },
                    )
                    AppScreen.PRIVACY  -> PrivacyPolicyScreen(onBack = { currentScreen = AppScreen.SETTINGS })
                    AppScreen.UPDATE   -> UpdateScreen(onBack = { currentScreen = AppScreen.SETTINGS })
                    AppScreen.UPDATE_HISTORY -> UpdateScreen(
                        onBack = { currentScreen = AppScreen.PROJECT_LIST },
                        initialShowHistory = true
                    )
                    AppScreen.TROUBLESHOOT -> TroubleshootScreen(onBack = { currentScreen = AppScreen.SETTINGS })
                    AppScreen.DONATE   -> DonateScreen(
                        onBack = { currentScreen = AppScreen.SETTINGS },
                        onOpenSourceLicenses = { currentScreen = AppScreen.OPEN_SOURCE_LICENSES }
                    )
                    AppScreen.OPEN_SOURCE_LICENSES -> OpenSourceLicensesScreen(onBack = { currentScreen = AppScreen.DONATE })
                    AppScreen.BACKGROUND_KEEPALIVE -> BackgroundKeepAliveScreen(onBack = { currentScreen = AppScreen.SETTINGS })
                    AppScreen.TERMINAL_ENVIRONMENT -> TerminalEnvironmentScreen(
                        installState = terminalInstallState,
                        onBack = {
                            if (!onboardingDone) {
                                onboardingInitialPage = 2
                                currentScreen = AppScreen.ONBOARDING_PREVIEW
                            } else {
                                currentScreen = AppScreen.SETTINGS
                            }
                        },
                        onStartInstall = { startTerminalEnvironmentInstall() },
                        onCancelInstall = { cancelTerminalEnvironmentInstall() },
                    )
                    AppScreen.TERMINAL_SETTINGS -> SettingsTerminalScreen(onBack = { currentScreen = AppScreen.SETTINGS })
                    AppScreen.ONBOARDING_PREVIEW -> OnboardingScreen(
                        onFinish = {
                            if (onboardingDone) {
                                currentScreen = AppScreen.SETTINGS
                            } else {
                                onOnboardingFinished?.invoke()
                                currentScreen = AppScreen.PROJECT_LIST
                            }
                        },
                        onOpenTerminalEnvironment = { currentScreen = AppScreen.TERMINAL_ENVIRONMENT },
                        initialPage = onboardingInitialPage
                    )
                    AppScreen.TOOLBOX -> DeveloperToolboxScreen(
                        onBack = { currentScreen = AppScreen.PROJECT_LIST },
                        gridState = toolboxGridState,
                        query = toolboxQuery,
                        onQueryChange = { toolboxQuery = it },
                        category = toolboxCategory,
                        onCategoryChange = { toolboxCategory = it },
                        onOpenJsonTool = { currentScreen = AppScreen.JSON_TOOL },
                        onOpenBase64Tool = { currentScreen = AppScreen.BASE64_TOOL },
                        onOpenUrlTool = { currentScreen = AppScreen.URL_TOOL },
                        onOpenHashTool = { currentScreen = AppScreen.HASH_TOOL },
                        onOpenTimestampTool = { currentScreen = AppScreen.TIMESTAMP_TOOL },
                        onOpenUuidTool = { currentScreen = AppScreen.UUID_TOOL },
                        onOpenJwtTool = { currentScreen = AppScreen.JWT_TOOL },
                        onOpenRegexTool = { currentScreen = AppScreen.REGEX_TOOL },
                        onOpenColorTool = { currentScreen = AppScreen.COLOR_TOOL },
                        onOpenPasswordTool = { currentScreen = AppScreen.PASSWORD_TOOL },
                        onOpenTextStatsTool = { currentScreen = AppScreen.TEXT_STATS_TOOL },
                        onOpenUnixPermissionTool = { currentScreen = AppScreen.UNIX_PERMISSION_TOOL },
                        onOpenCssGradientTool = { currentScreen = AppScreen.CSS_GRADIENT_TOOL },
                        onOpenCssUnitTool = { currentScreen = AppScreen.CSS_UNIT_TOOL },
                        onOpenXmlTool = { currentScreen = AppScreen.XML_TOOL },
                        onOpenRadixTool = { currentScreen = AppScreen.RADIX_TOOL },
                        onOpenStringEscapeTool = { currentScreen = AppScreen.STRING_ESCAPE_TOOL },
                        onOpenTextCaseTool = { currentScreen = AppScreen.TEXT_CASE_TOOL },
                        onOpenUnicodeTool = { currentScreen = AppScreen.UNICODE_TOOL },
                        onOpenSemVerTool = { currentScreen = AppScreen.SEMVER_TOOL },
                        onOpenIpv4CidrTool = { currentScreen = AppScreen.IPV4_CIDR_TOOL },
                        onOpenTextDiffTool = { currentScreen = AppScreen.TEXT_DIFF_TOOL },
                        onOpenUrlAnalyzerTool = { currentScreen = AppScreen.URL_ANALYZER_TOOL },
                        onOpenHmacTool = { currentScreen = AppScreen.HMAC_TOOL },
                        onOpenLineTool = { currentScreen = AppScreen.LINE_TOOL },
                        onOpenDateTool = { currentScreen = AppScreen.DATE_TOOL },
                        onOpenCertificateTool = { currentScreen = AppScreen.CERTIFICATE_TOOL },
                        onOpenHtmlEntityTool = { currentScreen = AppScreen.HTML_ENTITY_TOOL },
                        onOpenAesGcmTool = { currentScreen = AppScreen.AES_GCM_TOOL },
                        onOpenPbkdf2Tool = { currentScreen = AppScreen.PBKDF2_TOOL },
                        onOpenPemKeyTool = { currentScreen = AppScreen.PEM_KEY_TOOL },
                         onOpenDigestVerifyTool = { currentScreen = AppScreen.DIGEST_VERIFY_TOOL },
                         onOpenJsonPathTool = { currentScreen = AppScreen.JSON_PATH_TOOL },
                         onOpenQueryStringTool = { currentScreen = AppScreen.QUERY_STRING_TOOL },
                         onOpenHttpStatusTool = { currentScreen = AppScreen.HTTP_STATUS_TOOL },
                         onOpenMimeTypeTool = { currentScreen = AppScreen.MIME_TYPE_TOOL },
                         onOpenHttpHeaderTool = { currentScreen = AppScreen.HTTP_HEADER_TOOL },
                          onOpenDotenvTool = { currentScreen = AppScreen.DOTENV_TOOL },
                          onOpenHexUtf8Tool = { currentScreen = AppScreen.HEX_UTF8_TOOL },
                           onOpenJsonLinesTool = { currentScreen = AppScreen.JSON_LINES_TOOL },
                           onOpenCronNormalizeTool = { currentScreen = AppScreen.CRON_NORMALIZE_TOOL },
                           onOpenUrlPathNormalizeTool = { currentScreen = AppScreen.URL_PATH_NORMALIZE_TOOL },
                           onOpenCookieParserTool = { currentScreen = AppScreen.COOKIE_PARSER_TOOL },
                           onOpenByteCapacityTool = { currentScreen = AppScreen.BYTE_CAPACITY_TOOL },
                           onOpenUserAgentSummaryTool = { currentScreen = AppScreen.USER_AGENT_SUMMARY_TOOL },
                           onOpenJsonPointerTool = { currentScreen = AppScreen.JSON_POINTER_TOOL },
                           onOpenJsonKeySortTool = { currentScreen = AppScreen.JSON_KEY_SORT_TOOL },
                           onOpenLineEndingTool = { currentScreen = AppScreen.LINE_ENDING_TOOL },
                           onOpenWhitespaceTool = { currentScreen = AppScreen.WHITESPACE_TOOL },
                           onOpenTextChunkTool = { currentScreen = AppScreen.TEXT_CHUNK_TOOL },
                           onOpenCrc32Tool = { currentScreen = AppScreen.CRC32_TOOL },
                           onOpenAdler32Tool = { currentScreen = AppScreen.ADLER32_TOOL },
                           onOpenBase64UrlTool = { currentScreen = AppScreen.BASE64_URL_TOOL },
                           onOpenMarkdownEscapeTool = { currentScreen = AppScreen.MARKDOWN_ESCAPE_TOOL },
                           onOpenUrlComposerTool = { currentScreen = AppScreen.URL_COMPOSER_TOOL },
                           onOpenBase32Tool = { currentScreen = AppScreen.BASE32_TOOL }, onOpenBase58Tool = { currentScreen = AppScreen.BASE58_TOOL },
                           onOpenUlidTool = { currentScreen = AppScreen.ULID_TOOL }, onOpenNanoIdTool = { currentScreen = AppScreen.NANO_ID_TOOL },
                           onOpenIpv6Tool = { currentScreen = AppScreen.IPV6_TOOL }, onOpenTimeZoneTool = { currentScreen = AppScreen.TIME_ZONE_TOOL },
                           onOpenSqlFormatterTool = { currentScreen = AppScreen.SQL_FORMATTER_TOOL }
                    )
                    AppScreen.JSON_TOOL -> JsonToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.BASE64_TOOL -> Base64ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.URL_TOOL -> UrlToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.HASH_TOOL -> HashToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.TIMESTAMP_TOOL -> TimestampToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.UUID_TOOL -> UuidToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.JWT_TOOL -> JwtToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.REGEX_TOOL -> RegexToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.COLOR_TOOL -> ColorToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.PASSWORD_TOOL -> PasswordToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.TEXT_STATS_TOOL -> TextStatsToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.UNIX_PERMISSION_TOOL -> UnixPermissionToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.CSS_GRADIENT_TOOL -> CssGradientToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.CSS_UNIT_TOOL -> CssUnitToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.XML_TOOL -> XmlToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.RADIX_TOOL -> RadixToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.STRING_ESCAPE_TOOL -> StringEscapeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.TEXT_CASE_TOOL -> TextCaseToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.UNICODE_TOOL -> UnicodeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.SEMVER_TOOL -> SemVerToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.IPV4_CIDR_TOOL -> Ipv4CidrToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.TEXT_DIFF_TOOL -> TextDiffToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.URL_ANALYZER_TOOL -> UrlAnalyzerToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.HMAC_TOOL -> HmacToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.LINE_TOOL -> LineToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.DATE_TOOL -> DateToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.CERTIFICATE_TOOL -> CertificateToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.HTML_ENTITY_TOOL -> HtmlEntityToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.AES_GCM_TOOL -> AesGcmToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.PBKDF2_TOOL -> Pbkdf2ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                    AppScreen.PEM_KEY_TOOL -> PemKeyToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                     AppScreen.DIGEST_VERIFY_TOOL -> DigestVerifyToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                     AppScreen.JSON_PATH_TOOL -> JsonPathToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                     AppScreen.QUERY_STRING_TOOL -> QueryStringToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                     AppScreen.HTTP_STATUS_TOOL -> HttpStatusToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                      AppScreen.MIME_TYPE_TOOL -> MimeTypeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                      AppScreen.HTTP_HEADER_TOOL -> HttpHeaderToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                       AppScreen.DOTENV_TOOL -> DotenvToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                       AppScreen.HEX_UTF8_TOOL -> HexUtf8ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.JSON_LINES_TOOL -> JsonLinesToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.CRON_NORMALIZE_TOOL -> CronNormalizeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.URL_PATH_NORMALIZE_TOOL -> UrlPathNormalizeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.COOKIE_PARSER_TOOL -> CookieParserToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.BYTE_CAPACITY_TOOL -> ByteCapacityToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.USER_AGENT_SUMMARY_TOOL -> UserAgentSummaryToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.JSON_POINTER_TOOL -> JsonPointerToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.JSON_KEY_SORT_TOOL -> JsonKeySortToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.LINE_ENDING_TOOL -> LineEndingToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.WHITESPACE_TOOL -> WhitespaceToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.TEXT_CHUNK_TOOL -> TextChunkToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.CRC32_TOOL -> Crc32ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.ADLER32_TOOL -> Adler32ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.BASE64_URL_TOOL -> Base64UrlToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.MARKDOWN_ESCAPE_TOOL -> MarkdownEscapeToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.URL_COMPOSER_TOOL -> UrlComposerToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.BASE32_TOOL -> Base32ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.BASE58_TOOL -> Base58ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.ULID_TOOL -> UlidToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.NANO_ID_TOOL -> NanoIdToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.IPV6_TOOL -> Ipv6ToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.TIME_ZONE_TOOL -> TimeZoneToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                        AppScreen.SQL_FORMATTER_TOOL -> SqlFormatterToolScreen(onBack = { currentScreen = AppScreen.TOOLBOX })
                }
            }
    }
    // ── 重命名弹窗 ────────────────────────────────────────────────────────────
    if (showRenameDialog) {
        projectToRename?.let { target ->
            RenameDialog(
                initialName = target.name,
                title = "重命名项目",
                onConfirm = rename@{ trimmedName ->
                    val oldDir = File(target.path)
                    val parentDir = oldDir.parent ?: return@rename "项目目录无效"
                    val newDir = File(parentDir, trimmedName)
                    if (newDir.exists()) {
                        return@rename "同名项已存在"
                    }
                    val success = withContext(Dispatchers.IO) {
                        if (!oldDir.renameTo(newDir)) return@withContext false
                        listOf(
                            File(newDir, "project.json"),
                            File(newDir, "project_config.json")
                        ).forEach { configFile ->
                            if (!configFile.exists()) return@forEach
                            try {
                                var content = configFile.readText()
                                content = content.replace(
                                    Regex("(\"appName\"\\s*:\\s*\")([^\"]*)(\")")
                                ) { m -> "${m.groupValues[1]}$trimmedName${m.groupValues[3]}" }
                                content = content.replace(
                                    Regex("(\"name\"\\s*:\\s*\")${Regex.escape(target.name)}(\")")
                                ) { m -> "${m.groupValues[1]}$trimmedName\"" }
                                configFile.writeText(content)
                            } catch (_: Exception) {}
                        }
                        val projectPrefs = context.getSharedPreferences(
                            "VisioDroid_Project_Prefs", Context.MODE_PRIVATE
                        )
                        val pinnedSet = projectPrefs.getStringSet(
                            "pinned_projects", emptySet()
                        )?.toMutableSet() ?: mutableSetOf()
                        if (pinnedSet.contains(target.path)) {
                            pinnedSet.remove(target.path)
                            pinnedSet.add(newDir.absolutePath)
                            projectPrefs.edit()
                                .putStringSet("pinned_projects", pinnedSet)
                                .apply()
                        }
                        val settingsPrefs = context.getSharedPreferences(
                            "VisioDroid_Settings_Prefs", Context.MODE_PRIVATE
                        )
                        val selectedBackups = settingsPrefs.getStringSet(
                            "backup_selected_projects", emptySet()
                        )?.toMutableSet() ?: mutableSetOf()
                        if (selectedBackups.contains(target.name)) {
                            selectedBackups.remove(target.name)
                            selectedBackups.add(trimmedName)
                            SettingsRepository.edit(context) { putStringSet("backup_selected_projects", selectedBackups) }
                        }
                        true
                    }
                    if (success) {
                        projectManager.syncLocalProjects()
                        Toast.makeText(context, "重命名成功", Toast.LENGTH_SHORT).show()
                        null
                    } else {
                        "重命名失败"
                    }
                },
                onDismiss = {
                    showRenameDialog = false
                    projectToRename = null
                }
            )
        }
    }
    // ── 系统公告弹窗 ── 全局封禁时不显示 ──────────────────
    if (currentScreen == AppScreen.PROJECT_LIST && showAnnouncementDialog && pendingAnnouncement != null
        && !restriction.banned) {
        AnnouncementDialog(
            item      = pendingAnnouncement!!,
            onDismiss = {
                showAnnouncementDialog = false
                pendingAnnouncement    = null
                // 公告关闭后，若有待显示的更新则弹出
                if (updateGateState.pendingUpdate != null) {
                    updateGateState = updateGateState.copy(showDialog = true)
                }
            }
        )
    }
    // ── 版本更新弹窗 ── 全局封禁时不显示 ──────────────────
    if (updateGateState.showDialog && updateGateState.pendingUpdate != null
        && (updateGateState.pendingUpdate?.isForce == true || currentScreen == AppScreen.PROJECT_LIST)
        && !consentRequired && !restriction.banned) {
        UpdateDialog(
            info       = updateGateState.pendingUpdate!!,
            isBeta     = updateGateState.isBeta,
            onDismiss  = {
                updateGateState = updateGateState.copy(pendingUpdate = null, showDialog = false, isBeta = false)
            },
            onDownload = {
                openInBrowser(updateGateState.pendingUpdate!!.downloadUrl)
            }
        )
    }
    if (updateGateState.blockingError != null && !consentRequired && !showAnnouncementDialog && !restriction.banned) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("版本更新暂不可用") },
            text = { Text(requireNotNull(updateGateState.blockingError)) },
            confirmButton = {
                TextButton(onClick = {
                    startupUpdateCheckKey++
                }) { Text("重新检查") }
            },
        )
    }
    crashReport?.let { report ->
        CrashReportDialog(
            report = report,
            onCopy = {
                if (GlobalCrashReporter.copyLatestReport(context)) {
                    Toast.makeText(context, "闪退日志已复制", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "复制失败", Toast.LENGTH_SHORT).show()
                }
            },
            onShare = {
                val file = GlobalCrashReporter.createShareFile(context)
                if (file == null) {
                    Toast.makeText(context, "生成日志文件失败", Toast.LENGTH_SHORT).show()
                } else {
                    runCatching {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, "VisioDroidStudio 崩溃日志")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "发送崩溃日志"))
                    }.onFailure {
                        Toast.makeText(context, "打开分享面板失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = {
                GlobalCrashReporter.clearLatestReport(context)
                crashReport = null
            }
        )
    }
    if (showConsentAfterProjectHome) {
        ConsentGateScreen(
            onAgree = onConsentAgree,
            onDecline = onConsentDecline,
            onGranted = onConsentGranted
        )
    }
    GlobalInstallNotice(
        message = terminalInstallState.notice.value,
        installing = terminalInstallState.installing.value && terminalInstallState.noticeAllowed.value,
        progress = terminalInstallState.progress.value,
        onDismiss = { terminalInstallState.notice.value = null },
    )
}

private fun isSettingsDestination(screen: AppScreen): Boolean = screen in setOf(
    AppScreen.SETTINGS,
    AppScreen.MCP,
    AppScreen.CLOUD_BACKUP,
    AppScreen.ABOUT,
    AppScreen.PRIVACY,
    AppScreen.UPDATE,
    AppScreen.FEEDBACK,
    AppScreen.TROUBLESHOOT,
    AppScreen.DONATE,
    AppScreen.TERMINAL_ENVIRONMENT,
    AppScreen.TERMINAL_SETTINGS,
    AppScreen.BACKGROUND_KEEPALIVE,
)

private fun settingsNavigationForward(from: AppScreen, to: AppScreen): Boolean =
    from == AppScreen.SETTINGS && to != AppScreen.SETTINGS

@Composable
private fun CrashReportDialog(
    report: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检测到上次闪退") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "下面是全局错误日志，请复制后发给开发者定位。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = report,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        // Keep all actions on one line so the crash dialog remains compact on
        // narrow screens. Short labels also avoid Material AlertDialog wrapping
        // the actions into two rows.
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCopy) { Text("复制") }
                TextButton(onClick = onShare) { Text("发送文件") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
        dismissButton = {}
    )
}

private data class NoticePayload(val state: InstallNoticeState, val message: String, val progress: Int)

@Composable
private fun GlobalInstallNotice(
    message: String?,
    installing: Boolean,
    progress: Int,
    onDismiss: () -> Unit
) {
    var userHiddenRunningNotice by remember { mutableStateOf(false) }
    var frozenPayload by remember { mutableStateOf<NoticePayload?>(null) }
    val visibilityState = remember { MutableTransitionState<Boolean>(false) }

    val livePayload: NoticePayload? = when {
        installing && !userHiddenRunningNotice -> NoticePayload(
            InstallNoticeState.RUNNING,
            "构建环境正在后台安装",
            progress
        )
        message?.contains("失败") == true || message?.contains("错误") == true || message?.contains("中断") == true -> {
            NoticePayload(InstallNoticeState.FAILURE, message, progress)
        }
        message?.contains("完成") == true || message?.contains("成功") == true -> {
            NoticePayload(InstallNoticeState.SUCCESS, message, progress)
        }
        message != null -> NoticePayload(InstallNoticeState.INFO, message, progress)
        else -> null
    }

    LaunchedEffect(livePayload, installing) {
        if (!installing) userHiddenRunningNotice = false

        if (livePayload != null) {
            frozenPayload = livePayload
            visibilityState.targetState = true
            if (livePayload.state != InstallNoticeState.RUNNING) {
                delay(4500)
                onDismiss()
            }
        } else {
            visibilityState.targetState = false
        }
    }

    LaunchedEffect(visibilityState) {
        snapshotFlow { visibilityState.isIdle && !visibilityState.currentState && !visibilityState.targetState }
            .collectLatest { fullyHidden ->
                if (fullyHidden) {
                    frozenPayload = null
                }
            }
    }

    val payload = frozenPayload ?: return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visibleState = visibilityState,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            val state = payload.state
            val msgText = payload.message

            if (state == InstallNoticeState.RUNNING) {
                InstallRunningNotice(
                    payload = payload,
                    onHide = {
                        userHiddenRunningNotice = true
                        visibilityState.targetState = false
                    },
                )
            } else {
                InstallResultNotice(payload = payload, onDismiss = onDismiss)
            }
        }
    }
}



private enum class InstallNoticeState { RUNNING, SUCCESS, FAILURE, INFO }

@Composable
private fun InstallRunningNotice(payload: NoticePayload, onHide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainer,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp), color = colors.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("编译环境安装中", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(payload.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = onHide, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, "收起安装进度", tint = colors.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveWavyProgressIndicator(
                    progress = { (payload.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f).height(4.dp),
                    color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.16f),
                )
                Text("${payload.progress}%", style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun InstallResultNotice(payload: NoticePayload, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val success = payload.state == InstallNoticeState.SUCCESS
    val accent = if (success) colors.tertiary else if (payload.state == InstallNoticeState.FAILURE) colors.error else colors.secondary
    val container = if (success) colors.tertiaryContainer else if (payload.state == InstallNoticeState.FAILURE) colors.errorContainer else colors.secondaryContainer
    val content = if (success) colors.onTertiaryContainer else if (payload.state == InstallNoticeState.FAILURE) colors.onErrorContainer else colors.onSecondaryContainer
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = container, tonalElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (success) Icons.Default.Done else Icons.Default.ErrorOutline, null, tint = accent, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(if (success) "编译环境已就绪" else "编译环境安装失败", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = content)
                Text(payload.message, style = MaterialTheme.typography.bodySmall, color = content, maxLines = 3)
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "关闭", tint = content) }
        }
    }
}

@Composable
private fun GlobalBanPage(
    reason: String,
    appealQq: String,
    bannedUntil: Long = 0L   // 0 = 永久, >0 = 秒级时间戳
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val displayReason = remember(reason) {
        reason.ifBlank { "您的账号因违反用户协议已被封禁，该账号或设备无法进入本软件。" }
    }
    val appealText = remember(appealQq) { appealQq.ifBlank { "" } }
    val isPermanent = bannedUntil <= 0L

    // 倒计时状态：剩余秒数
    var remainingSeconds by remember(bannedUntil) {
        mutableStateOf(if (isPermanent) 0L else (bannedUntil - System.currentTimeMillis() / 1000L).coerceAtLeast(0L))
    }
    var isRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(bannedUntil) {
        if (!isPermanent) {
            while (remainingSeconds > 0L) {
                delay(1000L)
                remainingSeconds = (bannedUntil - System.currentTimeMillis() / 1000L).coerceAtLeast(0L)
            }
            isRefreshing = true
            runCatchingNetwork { UserAuthManager.refreshRestrictionFromServer(context) }
            isRefreshing = false
        }
    }

    // ── 刷新状态 ──────────────────────────────────────────

    fun formatRemaining(secs: Long): String {
        val d = secs / 86400
        val h = (secs % 86400) / 3600
        val m = (secs % 3600) / 60
        val s = secs % 60
        return buildString {
            if (d > 0) append("${d}天 ")
            if (h > 0 || d > 0) append("${h}小时 ")
            if (m > 0 || h > 0 || d > 0) append("${m}分钟 ")
            append("${s}秒")
        }.trim()
    }

    // ── 跳转 QQ 联系人（使用 internal src_type，优先打开个人名片，附带群跳转保底）
    fun jumpToQQ() {
        val qqNumber = appealText
        // 优先使用 internal src_type（更稳定，不依赖网页授权），与 launchQQ 逻辑保持一致
        val uris = listOf(
            "mqqapi://card/show_pslcard?src_type=internal&source=sharecard&version=1&uin=$qqNumber",
            "mqqwpa://im/chat?chat_type=wpa&uin=$qqNumber&version=1&src_type=web",
            "mqq://card/show_pslcard?src_type=web&uin=$qqNumber"
        )
        var jumped = false
        for (uri in uris) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)))
                jumped = true
            }
            if (jumped) break
        }
        if (!jumped) {
            // 兜底：复制到剪贴板并提示
            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clip?.setPrimaryClip(android.content.ClipData.newPlainText("QQ号", qqNumber))
            Toast.makeText(context, "QQ号 $qqNumber 已复制，请手动打开QQ添加", Toast.LENGTH_LONG).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // ── 顶部图标 ──────────────────────────────────────────
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(52.dp)
                )
            }

            Spacer(Modifier.height(24.dp))

            // ── 主标题 ────────────────────────────────────────────
            Text(
                text = if (isPermanent) "账号已被永久封禁" else "账号已被封禁",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.error
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "该账号或设备已被管理员限制，无法进入本软件",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            // ── 封禁原因卡片 ──────────────────────────────────────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp, 18.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.error)
                        )
                        Text(
                            text = "封禁原因",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = displayReason,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // ── 倒计时卡片（仅限时封禁时显示） ──────────────────
            if (!isPermanent) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (remainingSeconds > 0L) "封禁将在以下时间后自动解除" else "封禁已到期，正在恢复访问",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            if (remainingSeconds > 0L) {
                                Text(
                                    text = formatRemaining(remainingSeconds),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── 申诉说明 ──────────────────────────────────────────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "如有疑问，请联系管理员 QQ：$appealText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            // ── 操作按钮（2×2 网格，对齐整齐） ─────────────────────
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 第一行：申诉解封 | 刷新状态
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { jumpToQQ() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("申诉解封")
                    }
                    // ★ 刷新按钮：用 Toast 提示，不显示文字提示
                    Button(
                        onClick = {
                            if (!isRefreshing) {
                                isRefreshing = true
                                coroutineScope.launch {
                                    val result = runCatching {
                                        UserAuthManager.refreshRestrictionFromServer(context)
                                    }.getOrNull()
                                    isRefreshing = false
                                    val msg = when {
                                        result == null -> "网络不可用，请检查连接后重试"
                                        !result.banned -> "封禁已解除，正在恢复…"
                                        else -> "仍处于封禁状态，如有疑问请联系管理员"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isRefreshing,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text(if (isRefreshing) "检查中…" else "刷新状态")
                    }
                }
                // 第二行：复制 QQ 号 | 退出软件
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            clip?.setPrimaryClip(android.content.ClipData.newPlainText("申诉QQ", appealText))
                            Toast.makeText(context, "QQ号 $appealText 已复制", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("复制 QQ 号")
                    }
                    Button(
                        onClick = { (context as? ComponentActivity)?.finishApplication() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("退出软件")
                    }
                }
            }
        }
    }
}
