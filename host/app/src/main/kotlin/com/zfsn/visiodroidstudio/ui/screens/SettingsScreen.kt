package com.zfsn.visiodroidstudio.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.BackupTable
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk.settings.Settings
import com.zfsn.visiodroidstudio.backup.BackupFormat
import com.zfsn.visiodroidstudio.backup.BackupIntervalPreset
import com.zfsn.visiodroidstudio.backup.BackupManager
import com.zfsn.visiodroidstudio.KeepAliveHelper
import com.zfsn.visiodroidstudio.backup.BackupScope
import com.zfsn.visiodroidstudio.ads.AdsRuntime
import com.zfsn.visiodroidstudio.ads.RewardedAdResult
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.theme.ThemeMode
import com.zfsn.visiodroidstudio.ui.settings.PreferenceSlider
import com.zfsn.visiodroidstudio.ui.theme.effectiveAppDark
import com.zfsn.visiodroidstudio.ui.theme.AppColorScheme
import com.zfsn.visiodroidstudio.ui.theme.PresetColorSchemes
import com.zfsn.visiodroidstudio.ui.theme.findColorScheme
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.settings.PreferenceCategory
import com.zfsn.visiodroidstudio.ui.settings.PreferenceDivider
import com.zfsn.visiodroidstudio.ui.settings.PreferenceGroup
import com.zfsn.visiodroidstudio.ui.settings.PreferenceGroupHeading
import com.zfsn.visiodroidstudio.ui.settings.PreferenceTemplate
import com.zfsn.visiodroidstudio.ui.settings.VdsFontRow
import com.zfsn.visiodroidstudio.ui.settings.SettingDestination
import com.zfsn.visiodroidstudio.ui.settings.SettingEntry
import com.zfsn.visiodroidstudio.ui.settings.SettingSearchIndex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.BackupTable
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.text.style.TextAlign
import java.io.File
import java.io.FileOutputStream
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.roundToInt

private val EDITOR_FONT_EXTENSIONS = setOf("ttf", "otf")

private val BackupExpandEnter = VdsMotion.fadeEnter + expandVertically(tween(durationMillis = 220))
private val BackupExpandExit = VdsMotion.fadeExit + shrinkVertically(tween(durationMillis = 180))

private fun inferFontExtensionFromMimeType(mimeType: String?): String = when (mimeType?.lowercase(Locale.getDefault())) {
    "font/otf", "application/x-font-otf" -> "otf"
    else -> "ttf"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAboutUs: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenTroubleshoot: () -> Unit,
    onOpenDonate: () -> Unit,
    onOpenTerminalEnvironment: () -> Unit,
    onOpenTerminalSettings: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onOpenMcp: () -> Unit,
    onRequestBackupNow: (Set<String>?) -> Unit,
    initialRoute: String = "all",
    onRouteChange: (String) -> Unit = {},
    backupScrollState: ScrollState = rememberScrollState(),
    scrollState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    var resetGeneration by remember { mutableIntStateOf(0) }
    var showResetConfirmation by remember { mutableStateOf(false) }
    var resetInProgress by remember { mutableStateOf(false) }

    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false },
            title = { Text("恢复默认设置？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("当前设置将恢复为初始值。")
                    Text(
                        "项目、备份、字体和配色会保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !resetInProgress,
                    onClick = {
                    if (resetInProgress) return@Button
                    resetInProgress = true
                    showResetConfirmation = false
                    when (val result = SettingsRepository.resetToDefaults(context)) {
                        SettingsResetResult.Success -> {
                            resetGeneration++
                            Toast.makeText(context, "设置已恢复默认值", Toast.LENGTH_SHORT).show()
                        }
                        is SettingsResetResult.PartialFailure -> {
                            resetGeneration++
                            val failedDomains = result.domains.joinToString { it.name }
                            Toast.makeText(context, "设置已恢复，运行时同步部分失败：$failedDomains", Toast.LENGTH_LONG).show()
                        }
                        SettingsResetResult.PersistenceFailure -> {
                            Toast.makeText(context, "恢复失败：设置无法写入", Toast.LENGTH_LONG).show()
                        }
                    }
                    resetInProgress = false
                }) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmation = false }) { Text("取消") }
            }
        )
    }

    key(resetGeneration) {
        SettingsScreenContent(
            onBack = onBack,
            onOpenAboutUs = onOpenAboutUs,
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
            onOpenUpdate = onOpenUpdate,
            onOpenFeedback = onOpenFeedback,
            onOpenTroubleshoot = onOpenTroubleshoot,
            onOpenDonate = onOpenDonate,
            onOpenTerminalEnvironment = onOpenTerminalEnvironment,
            onOpenTerminalSettings = onOpenTerminalSettings,
            onOpenBackground = onOpenBackground,
            onOpenOnboarding = onOpenOnboarding,
            onOpenCloudBackup = onOpenCloudBackup,
            onOpenMcp = onOpenMcp,
            onRequestBackupNow = onRequestBackupNow,
            initialRoute = initialRoute,
            onRouteChange = onRouteChange,
            backupScrollState = backupScrollState,
            onResetRequest = { showResetConfirmation = true },
            scrollState = scrollState,
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreenContent(
    onBack: () -> Unit,
    onOpenAboutUs: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenTroubleshoot: () -> Unit,
    onOpenDonate: () -> Unit,
    onOpenTerminalEnvironment: () -> Unit,
    onOpenTerminalSettings: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onOpenMcp: () -> Unit,
    onRequestBackupNow: (Set<String>?) -> Unit,
    initialRoute: String,
    onRouteChange: (String) -> Unit,
    backupScrollState: ScrollState,
    onResetRequest: () -> Unit,
    scrollState: LazyListState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE) }
    var settingsRoute by rememberSaveable { mutableStateOf(initialRoute) }
    LaunchedEffect(settingsRoute) { onRouteChange(settingsRoute) }
    BackHandler {
        if (settingsRoute == "all") onBack() else settingsRoute = "all"
    }
    var backgroundBuildEnabled by remember { mutableStateOf(prefs.getBoolean("background_build_enabled", true)) }
    var backgroundInstallEnabled by remember { mutableStateOf(prefs.getBoolean("background_environment_install_enabled", true)) }
    var overlayKeepAliveEnabled by remember { mutableStateOf(KeepAliveHelper.isOverlayKeepAliveEnabled(context)) }
    var batteryAllowed by remember { mutableStateOf(KeepAliveHelper.isIgnoringBatteryOptimizations(context)) }
    var overlayAllowed by remember { mutableStateOf(KeepAliveHelper.canDrawOverlays(context)) }
    // ── 项目列表显示 ──────────────────────────────────────────────────────────
    var showLastModifiedDate by remember { mutableStateOf(prefs.getBoolean("show_last_modified", true)) }
    var showTypeTag          by remember { mutableStateOf(prefs.getBoolean("show_type_tag", true)) }
    var showProjectColorBar  by remember { mutableStateOf(prefs.getBoolean("show_project_color_bar", true)) }
    var appThemeMode by remember {
        mutableStateOf(
            prefs.getString("app_theme_mode", null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: if (prefs.getBoolean("force_dark_mode", false)) ThemeMode.DARK else SettingsDefaults.APP_THEME_MODE
        )
    }
    var exitUnsavedConfirmEnabled by remember { mutableStateOf(prefs.getBoolean("exit_unsaved_confirm_enabled", true)) }
    var discardGuardEnabled by remember { mutableStateOf(prefs.getBoolean("discard_guard_enabled", false)) }
    // ── 配色方案 ──────────────────────────────────────────────────────────────
    var colorSchemeKey       by remember { mutableStateOf(prefs.getString("color_scheme_key", SettingsDefaults.COLOR_SCHEME_KEY) ?: SettingsDefaults.COLOR_SCHEME_KEY) }
    // 自定义颜色（0L = 跟随预设）
    var customPrimaryLong    by remember { mutableLongStateOf(prefs.getLong("custom_color_primary", SettingsDefaults.CUSTOM_COLOR)) }
    var customSecondaryLong  by remember { mutableLongStateOf(prefs.getLong("custom_color_secondary", SettingsDefaults.CUSTOM_COLOR)) }
    var customTertiaryLong   by remember { mutableLongStateOf(prefs.getLong("custom_color_tertiary", SettingsDefaults.CUSTOM_COLOR)) }
    // 配色方案开关（持久化）
    var colorSchemeEnabled   by remember { mutableStateOf(prefs.getBoolean("color_scheme_enabled", false)) }
    // 用户保存的自定义配色列表
    var savedCustomSchemes   by remember { mutableStateOf(loadSavedCustomSchemes(prefs)) }
    // ── 注意：不在此处同步 AppThemeState。
    // AppThemeState 已由 MainActivity.onCreate 根据 color_scheme_enabled 开关正确恢复。
    // 在此重复同步会在打开设置页时引发不必要的全局重组和卡顿。
    // 调色盘弹窗
    var showColorPickerDialog by remember { mutableStateOf(false) }
    var editingColorChannel   by remember { mutableIntStateOf(0) }   // 0=主色 1=次色 2=第三色
    var hexInput              by remember { mutableStateOf("") }
    var hexInputError         by remember { mutableStateOf(false) }
    // ── 操作与交互 ────────────────────────────────────────────────────────────
    var enableDeleteConfirm  by remember { mutableStateOf(prefs.getBoolean("delete_confirm", true)) }
    var enableHapticFeedback by remember { mutableStateOf(prefs.getBoolean("haptic_feedback", true)) }
    var hapticStrength       by remember { mutableFloatStateOf(prefs.getFloat("haptic_strength", 0.75f)) }
    // ── 编辑器 ────────────────────────────────────────────────────────────────
    var editorEnabled            by remember { mutableStateOf(prefs.getBoolean("editor_enabled", true)) }
    var editorFontSize by remember {
        mutableFloatStateOf(
            prefs.getFloat("pref_font_size", SettingsDefaults.EDITOR_FONT_SIZE)
                .coerceIn(SettingsDefaults.EDITOR_FONT_SIZE_MIN, SettingsDefaults.EDITOR_FONT_SIZE_MAX)
        )
    }
    var editorWordWrap           by remember { mutableStateOf(prefs.getBoolean("pref_word_wrap", false)) }
    var editorLineNumbers        by remember { mutableStateOf(prefs.getBoolean("pref_line_numbers", true)) }
    var editorTabWidth           by remember { mutableIntStateOf(prefs.getInt("pref_tab_width", SettingsDefaults.EDITOR_TAB_WIDTH)) }
    var editorTheme by remember {
        mutableStateOf((prefs.getString("pref_theme", SettingsDefaults.EDITOR_THEME) ?: SettingsDefaults.EDITOR_THEME).let {
            when (it) { "Default" -> "FOLLOW_APP"; "Darcula" -> "DARCULA"; else -> it }
        })
    }
    var editorShowWhitespace     by remember { mutableStateOf(prefs.getBoolean("pref_show_whitespace", false)) }
    var editorAutoComplete       by remember { mutableStateOf(prefs.getBoolean("pref_auto_complete", true)) }
    var editorIgnoreCase         by remember { mutableStateOf(prefs.getBoolean("pref_ignore_case", true)) }
    var editorHighlightCurrentLine by remember { mutableStateOf(prefs.getBoolean("pref_highlight_line", true)) }
    var editorCodeHighlight      by remember { mutableStateOf(prefs.getBoolean("pref_code_highlight", true)) }
    var editorFoldingEnabled     by remember { mutableStateOf(prefs.getBoolean("pref_folding_enabled", true)) }
    var textActionGoToDefinition by remember { mutableStateOf(Settings.text_action_go_to_definition) }
    var textActionFindReferences by remember { mutableStateOf(Settings.text_action_find_references) }
    var editorEnableTabs         by remember { mutableStateOf(prefs.getBoolean("pref_enable_tabs", true)) }
    var editorAutoOpenAfterCreate by remember { mutableStateOf(com.zfsn.visiodroidstudio.ui.editor.EditorPreferenceStore.isAutoOpenAfterCreate(context)) }
    var editorAutoSave by remember { mutableStateOf(prefs.getBoolean("pref_auto_save", false)) }
    var editorAutoSaveDelay by remember { mutableIntStateOf(prefs.getInt("pref_auto_save_delay", 3).coerceIn(1, 10)) }
    var editorSaveSuccessTip by remember { mutableStateOf(prefs.getBoolean("pref_save_success_tip", true)) }
    var editorIndentGuides by remember { mutableStateOf(prefs.getBoolean("pref_indent_guides", true)) }
    var editorMinimap by remember { mutableStateOf(prefs.getBoolean("pref_minimap", false)) }
    var editorSymbolKeys         by remember {
        mutableStateOf(prefs.getString("pref_symbol_keys",
            """Tab { } ( ) [ ] < > ; = " ' : , . / \ + - * ! ? $ % & |""") ?: "")
    }
    // ── 编辑器界面外观 ─────────────────────────────────────────────────────────
    var uiTopBarStyle         by remember { mutableStateOf(prefs.getString("pref_ui_topbar_style", "default") ?: "default") }
    var uiDrawerWidthFraction by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_drawer_width", 0.78f).coerceIn(0.55f, 0.92f)) }
    var uiTreeFontSize        by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_tree_font_size", 13f).coerceIn(10f, 18f)) }
    var uiTabBarHeight        by remember { mutableStateOf(prefs.getString("pref_ui_tab_height", "normal") ?: "normal") }
    var uiEditorLineSpacing   by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_line_spacing", 1.1f).coerceIn(1.0f, 2.0f)) }
    var editorTreeLoadAnimation by remember {
        mutableStateOf(prefs.getBoolean("pref_tree_load_animation", SettingsDefaults.TREE_LOAD_ANIMATION))
    }
    var uiTabCornerStyle      by remember { mutableStateOf(prefs.getString("pref_ui_tab_corner", "medium") ?: "medium") }
    var uiShowSymbolBar       by remember { mutableStateOf(prefs.getBoolean("pref_ui_show_symbol_bar", true)) }
    var uiEditorPadding       by remember { mutableIntStateOf(prefs.getInt("pref_ui_editor_padding", 4)) }
    // ── 字体设置 ────────────────────────────────────────────────────────────────
    // 内置字体：动态扫描 assets/fonts 目录，无需手动维护列表
    val builtinFonts: List<Pair<String, String>> = remember {
        val result = mutableListOf("系统默认" to "")
        runCatching {
            context.assets.list("fonts")?.forEach { fileName ->
                val ext = fileName.substringAfterLast('.', "").lowercase()
                if (ext in EDITOR_FONT_EXTENSIONS) {
                    val displayName = fileName.substringBeforeLast('.')
                        .replace('-', ' ').replace('_', ' ')
                    val key = "assets:fonts/$fileName"
                    result.add(displayName to key)
                }
            }
        }
        result
    }
    // 字体应用范围："editor" / "global" / "all"
    var fontScope by remember { mutableStateOf(prefs.getString("pref_font_scope", "all") ?: "all") }
    val selectedFontPreferenceKey = if (fontScope == "global") "pref_global_font" else "pref_editor_font"
    val selectedFontDefault = if (fontScope == "global") SettingsDefaults.GLOBAL_FONT_KEY else SettingsDefaults.EDITOR_FONT_KEY
    var selectedFontName by remember {
        mutableStateOf(prefs.getString(selectedFontPreferenceKey, selectedFontDefault) ?: selectedFontDefault)
    }
    var pendingFontDelete by remember { mutableStateOf<File?>(null) }
    // 全局 UI 字体启动时同步到 AppThemeState
    val initGlobalFont = remember { prefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY) ?: SettingsDefaults.GLOBAL_FONT_KEY }
    LaunchedEffect(Unit) { AppThemeState.globalFontKey = initGlobalFont }
    var userFontFiles by remember { mutableStateOf(emptyList<File>()) }
    // 私有字体导入目录（app 内部，单文件导入存放于此）
    val singleFontDir: File = remember {
        File(context.filesDir, "user_fonts").also { it.mkdirs() }
    }
    // 刷新字体列表：只扫描 app 私有导入目录
    fun refreshUserFonts() {
        val files = if (singleFontDir.exists()) {
            singleFontDir.listFiles { f -> f.extension.lowercase() in EDITOR_FONT_EXTENSIONS }
                ?.sortedBy { it.nameWithoutExtension }
                ?.toList() ?: emptyList()
        } else emptyList()
        userFontFiles = files
    }
    LaunchedEffect(Unit) { refreshUserFonts() }
    // 单个字体文件选择器
    val singleFontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = run {
            var name = ""
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val col = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && col >= 0) name = cursor.getString(col)
            }
            val fallbackExt = inferFontExtensionFromMimeType(context.contentResolver.getType(uri))
            name.ifBlank { "imported_font_${System.currentTimeMillis()}.$fallbackExt" }
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext !in EDITOR_FONT_EXTENSIONS) {
            Toast.makeText(context, "仅支持 .ttf / .otf 格式", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val dest = File(singleFontDir, fileName)
        runCatching {
            val inputStream = context.contentResolver.openInputStream(uri) ?: error("无法读取所选字体")
            inputStream.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            check(dest.length() > 0L) { "字体文件为空" }
            refreshUserFonts()
            Toast.makeText(context, "已导入：${dest.nameWithoutExtension}", Toast.LENGTH_SHORT).show()
        }.onFailure {
            if (dest.exists()) dest.delete()
            Toast.makeText(context, "导入失败：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // ── 备份状态 ──────────────────────────────────────────────────────────────
    var backupMasterEnabled  by remember { mutableStateOf(BackupManager.isBackupEnabled(context)) }
    var autoBackupEnabled    by remember { mutableStateOf(BackupManager.isAutoBackupEnabled(context)) }
    var backupIntervalMinutes by remember { mutableIntStateOf(BackupManager.getBackupIntervalMinutes(context)) }
    var backupIntervalInput  by remember { mutableStateOf(backupIntervalMinutes.toString()) }
    var backupIntervalInputError by remember { mutableStateOf(false) }
    var backupFormat         by remember { mutableStateOf(BackupManager.getBackupFormat(context)) }
    var backupMaxCount       by remember { mutableIntStateOf(BackupManager.getMaxBackupCount(context)) }
    var backupOnCreate       by remember { mutableStateOf(BackupManager.isBackupOnCreateEnabled(context)) }
    var backupOnRename       by remember { mutableStateOf(BackupManager.isBackupOnRenameEnabled(context)) }
    var backupEntries        by remember { mutableStateOf(BackupManager.listBackups(context)) }
    var backupPendingDelete  by remember { mutableStateOf<com.zfsn.visiodroidstudio.backup.BackupEntry?>(null) }
    var autoBackupScope      by remember { mutableStateOf(BackupManager.getBackupScope(context)) }
    var backupDirectory      by remember { mutableStateOf(BackupManager.getBackupDirectory(context).absolutePath) }
    var editingBackupDir     by remember { mutableStateOf(false) }
    var backupDirInput       by remember { mutableStateOf(backupDirectory) }
    var showAutoProjectDialog by remember { mutableStateOf(false) }
    var showManualBackupDialog by remember { mutableStateOf(false) }
    var autoSelectedProjects by remember { mutableStateOf(BackupManager.getSelectedBackupProjects(context)) }
    var manualSelectedProjects by remember { mutableStateOf(setOf<String>()) }
    var availableProjects      by remember { mutableStateOf(emptyList<String>()) }
    val lastBackupTime = prefs.getLong("backup_last_time", 0L)
    val lastBackupText = remember(lastBackupTime) {
        if (lastBackupTime <= 0L) "尚未备份"
        else SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(lastBackupTime))
    }
    fun refreshBackupEntries() {
        backupEntries = BackupManager.listBackups(context)
    }


    LaunchedEffect(Unit) {
        val projects = BackupManager.getSourceDirectory()
            .listFiles()?.filter { it.isDirectory }?.map { it.name } ?: emptyList()
        availableProjects = projects
        manualSelectedProjects = projects.toSet()
    }

    val backupDirLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let {
            val path = it.path ?: ""
            val realPath = if (path.contains("primary:"))
                "/storage/emulated/0/" + path.substringAfter("primary:") else path
            backupDirInput = realPath
            backupDirectory = realPath
            BackupManager.setBackupDirectory(context, realPath)
            Toast.makeText(context, "备份目录已保存", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveBoolean(key: String, value: Boolean) = SettingsRepository.edit(context) { putBoolean(key, value) }
    fun saveInt(key: String, value: Int)          = SettingsRepository.edit(context) { putInt(key, value) }
    fun saveFloat(key: String, value: Float)      = SettingsRepository.edit(context) { putFloat(key, value) }
    fun saveString(key: String, value: String)    = SettingsRepository.edit(context) { putString(key, value) }
    val defaultProjectsDir = prefs.getString("default_dir", "/storage/emulated/0/VisioDroidStudio/Projects") ?: ""

    // ═══════════════════════════════════════════════════════════════════════════
    // 弹窗：选择自动备份的项目
    // ═══════════════════════════════════════════════════════════════════════════
    if (showAutoProjectDialog) {
        var tempSelected by remember { mutableStateOf(autoSelectedProjects) }
        AlertDialog(
            onDismissRequest = { showAutoProjectDialog = false },
            title = { Text("选择自动备份项目", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "选择需要自动备份的项目",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { tempSelected = availableProjects.toSet() }) {
                            Icon(Icons.Default.SelectAll, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("全选")
                        }
                        TextButton(onClick = { tempSelected = emptySet() }) {
                            Text("取消全选")
                        }
                    }
                    HorizontalDivider()
                    if (availableProjects.isEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "暂无可用项目",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                            availableProjects.forEach { proj ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = LocalIndication.current
                                        ) {
                                            tempSelected = if (tempSelected.contains(proj))
                                                tempSelected - proj else tempSelected + proj
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = tempSelected.contains(proj),
                                        onCheckedChange = { checked ->
                                            tempSelected = if (checked) tempSelected + proj else tempSelected - proj
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(proj, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    autoSelectedProjects = tempSelected
                    BackupManager.setSelectedBackupProjects(context, tempSelected)
                    showAutoProjectDialog = false
                    Toast.makeText(context, "已保存项目选择", Toast.LENGTH_SHORT).show()
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { showAutoProjectDialog = false }) { Text("取消") }
            }
        )
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 弹窗：手动立即备份
    // ═══════════════════════════════════════════════════════════════════════════
    if (showManualBackupDialog) {
        var tempManual by remember { mutableStateOf(manualSelectedProjects) }
        AlertDialog(
            onDismissRequest = { showManualBackupDialog = false },
            title = { Text("手动备份", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "选择要立即备份的项目",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { tempManual = availableProjects.toSet() }) {
                            Icon(Icons.Default.SelectAll, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("全选")
                        }
                        TextButton(onClick = { tempManual = emptySet() }) {
                            Text("取消全选")
                        }
                    }
                    HorizontalDivider()
                    if (availableProjects.isEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "暂无可备份的项目",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                            availableProjects.forEach { proj ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = LocalIndication.current
                                        ) {
                                            tempManual = if (tempManual.contains(proj))
                                                tempManual - proj else tempManual + proj
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = tempManual.contains(proj),
                                        onCheckedChange = { checked ->
                                            tempManual = if (checked) tempManual + proj else tempManual - proj
                                        }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(proj, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if (tempManual.isEmpty() && availableProjects.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "⚠ 请至少选择一个项目",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        manualSelectedProjects = tempManual
                        showManualBackupDialog = false
                        onRequestBackupNow(tempManual.takeIf { it.isNotEmpty() })
                    },
                    enabled = tempManual.isNotEmpty()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("立即备份")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualBackupDialog = false }) { Text("取消") }
            }
        )
    }

    backupPendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { backupPendingDelete = null },
            title = { Text("删除备份？") },
            text = { Text("将永久删除 ${entry.name}") },
            confirmButton = {
                Button(
                    onClick = {
                        backupPendingDelete = null
                        scope.launch {
                            val result = BackupManager.deleteBackup(entry)
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                            refreshBackupEntries()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { backupPendingDelete = null }) { Text("取消") }
            },
        )
    }

    pendingFontDelete?.let { fontFile ->
        AlertDialog(
            onDismissRequest = { pendingFontDelete = null },
            title = { Text("删除字体？") },
            text = { Text("将删除已导入字体 ${fontFile.nameWithoutExtension}") },
            confirmButton = {
                Button(
                    onClick = {
                        val fontsInUse = setOf(
                            prefs.getString("pref_editor_font", SettingsDefaults.EDITOR_FONT_KEY),
                            prefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY),
                        )
                        if (fontFile.absolutePath !in fontsInUse && fontFile.delete()) {
                            userFontFiles = userFontFiles.filterNot { it.absolutePath == fontFile.absolutePath }
                            Toast.makeText(context, "字体已删除", Toast.LENGTH_SHORT).show()
                        }
                        pendingFontDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingFontDelete = null }) { Text("取消") } },
        )
    }

    val routeStateHolder = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = settingsRoute,
        transitionSpec = { VdsMotion.fadeContent },
        label = "settings_route_content"
    ) { route ->
        routeStateHolder.SaveableStateProvider(route) {
        val routeScrollState = if (route == "all_backup") backupScrollState else rememberScrollState()
        when (route) {
            "all_prettier" -> com.zfsn.visiodroidstudio.ui.settings.PrettierSettingsScreen(
                onBack = { settingsRoute = "all" },
                highlightRequested = false,
            )

            "all_lsp" -> com.rk.activities.settings.EmbeddedLspSettingsHost(
                onRootBack = { settingsRoute = "all" },
            )

            "about" -> AboutSettingsDetailPage(
                onBack = { settingsRoute = "all" },
                onOpenAboutUs = onOpenAboutUs,
                onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                onOpenUpdate = onOpenUpdate,
                onOpenFeedback = onOpenFeedback,
                onOpenTroubleshoot = onOpenTroubleshoot,
                onOpenDonate = onOpenDonate,
                onOpenOnboarding = onOpenOnboarding
            )

            "all_theme" -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "主题",
                onBack = { settingsRoute = "all" },
                scrollState = routeScrollState
            ) {
            // ════════════════════════════════════════════════════════════════
            // 外观与显示
            // ════════════════════════════════════════════════════════════════
            VdsThemeCombinationCard(title = "应用主题", icon = Icons.Default.NightsStay) {
                ThemeChoiceSegment(
                selected = appThemeMode.name,
                options = listOf("SYSTEM", "LIGHT", "DARK"),
                label = { mode -> when (mode) { "LIGHT" -> "浅色"; "DARK" -> "深色"; else -> "跟随系统" } },
                onSelected = { mode ->
                    appThemeMode = ThemeMode.valueOf(mode)
                    AppThemeState.themeMode = appThemeMode
                    saveString("app_theme_mode", appThemeMode.name)
                }
                )
            }

            // ════════════════════════════════════════════════════════════════
            // 配色方案选择器
            // ════════════════════════════════════════════════════════════════
            VdsThemeCombinationCard(title = "配色方案", icon = Icons.Default.Palette) {
                ColorSchemeSection(
                colorSchemeKey      = colorSchemeKey,
                colorSchemeEnabled  = colorSchemeEnabled,
                customPrimaryLong   = customPrimaryLong,
                customSecondaryLong = customSecondaryLong,
                customTertiaryLong  = customTertiaryLong,
                isDark              = appThemeMode.effectiveAppDark(isSystemInDarkTheme()),
                savedCustomSchemes  = savedCustomSchemes,
                onSchemeSelected    = { key ->
                    colorSchemeKey = key
                    AppThemeState.colorSchemeKey = key
                    saveString("color_scheme_key", key)
                },
                onEnableScheme      = {
                    // 重新开启：持久化开关状态，从内存恢复配色到 AppThemeState
                    colorSchemeEnabled = true
                    SettingsRepository.edit(prefs) { putBoolean("color_scheme_enabled", true) }
                    AppThemeState.colorSchemeKey  = colorSchemeKey
                    AppThemeState.customPrimary   = customPrimaryLong
                    AppThemeState.customSecondary = customSecondaryLong
                    AppThemeState.customTertiary  = customTertiaryLong
                },
                onDisableScheme     = {
                    // 关闭开关：持久化开关状态，AppThemeState 切回系统默认
                    // 配色 key 和自定义颜色保留在 prefs，下次开启会恢复
                    colorSchemeEnabled = false
                    SettingsRepository.edit(prefs) { putBoolean("color_scheme_enabled", false) }
                    AppThemeState.colorSchemeKey  = "system_default"
                    AppThemeState.customPrimary   = 0L
                    AppThemeState.customSecondary = 0L
                    AppThemeState.customTertiary  = 0L
                },
                onCustomColorChange = { channel, colorLong ->
                    when (channel) {
                        0 -> { customPrimaryLong = colorLong; AppThemeState.customPrimary = colorLong; SettingsRepository.edit(prefs) { putLong("custom_color_primary", colorLong) } }
                        1 -> { customSecondaryLong = colorLong; AppThemeState.customSecondary = colorLong; SettingsRepository.edit(prefs) { putLong("custom_color_secondary", colorLong) } }
                        2 -> { customTertiaryLong = colorLong; AppThemeState.customTertiary = colorLong; SettingsRepository.edit(prefs) { putLong("custom_color_tertiary", colorLong) } }
                    }
                },
                onResetCustomColors = {
                    customPrimaryLong = 0L; AppThemeState.customPrimary = 0L; SettingsRepository.edit(prefs) { putLong("custom_color_primary", 0L) }
                    customSecondaryLong = 0L; AppThemeState.customSecondary = 0L; SettingsRepository.edit(prefs) { putLong("custom_color_secondary", 0L) }
                    customTertiaryLong = 0L; AppThemeState.customTertiary = 0L; SettingsRepository.edit(prefs) { putLong("custom_color_tertiary", 0L) }
                },
                onSaveCustomScheme  = { schemeLabel ->
                    val scheme = saveCustomScheme(prefs, customPrimaryLong, customSecondaryLong, customTertiaryLong, schemeLabel)
                    savedCustomSchemes = savedCustomSchemes + scheme
                    // 同时把这套自定义配色的 key 选中
                    colorSchemeKey = scheme.key
                    AppThemeState.colorSchemeKey = scheme.key
                    saveString("color_scheme_key", scheme.key)
                    Toast.makeText(context, "已保存为「${scheme.label}」", Toast.LENGTH_SHORT).show()
                },
                onDeleteCustomScheme = { key ->
                    deleteCustomScheme(prefs, key)
                    savedCustomSchemes = savedCustomSchemes.filter { it.key != key }
                    // 如果删的是当前选中的，切回系统默认
                    if (colorSchemeKey == key) {
                        colorSchemeKey = "system_default"
                        AppThemeState.colorSchemeKey = "system_default"
                        saveString("color_scheme_key", "system_default")
                    }
                }
                )
            }

            VdsThemePlainSection(title = "字体", icon = Icons.Default.TextFields) {
                ThemeChoiceSegment(
                    selected = fontScope,
                    options = listOf("editor", "global", "all"),
                    label = { scopeKey ->
                        when (scopeKey) {
                            "editor" -> "编辑器"
                            "global" -> "界面"
                            else -> "全部"
                        }
                    },
                    onSelected = { scopeKey ->
                        fontScope = scopeKey
                        saveString("pref_font_scope", scopeKey)
                        selectedFontName = when (scopeKey) {
                            "global" -> prefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY)
                                ?: SettingsDefaults.GLOBAL_FONT_KEY
                            else -> prefs.getString("pref_editor_font", SettingsDefaults.EDITOR_FONT_KEY)
                                ?: SettingsDefaults.EDITOR_FONT_KEY
                        }
                    },
                )
                PreferenceDivider()
                val fontOptions = listOf(SettingsDefaults.GLOBAL_FONT_KEY) +
                    builtinFonts.map { it.second }.filterNot { it == SettingsDefaults.GLOBAL_FONT_KEY } +
                    userFontFiles.map(File::getAbsolutePath)
                fontOptions.distinct().forEachIndexed { index, key ->
                    val fontFile = userFontFiles.firstOrNull { it.absolutePath == key }
                    val inUse = key in setOf(
                        prefs.getString("pref_editor_font", SettingsDefaults.EDITOR_FONT_KEY),
                        prefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY),
                    )
                    val fontLabel = builtinFonts.firstOrNull { it.second == key }?.first?.let { name ->
                        if (key == SettingsDefaults.GLOBAL_FONT_KEY) "Outfit Regular（默认）" else name
                    } ?: fontFile?.nameWithoutExtension ?: "Outfit Regular"
                    VdsFontRow(
                        name = fontLabel,
                        fontKey = key,
                        selected = selectedFontName == key,
                        supportingText = when {
                            inUse -> "当前正在使用"
                            fontFile != null -> "已导入字体"
                            else -> null
                        },
                        actionIcon = fontFile?.let { Icons.Default.DeleteForever },
                        actionDescription = fontFile?.let { "删除字体" },
                        actionEnabled = !inUse,
                        onAction = fontFile?.let { { pendingFontDelete = fontFile } },
                        onSelect = {
                        selectedFontName = key
                        when (fontScope) {
                            "editor" -> saveString("pref_editor_font", key)
                            "global" -> {
                                saveString("pref_global_font", key)
                                AppThemeState.globalFontKey = key
                            }
                            "all" -> {
                                saveString("pref_editor_font", key)
                                saveString("pref_global_font", key)
                                AppThemeState.globalFontKey = key
                            }
                        }
                    },
                    )
                    if (index < fontOptions.distinct().lastIndex) PreferenceDivider()
                }
                PreferenceDivider()
                PreferenceTemplate(
                    modifier = Modifier.clickable {
                        singleFontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*"))
                    },
                    title = { Text("导入字体") },
                    description = { Text("添加 TTF 或 OTF 字体文件") },
                    startWidget = { Icon(Icons.Default.FontDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                )
            }

            Spacer(Modifier.height(32.dp))
        }

            "all_appearance" -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "外观与交互",
                onBack = { settingsRoute = "all" },
                scrollState = routeScrollState
            ) {
                PreferenceGroup(heading = "项目列表") {
                    SettingsSwitchCard(Icons.Default.CalendarToday, "显示最后修改日期", "在项目卡片显示日期", showLastModifiedDate) {
                        showLastModifiedDate = it; saveBoolean("show_last_modified", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Label, "显示项目类型标签", "显示项目类型", showTypeTag) {
                        showTypeTag = it; saveBoolean("show_type_tag", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.ColorLens, "显示项目颜色竖条", "在标准列表左侧显示项目类型颜色", showProjectColorBar) {
                        showProjectColorBar = it; saveBoolean("show_project_color_bar", it)
                    }
                }
                PreferenceGroup(heading = "交互") {
                    SettingsSwitchCard(Icons.Default.Warning, "退出未保存提示", "退出前提醒保存", exitUnsavedConfirmEnabled) {
                        exitUnsavedConfirmEnabled = it; saveBoolean("exit_unsaved_confirm_enabled", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Shield, "误触二级保护", "放弃更改后仍可在主页找回", discardGuardEnabled) {
                        discardGuardEnabled = it; saveBoolean("discard_guard_enabled", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.DeleteForever, "删除前二次确认", "删除项目前确认", enableDeleteConfirm) {
                        enableDeleteConfirm = it; saveBoolean("delete_confirm", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Vibration, "触感反馈", "操作时提供震动反馈", enableHapticFeedback) {
                        enableHapticFeedback = it; saveBoolean("haptic_feedback", it)
                    }
                    PreferenceDivider()
                    SettingsSliderCard(
                        icon = Icons.Default.Vibration,
                        title = "触感强度",
                        valueLabel = "${(hapticStrength * 100).roundToInt()}%",
                        value = hapticStrength,
                        onValueChange = {
                            hapticStrength = it
                            saveFloat("haptic_strength", it)
                            val amplitude = (it * 255).roundToInt().coerceIn(1, 255)
                            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                            } else {
                                @Suppress("DEPRECATION")
                                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                            }
                            vibrator?.vibrate(VibrationEffect.createOneShot(24, amplitude))
                        },
                        valueRange = 0.1f..1f,
                        steps = 8,
                        enabled = enableHapticFeedback,
                    )
                }
                Spacer(Modifier.height(32.dp))
            }

            "all_editor" -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "编辑器",
                onBack = { settingsRoute = "all" },
                scrollState = routeScrollState
            ) {
            PreferenceGroup(heading = "保存与显示") {
                SettingsSwitchCard(Icons.Default.Save, "自动保存", "编辑后自动保存文件", editorAutoSave) {
                    editorAutoSave = it; saveBoolean("pref_auto_save", it)
                }
                PreferenceDivider()
                SettingsSliderCard(
                    icon = Icons.Default.Tune,
                    title = "自动保存延迟",
                    valueLabel = "$editorAutoSaveDelay 秒",
                    value = editorAutoSaveDelay.toFloat(),
                    onValueChange = { editorAutoSaveDelay = it.roundToInt().coerceIn(1, 10); saveInt("pref_auto_save_delay", editorAutoSaveDelay) },
                    valueRange = 1f..10f,
                    steps = 8,
                    enabled = editorAutoSave,
                )
                PreferenceDivider()
                SettingsSwitchCard(Icons.Default.CheckCircle, "保存成功提示", "保存完成时显示短提示", editorSaveSuccessTip) {
                    editorSaveSuccessTip = it; saveBoolean("pref_save_success_tip", it)
                }
                PreferenceDivider()
                SettingsSwitchCard(Icons.Default.FormatListNumbered, "缩进参考线", "显示代码块缩进层级", editorIndentGuides) {
                    editorIndentGuides = it; saveBoolean("pref_indent_guides", it)
                }
                PreferenceDivider()
                SettingsSwitchCard(Icons.Default.ViewWeek, "Minimap", "在编辑区右侧显示代码缩略图", editorMinimap) {
                    editorMinimap = it; saveBoolean("pref_minimap", it)
                }
            }
            SectionDivider()

            // ════════════════════════════════════════════════════════════════
            // 编辑器设置
            // ════════════════════════════════════════════════════════════════
            PreferenceGroup(heading = "编辑器") {
            SettingsSwitchCard(Icons.Default.Code, "启用编辑器自定义设置", "关闭后使用默认配置", editorEnabled) {
                editorEnabled = it; saveBoolean("editor_enabled", it)
            }
            AnimatedVisibility(visible = editorEnabled, enter = VdsMotion.fadeEnter + expandVertically(), exit = VdsMotion.fadeExit + shrinkVertically()) {
                Column {
                    PreferenceDivider()
                    SettingsRadioCard(
                        icon = Icons.Default.Code,
                        title = "编辑器主题",
                        description = "与编辑器页面共用同一套设置，实时生效",
                        selected = editorTheme,
                        options = listOf("FOLLOW_APP", "LIGHT", "DARCULA"),
                        label = {
                            when (it) {
                                "LIGHT" -> "浅色"
                                "DARCULA" -> "Darcula（暗黑 IDE 风格）"
                                else -> "跟随应用"
                            }
                        },
                        onSelected = { editorTheme = it; AppThemeState.editorTheme = it; saveString("pref_theme", it) }
                    )
                    PreferenceDivider()
                    SettingsSliderCard(
                        icon = Icons.Default.Refresh,
                        title = "字体大小",
                        valueLabel = "${editorFontSize.toInt()} sp",
                        value = editorFontSize,
                        onValueChange = { editorFontSize = it; AppThemeState.editorFontSize = it; saveFloat("pref_font_size", it) },
                        valueRange = SettingsDefaults.EDITOR_FONT_SIZE_MIN..SettingsDefaults.EDITOR_FONT_SIZE_MAX,
                        steps = 18
                    )
                    PreferenceDivider()
                    SettingsSliderCard(
                        icon = Icons.Default.Label,
                        title = "Tab 缩进宽度",
                        valueLabel = "$editorTabWidth 格",
                        value = editorTabWidth.toFloat(),
                        onValueChange = { editorTabWidth = it.toInt(); AppThemeState.editorTabWidth = it.toInt(); saveInt("pref_tab_width", editorTabWidth) },
                        valueRange = 2f..8f, steps = 5
                    )
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Refresh, "自动换行", "超长行自动折行显示", editorWordWrap) { editorWordWrap = it; saveBoolean("pref_word_wrap", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Info, "显示行号", "左侧显示行号标尺", editorLineNumbers) { editorLineNumbers = it; saveBoolean("pref_line_numbers", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.VisibilityOff, "显示空白字符", "可视化空格与 Tab", editorShowWhitespace) { editorShowWhitespace = it; saveBoolean("pref_show_whitespace", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Code, "自动代码补全", "键入时弹出智能提示", editorAutoComplete) { editorAutoComplete = it; saveBoolean("pref_auto_complete", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Search, "忽略大小写匹配", "搜索与补全提示忽略大小写", editorIgnoreCase) { editorIgnoreCase = it; saveBoolean("pref_ignore_case", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Edit, "高亮当前行", "高亮显示光标所在代码行", editorHighlightCurrentLine) { editorHighlightCurrentLine = it; saveBoolean("pref_highlight_line", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Code, "代码高亮", "针对常见语言启用语法高亮", editorCodeHighlight) { editorCodeHighlight = it; saveBoolean("pref_code_highlight", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Code, "代码折叠", "在行号区域显示可点击的折叠按钮", editorFoldingEnabled) {
                        editorFoldingEnabled = it
                        saveBoolean("pref_folding_enabled", it)
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.OpenInNew, "转到定义", "在文本操作栏显示转到定义", textActionGoToDefinition) {
                        textActionGoToDefinition = it
                        Settings.text_action_go_to_definition = it
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Search, "查找引用", "在文本操作栏显示查找引用", textActionFindReferences) {
                        textActionFindReferences = it
                        Settings.text_action_find_references = it
                    }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.Label, "显示标签栏", "顶部显示已打开文件标签", editorEnableTabs) { editorEnableTabs = it; saveBoolean("pref_enable_tabs", it) }
                    PreferenceDivider()
                    SettingsSwitchCard(Icons.Default.OpenInNew, "创建后自动打开", "新建文件完成后直接进入编辑器", editorAutoOpenAfterCreate) {
                        editorAutoOpenAfterCreate = it
                        com.zfsn.visiodroidstudio.ui.editor.EditorPreferenceStore.setAutoOpenAfterCreate(context, it)
                    }

                    // 自定义底部快捷键盘
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GradientIconBox(
                                    icon = Icons.Default.Settings,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(
                                        "自定义底部快捷键盘",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        "符号之间用空格分隔",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = editorSymbolKeys,
                                onValueChange = { editorSymbolKeys = it; saveString("pref_symbol_keys", it) },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                maxLines = 5,
                                label = { Text("符号键盘内容") },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }
            }
            }

            // ════════════════════════════════════════════════════════════════
            // 编辑器界面外观
            // ════════════════════════════════════════════════════════════════
            PreferenceGroup(heading = "编辑器界面外观") {

            // ── 顶栏样式 ─────────────────────────────────────────────────────
            SettingsRadioCard(
                icon = Icons.Default.Palette,
                title = "顶栏样式",
                description = "编辑器 TopAppBar 的背景颜色风格",
                selected = uiTopBarStyle,
                options = listOf("default", "filled", "transparent"),
                label = {
                    when (it) {
                        "filled"      -> "强调色填充（primaryContainer）"
                        "transparent" -> "透明"
                        else          -> "默认（Surface）"
                    }
                },
                onSelected = { uiTopBarStyle = it; saveString("pref_ui_topbar_style", it) }
            )

            // ── Tab 栏标签高度 ───────────────────────────────────────────────
            SettingsRadioCard(
                icon = Icons.Default.ViewWeek,
                title = "Tab 栏标签高度",
                description = "编辑器顶部已打开文件标签高度",
                selected = uiTabBarHeight,
                options = listOf("compact", "normal", "large"),
                label = {
                    when (it) {
                        "compact" -> "紧凑 (30dp)——更多屏幕空间"
                        "large"   -> "宽松 (44dp)——更易点击"
                        else      -> "正常 (36dp)——默认高度"
                    }
                },
                onSelected = { uiTabBarHeight = it; saveString("pref_ui_tab_height", it) }
            )

            // ── Tab 圆角风格 ─────────────────────────────────────────────────
            SettingsRadioCard(
                icon = Icons.Default.Tune,
                title = "Tab 圆角风格",
                description = "标签栏圆角大小",
                selected = uiTabCornerStyle,
                options = listOf("small", "medium", "large"),
                label = {
                    when (it) {
                        "small" -> "方形 (4dp)——接近 IDE 风格"
                        "large" -> "胶囊 (14dp)——更现代外观"
                        else    -> "圆润 (8dp)——默认风格"
                    }
                },
                onSelected = { uiTabCornerStyle = it; saveString("pref_ui_tab_corner", it) }
            )

            // ── 文件树宽度 & 字体大小 ────────────────────────────────────────
            SettingsSliderCard(
                icon = Icons.Default.FolderOpen,
                title = "文件树宽度比例",
                valueLabel = "${(uiDrawerWidthFraction * 100).toInt()}%",
                value = uiDrawerWidthFraction,
                onValueChange = { uiDrawerWidthFraction = it; saveFloat("pref_ui_drawer_width", it) },
                valueRange = 0.55f..0.92f, steps = 9
            )
            SettingsSliderCard(
                icon = Icons.Default.TextFields,
                title = "文件树字体大小",
                valueLabel = "${uiTreeFontSize.toInt()} sp",
                value = uiTreeFontSize,
                onValueChange = { uiTreeFontSize = it; saveFloat("pref_ui_tree_font_size", it) },
                valueRange = 10f..18f, steps = 7
            )
            SettingsSliderCard(
                icon = Icons.Default.Edit,
                title = "编辑区行间距",
                valueLabel = "${"%.1f".format(uiEditorLineSpacing)}x",
                value = uiEditorLineSpacing,
                onValueChange = { uiEditorLineSpacing = it; saveFloat("pref_ui_line_spacing", it) },
                valueRange = 1.0f..2.0f, steps = 9
            )
            SettingsSliderCard(
                icon = Icons.Default.Code,
                title = "编辑区水平内边距",
                valueLabel = "$uiEditorPadding dp",
                value = uiEditorPadding.toFloat(),
                onValueChange = { uiEditorPadding = it.toInt(); saveInt("pref_ui_editor_padding", it.toInt()) },
                valueRange = 0f..24f, steps = 7
            )
            // ── 开关项 ────────────────────────────────────────────────────────
            SettingsSwitchCard(Icons.Default.Label, "目录展开与收起动画", "展开目录时显示过渡动画", editorTreeLoadAnimation) {
                editorTreeLoadAnimation = it
                saveBoolean("pref_tree_load_animation", it)
            }
            SettingsSwitchCard(Icons.Default.Settings, "显示底部符号栏", "关闭后快捷键盘完全隐藏", uiShowSymbolBar) {
                uiShowSymbolBar = it; saveBoolean("pref_ui_show_symbol_bar", it)
            }
            }

            SectionDivider()
        }

            "all_mcp" -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "MCP",
                onBack = { settingsRoute = "all" },
                scrollState = routeScrollState
            ) {
            PreferenceGroup(heading = "MCP 管理器") {
                SettingsInfoCard(
                icon = Icons.Default.Hub,
                title = "打开 MCP 管理器",
                description = "选择项目、管理服务、复制 Endpoint 并配置入口",
                onClick = onOpenMcp,
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.primary
                )
            }

            SectionDivider()
        }

            "all_backup" -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "本地备份",
                onBack = { settingsRoute = "all" },
                scrollState = routeScrollState
            ) {
            PreferenceGroupHeading("备份概览")
            LocalBackupOverviewCard {
                ListItem(
                    headlineContent = {
                        Text(
                            "备份总开关",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    supportingContent = {
                        Text(
                            if (backupMasterEnabled) "✓ 备份功能已启用" else "关闭后所有备份功能均不可用",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (backupMasterEnabled)
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingContent = {
                        GradientIconBox(
                            icon = Icons.Default.PowerSettingsNew,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            size = 44
                        )
                    },
                    trailingContent = {
                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                            checked = backupMasterEnabled,
                            onCheckedChange = null,
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = LocalIndication.current
                    ) {
                        backupMasterEnabled = !backupMasterEnabled
                        BackupManager.setBackupEnabled(context, backupMasterEnabled)
                    }
                )
            AnimatedVisibility(
                visible = backupMasterEnabled,
                enter = BackupExpandEnter,
                exit = BackupExpandExit,
            ) {
                Column {
                    // ── 2. 自动备份 ───────────────────────────────────────────
                    LocalBackupGroupCard {
                        Column {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        "自动备份",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        "保存文件时按设定间隔自动备份",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingContent = {
                                    GradientIconBox(
                                        icon = Icons.Default.BackupTable,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                },
                                trailingContent = {
                                    com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                        checked = autoBackupEnabled,
                                        onCheckedChange = null,
                                    )
                                },
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = LocalIndication.current
                                ) {
                                    autoBackupEnabled = !autoBackupEnabled
                                    BackupManager.setAutoBackupEnabled(context, autoBackupEnabled)
                                }
                            )

                            AnimatedVisibility(
                                visible = autoBackupEnabled,
                                enter = BackupExpandEnter,
                                exit = BackupExpandExit,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 16.dp)
                                ) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                                    // ── 备份间隔 ────────────────────────────────
                                    SubSectionLabel("备份间隔")
                                    Spacer(Modifier.height(8.dp))

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        BackupIntervalPreset.values().forEach { preset ->
                                            FilterChip(
                                                selected = backupIntervalMinutes == preset.minutes,
                                                onClick = {
                                                    backupIntervalMinutes = preset.minutes
                                                    backupIntervalInput = preset.minutes.toString()
                                                    backupIntervalInputError = false
                                                    BackupManager.setBackupIntervalMinutes(context, preset.minutes)
                                                },
                                                label = {
                                                    Text(preset.label, style = MaterialTheme.typography.labelMedium)
                                                }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))

                                    val keyboardController = LocalSoftwareKeyboardController.current
                                    fun confirmInterval() {
                                        val mins = backupIntervalInput.toIntOrNull()
                                        if (mins != null && mins >= 1) {
                                            backupIntervalMinutes = mins
                                            backupIntervalInputError = false
                                            BackupManager.setBackupIntervalMinutes(context, mins)
                                            keyboardController?.hide()
                                            Toast.makeText(context, "备份间隔已设置为 ${mins} 分钟", Toast.LENGTH_SHORT).show()
                                        } else {
                                            backupIntervalInputError = true
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedTextField(
                                            value = backupIntervalInput,
                                            onValueChange = { v ->
                                                backupIntervalInput = v.filter { it.isDigit() }
                                                backupIntervalInputError = false
                                            },
                                            modifier = Modifier.weight(1f),
                                            label = { Text("自定义间隔（分钟）") },
                                            singleLine = true,
                                            isError = backupIntervalInputError,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { confirmInterval() }
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            supportingText = {
                                                if (backupIntervalInputError) {
                                                    Text("请输入有效的分钟数（≥1）", color = MaterialTheme.colorScheme.error)
                                                } else {
                                                    val preset = BackupIntervalPreset.fromMinutes(backupIntervalMinutes)
                                                    if (preset != null) {
                                                        Text("当前：${preset.label}")
                                                    } else {
                                                        val hours = backupIntervalMinutes / 60.0f
                                                        val timeText = if (hours < 1f) "${backupIntervalMinutes}min" else "%.1fh".format(hours)
                                                        Text("当前：$backupIntervalMinutes 分钟（约 $timeText）")
                                                    }
                                                }
                                            }
                                        )
                                        Button(
                                            onClick = { confirmInterval() },
                                            modifier = Modifier.padding(top = 8.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("确认")
                                        }
                                    }

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                    // ── 自动备份范围 ────────────────────────────
                                    SubSectionLabel("自动备份范围")
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "手动备份不受此范围影响",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))

                                    BackupScope.values().forEach { scope ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = LocalIndication.current
                                                ) {
                                                    autoBackupScope = scope
                                                    BackupManager.setBackupScope(context, scope)
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = autoBackupScope == scope,
                                                onClick = {
                                                    autoBackupScope = scope
                                                    BackupManager.setBackupScope(context, scope)
                                                }
                                            )
                                            Text(
                                                scope.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (autoBackupScope == scope) FontWeight.SemiBold else FontWeight.Normal,
                                                modifier = Modifier.padding(start = 8.dp)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = autoBackupScope == BackupScope.SELECTED,
                                        enter = VdsMotion.fadeEnter + expandVertically(),
                                        exit = VdsMotion.fadeExit + shrinkVertically()
                                    ) {
                                        Column(modifier = Modifier.padding(top = 8.dp)) {
                                            val selectedCount = autoSelectedProjects.size
                                            val totalCount = availableProjects.size
                                            OutlinedButton(
                                                onClick = { showAutoProjectDialog = true },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    if (selectedCount == 0) "点击选择备份项目"
                                                    else "已选 $selectedCount / $totalCount 个项目"
                                                )
                                            }
                                            if (selectedCount == 0 && totalCount > 0) {
                                                Text(
                                                    "⚠ 未选择任何项目，将跳过自动备份",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(top = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            PreferenceDivider()
                            SettingsSwitchCard(
                                Icons.Default.AddBox,
                                "创建项目时备份",
                                "新项目创建完成后自动留档",
                                backupOnCreate,
                            ) {
                                backupOnCreate = it
                                BackupManager.setBackupOnCreateEnabled(context, it)
                            }
                            PreferenceDivider()
                            SettingsSwitchCard(
                                Icons.Default.Edit,
                                "重命名项目时备份",
                                "重命名前保留当前版本",
                                backupOnRename,
                            ) {
                                backupOnRename = it
                                BackupManager.setBackupOnRenameEnabled(context, it)
                            }
                        }
                    }

                    // ── 3. 备份格式 ───────────────────────────────────────────
                    LocalBackupGroupCard {
                        Column {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        "备份格式",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        "适用于自动备份和手动备份",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingContent = {
                                    GradientIconBox(
                                        icon = Icons.Default.Archive,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            )
                            BackupFormat.values().forEachIndexed { index, format ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = LocalIndication.current
                                        ) {
                                            backupFormat = format
                                            BackupManager.setBackupFormat(context, format)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = backupFormat == format,
                                        onClick = { backupFormat = format; BackupManager.setBackupFormat(context, format) }
                                    )
                                    Text(
                                        format.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (backupFormat == format) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                                if (index != BackupFormat.values().lastIndex)
                                    HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    // ── 4. 云端备份 ───────────────────────────────────────────
                    LocalBackupGroupCard {
                        ListItem(
                            headlineContent = { Text("云端备份中心", fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("配置 WebDAV 或 HTTPS、查看教程、选择项目并上传") },
                            leadingContent = { Icon(Icons.Default.CloudUpload, null, tint = MaterialTheme.colorScheme.primary) },
                            trailingContent = { Icon(Icons.Default.ChevronRight, null) },
                            modifier = Modifier.clickable(onClick = onOpenCloudBackup)
                        )
                    }

                    // ── 5. 手动立即备份 ───────────────────────────────────────
                    LocalBackupGroupCard {
                        ListItem(
                            headlineContent = {
                                Text(
                                    "手动备份",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            supportingContent = {
                                Text(
                                    if (availableProjects.isEmpty()) "暂无可备份项目"
                                    else "点击选择项目并立即执行备份",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingContent = {
                                GradientIconBox(
                                    icon = Icons.Default.Save,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            },
                            trailingContent = {
                                Button(
                                    onClick = { showManualBackupDialog = true },
                                    enabled = availableProjects.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("立即备份")
                                }
                            }
                        )
                    }

                    // ── 6. 上次备份时间 ───────────────────────────────────────
                    LocalBackupGroupCard {
                        ListItem(
                            headlineContent = {
                                Text(
                                    "上次备份时间",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            supportingContent = {
                                Text(
                                    lastBackupText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingContent = {
                                GradientIconBox(
                                    icon = Icons.Default.CalendarToday,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }
            }
            }

            // ── 备份路径（无论总开关，始终显示）─────────────────────────────
            LocalBackupGroupCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            GradientIconBox(
                                icon = Icons.Default.Folder,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconTint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(
                                    "备份路径",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    backupDirectory.ifBlank { "默认路径" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                        TextButton(
                            onClick = { editingBackupDir = !editingBackupDir },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(if (editingBackupDir) "收起" else "修改")
                        }
                    }

                    AnimatedVisibility(
                        visible = editingBackupDir,
                        enter = BackupExpandEnter,
                        exit = BackupExpandExit,
                    ) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = backupDirInput,
                                onValueChange = { backupDirInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("自定义备份目录路径") },
                                placeholder = { Text("/storage/emulated/0/...") },
                                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { backupDirLauncher.launch(null) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("浏览文件夹选择")
                                }
                                Button(
                                    onClick = {
                                        if (backupDirInput.isNotBlank()) {
                                            backupDirectory = backupDirInput
                                            BackupManager.setBackupDirectory(context, backupDirInput)
                                            editingBackupDir = false
                                            Toast.makeText(context, "备份目录已保存", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "路径不能为空", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("保存路径")
                                }
                            }
                        }
                    }
                }
            }
            LocalBackupGroupCard {
                PreferenceSlider(
                    title = "保留数量",
                    valueLabel = if (backupMaxCount == 0) "不限" else "$backupMaxCount 份",
                    value = backupMaxCount.toFloat(),
                    onValueChange = {
                        backupMaxCount = it.roundToInt()
                        BackupManager.setMaxBackupCount(context, backupMaxCount)
                    },
                    valueRange = 0f..50f,
                    steps = 49,
                    description = "超过数量后清理最早备份",
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            PreferenceGroupHeading("历史备份")
            LocalBackupGroupCard {
                PreferenceTemplate(
                    modifier = Modifier.clickable { refreshBackupEntries() },
                    title = { Text("刷新备份列表") },
                    description = { Text("${backupEntries.size} 份可用备份") },
                    startWidget = { Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                )
                if (backupEntries.isEmpty()) {
                    PreferenceDivider()
                    PreferenceTemplate(
                        title = { Text("暂无历史备份") },
                        description = { Text("完成首次备份后将在这里显示") },
                    )
                } else {
                    backupEntries.forEach { entry ->
                        PreferenceDivider()
                        PreferenceTemplate(
                            title = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            description = {
                                Text(
                                    "${formatBackupSize(entry.sizeBytes)} · ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(entry.lastModified))}"
                                )
                            },
                            endWidget = {
                                IconButton(onClick = { backupPendingDelete = entry }) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = "删除备份", tint = MaterialTheme.colorScheme.error)
                                }
                            },
                        )
                    }
                }
            }
            Spacer(
                Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            )
        }

            else -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
                label = "设置",
                onBack = onBack,
                scrollState = null,
                actions = {
                    IconButton(onClick = onResetRequest, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "恢复默认设置", modifier = Modifier.size(22.dp))
                    }
                }
            ) {
        LazyColumn(
            state = scrollState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Palette,
                    title = "主题",
                    description = "明暗、配色与字体",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_theme" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Tune,
                    title = "外观与交互",
                    description = "显示与操作反馈",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_appearance" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Code,
                    title = "编辑器",
                    description = "代码与编辑习惯",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_editor" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.FormatPaint,
                    title = "代码格式化",
                    description = "Prettier 状态与详细选项",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_prettier" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Extension,
                    title = "语言服务器 (LSP)",
                    description = "代码补全、诊断、跳转定义与格式化",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_lsp" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Code,
                    title = "编译环境",
                    description = "SDK、JDK 与构建工具",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenTerminalEnvironment
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Terminal,
                    title = "终端",
                    description = "偏好、RootFS、健康检查与环境维护",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenTerminalSettings
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.PowerSettingsNew,
                    title = "后台与保活",
                    description = "后台任务与系统权限",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenBackground
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Filled.Hub,
                    title = "MCP",
                    description = "项目服务与连接",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenMcp
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.BackupTable,
                    title = "本地备份",
                    description = "自动、手动与云端入口",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_backup" }
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Info,
                    title = "关于我们",
                    description = "应用信息和联系方式",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenAboutUs
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.PrivacyTip,
                    title = "隐私政策",
                    description = "隐私政策和数据处理",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenPrivacyPolicy
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.SystemUpdate,
                    title = "软件更新",
                    description = "检查应用更新",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenUpdate
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Help,
                    title = "问题解答",
                    description = "常见问题解答",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenTroubleshoot
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.Favorite,
                    title = "赞赏与致谢",
                    description = "支持开发者",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenDonate
                )
            }
            item {
                SettingsCategoryCard(
                    icon = Icons.Outlined.PlayArrow,
                    title = "广告支持",
                    description = "观看激励视频支持开发者",
                    iconContainerColor = Color.Transparent,
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { settingsRoute = "all_ad_support" }
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
    }
    }
}
}

@Composable
private fun AdSupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val scope = rememberCoroutineScope()
    val policy by AdsRuntime.policy.collectAsState()
    val globalSupport by AdsRuntime.globalSupport.collectAsState()
    var supportViews by remember { mutableIntStateOf(AdsRuntime.supportViews()) }
    var supportAmount by remember { mutableStateOf(AdsRuntime.supportAmount()) }
    var rewardFeedback by remember { mutableStateOf("") }
    var rewardSucceeded by remember { mutableStateOf(false) }
    var rewardRequesting by remember { mutableStateOf(false) }
    val available = policy.enabled && policy.rewardedEnabled && policy.rewardedId.isNotBlank() && activity != null

    LaunchedEffect(Unit) { AdsRuntime.refreshGlobalSupport() }

    com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(
        label = "广告支持",
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp).size(24.dp),
                        )
                    }
                    Text(
                        "观看广告支持开发者",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        if (available) "观看广告可增加 ${policy.virtualAmountPerReward} 虚拟支持。"
                        else "当前激励广告暂不可用，请稍后重试。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    )
                    Button(
                        onClick = {
                            val currentActivity = activity ?: return@Button
                            rewardRequesting = true
                            rewardFeedback = ""
                            scope.launch {
                                val accepted = AdsRuntime.requestRewarded(currentActivity) { result ->
                                    when (result) {
                                    is RewardedAdResult.Verified -> {
                                        supportViews = AdsRuntime.supportViews()
                                        supportAmount = AdsRuntime.supportAmount()
                                        rewardRequesting = false
                                        rewardSucceeded = true
                                        rewardFeedback = "感谢支持，本次已计入支持统计"
                                        Toast.makeText(context, rewardFeedback, Toast.LENGTH_SHORT).show()
                                    }
                                    is RewardedAdResult.Failed -> {
                                        rewardRequesting = false
                                        rewardSucceeded = false
                                        rewardFeedback = result.message
                                    }
                                    RewardedAdResult.ClosedWithoutReward -> {
                                        rewardRequesting = false
                                        rewardSucceeded = false
                                        rewardFeedback = "广告已关闭，未获得奖励"
                                    }
                                    }
                                }
                                if (!accepted) {
                                    rewardRequesting = false
                                    rewardSucceeded = false
                                    rewardFeedback = "广告请求失败，请稍后重试"
                                }
                            }
                        },
                        enabled = available && !rewardRequesting,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (rewardRequesting) "请求中..." else if (available) "开始观看" else "广告暂不可用", fontWeight = FontWeight.Bold)
                    }
                    if (rewardFeedback.isNotBlank()) {
                        Text(
                            rewardFeedback,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (rewardSucceeded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AdSupportMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Devices,
                    label = "本设备记录",
                    value = "$supportViews 次",
                    amount = "$supportAmount 支持",
                    accent = MaterialTheme.colorScheme.primary,
                )
                AdSupportMetricCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Groups,
                    label = "全体用户累计支持",
                    value = "${globalSupport.viewCount} 次",
                    amount = "${globalSupport.virtualAmount} 支持",
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }

            Surface(
                onClick = { AdsRuntime.refreshGlobalSupport() },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("服务端已连接", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            policy.developerDisplayName.ifBlank { "VisioDroid Studio 开发者" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Default.Refresh, contentDescription = "刷新全体支持统计", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AdSupportMetricCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    amount: String,
    accent: Color,
) {
    Surface(
        modifier = modifier.heightIn(min = 142.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            Text(amount, style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// 私有通用组件
// ══════════════════════════════════════════════════════════════════════════════

private data class SettingsDetailItem(
    val icon: ImageVector,
    val title: String,
    val description: String
)

@Composable
private fun VdsThemeCombinationCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun VdsThemePlainSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Column(content = content)
    }
}

@Composable
private fun LocalBackupOverviewCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun LocalBackupGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}

private fun formatBackupSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
    else -> "$bytes B"
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    description: String,
    iconContainerColor: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    PreferenceCategory(
        label = title,
        description = description,
        icon = icon,
        onNavigate = onClick,
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AboutSettingsDetailPage(
    onBack: () -> Unit,
    onOpenAboutUs: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenTroubleshoot: () -> Unit,
    onOpenDonate: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    BackHandler { onBack() }
    com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(label = "关于", onBack = onBack) {
        val entries = listOf(
            SettingsDetailItem(Icons.Outlined.Info, "关于我们", "查看应用信息与项目介绍") to onOpenAboutUs,
            SettingsDetailItem(Icons.Outlined.Lock, "隐私政策", "查看数据使用与权限说明") to onOpenPrivacyPolicy,
            SettingsDetailItem(Icons.Outlined.SystemUpdate, "检查更新", "获取当前版本与新版本信息") to onOpenUpdate,
            SettingsDetailItem(Icons.Outlined.Edit, "意见反馈", "提交反馈并跟踪处理状态") to onOpenFeedback,
            SettingsDetailItem(Icons.Outlined.Help, "排障工具", "查看日志、诊断常见构建问题") to onOpenTroubleshoot,
            SettingsDetailItem(Icons.Outlined.Favorite, "支持项目", "赞助、捐赠与支持入口") to onOpenDonate,
            SettingsDetailItem(Icons.Outlined.Layers, "重新引导", "重新打开新手引导流程") to onOpenOnboarding
        )
        PreferenceGroup(heading = "VisioDroid Studio") {
            entries.forEachIndexed { index, (item, action) ->
                PreferenceTemplate(
                    modifier = Modifier.clickable(onClick = action),
                    title = { Text(item.title) },
                    description = { Text(item.description) },
                    startWidget = { Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    endWidget = { Icon(Icons.Default.ChevronRight, contentDescription = null) }
                )
                if (index != entries.lastIndex) PreferenceDivider()
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BackgroundKeepAliveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE) }
    var backgroundBuildEnabled by remember { mutableStateOf(prefs.getBoolean("background_build_enabled", true)) }
    var backgroundInstallEnabled by remember { mutableStateOf(prefs.getBoolean("background_environment_install_enabled", true)) }
    var overlayKeepAliveEnabled by remember { mutableStateOf(KeepAliveHelper.isOverlayKeepAliveEnabled(context)) }
    var batteryAllowed by remember { mutableStateOf(KeepAliveHelper.isIgnoringBatteryOptimizations(context)) }
    var overlayAllowed by remember { mutableStateOf(KeepAliveHelper.canDrawOverlays(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val wasOverlayAllowed = overlayAllowed
                batteryAllowed = KeepAliveHelper.isIgnoringBatteryOptimizations(context)
                overlayAllowed = KeepAliveHelper.canDrawOverlays(context)
                if (!wasOverlayAllowed && overlayAllowed && overlayKeepAliveEnabled) {
                    KeepAliveHelper.startOverlayKeepAlive(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackgroundKeepAliveSettingsPage(
        backgroundBuildEnabled = backgroundBuildEnabled,
        backgroundInstallEnabled = backgroundInstallEnabled,
        batteryAllowed = batteryAllowed,
        overlayAllowed = overlayAllowed,
        overlayKeepAliveEnabled = overlayKeepAliveEnabled,
        onBack = onBack,
        onBackgroundBuildChange = {
            backgroundBuildEnabled = it
            SettingsRepository.edit(context) { putBoolean("background_build_enabled", it) }
        },
        onBackgroundInstallChange = {
            backgroundInstallEnabled = it
            SettingsRepository.edit(context) { putBoolean("background_environment_install_enabled", it) }
        },
        onOpenBattery = { KeepAliveHelper.openBatteryOptimizationSettings(context) },
        onOpenOverlay = { KeepAliveHelper.openOverlaySettings(context) },
        onOverlayKeepAliveChange = {
            overlayKeepAliveEnabled = if (overlayAllowed) it else false
            KeepAliveHelper.setOverlayKeepAliveEnabled(context, if (overlayAllowed) it else false)
            overlayAllowed = KeepAliveHelper.canDrawOverlays(context)
        }
    )
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun BackgroundKeepAliveSettingsPage(
    backgroundBuildEnabled: Boolean,
    backgroundInstallEnabled: Boolean,
    batteryAllowed: Boolean,
    overlayAllowed: Boolean,
    overlayKeepAliveEnabled: Boolean,
    onBack: () -> Unit,
    onBackgroundBuildChange: (Boolean) -> Unit,
    onBackgroundInstallChange: (Boolean) -> Unit,
    onOpenBattery: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOverlayKeepAliveChange: (Boolean) -> Unit
) {
    BackHandler { onBack() }
    com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(label = "后台与保活", onBack = onBack) {
            PreferenceGroup(heading = "后台任务") {
            SettingsSwitchCard(Icons.Default.Build, "后台构建", "离开构建页后继续打包", backgroundBuildEnabled, onCheckedChange = onBackgroundBuildChange)
            PreferenceDivider()
            SettingsSwitchCard(Icons.Default.Download, "后台安装环境", "离开环境页后继续下载依赖", backgroundInstallEnabled, onCheckedChange = onBackgroundInstallChange)
            }
            PreferenceGroup(heading = "系统权限与保活") {
            SettingsInfoCard(
                icon = Icons.Default.BatterySaver,
                title = if (batteryAllowed) "电池白名单已开启" else "电池白名单",
                description = "减少系统回收后台任务",
                onClick = onOpenBattery
            )
            PreferenceDivider()
            SettingsInfoCard(
                icon = Icons.Default.Layers,
                title = if (overlayAllowed) "悬浮窗权限已开启" else "悬浮窗权限",
                description = "小悬浮窗保活需要该权限",
                onClick = onOpenOverlay
            )
            PreferenceDivider()
            SettingsSwitchCard(
                Icons.Default.Layers,
                "小悬浮窗保活",
                if (overlayAllowed) "创建 2x2 透明悬浮窗降低后台中断概率" else "先授权悬浮窗权限",
                overlayKeepAliveEnabled && overlayAllowed,
                enabled = overlayAllowed,
                onCheckedChange = onOverlayKeepAliveChange
            )
            }
            Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionHeader(title: String) {
    PreferenceGroupHeading(title)
}

/**
 * 子分组小标签（用于卡片内部）。
 */
@Composable
private fun SubSectionLabel(title: String) {
    PreferenceGroupHeading(title)
}

/**
 * 分组之间的分隔线（带内边距，比 HorizontalDivider 更美观）。
 */
@Composable
private fun SectionDivider() {
    Spacer(Modifier.height(8.dp))
}

/**
 * 统一图标容器：带圆角、着色背景，圆角 12dp，尺寸 40dp（可传入 size）。
 */
@Composable
internal fun GradientIconBox(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    size: Int = 40
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size((size * 0.5).dp)
        )
    }
}

/**
 * Switch 开关设置卡片：选中时卡片背景渐变高亮。
 */
@Composable
private fun SettingsSwitchCard(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    iconContainerColor: Color? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    PreferenceTemplate(
        modifier = if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier,
        enabled = enabled,
        title = { Text(title) },
        description = { Text(description) },
        startWidget = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        endWidget = { ExpressiveSwitch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

/**
 * 点击跳转的信息/导航设置卡片，右侧带箭头图标。
 */
@Composable
private fun SettingsInfoCard(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    iconContainerColor: Color? = null,
    iconTint: Color? = null
) {
    PreferenceTemplate(
        modifier = Modifier.clickable(onClick = onClick),
        title = { Text(title) },
        description = { Text(description) },
        startWidget = { Icon(icon, contentDescription = null, tint = iconTint ?: MaterialTheme.colorScheme.primary) },
        endWidget = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
    )
}

/**
 * 单选组设置卡片，内嵌单选列表。
 */
@Composable
private fun <T> SettingsRadioCard(
    icon: ImageVector,
    title: String,
    description: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelected: (T) -> Unit
) {
    Column {
            PreferenceTemplate(
                title = { Text(title) },
                description = { Text(description) },
                startWidget = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 22.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
            )
            options.forEachIndexed { index, option ->
                val isSelected = selected == option
                val rowBg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                  else Color.Transparent,
                    animationSpec = tween(200),
                    label = "radioRowBg_$index"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current
                        ) { onSelected(option) }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = isSelected, onClick = { onSelected(option) })
                    Text(
                        label(option),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                if (index != options.lastIndex)
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 64.dp, end = 22.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                    )
            }
            Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun <T> ThemeChoiceSegment(
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelected: (T) -> Unit,
) {
    Surface(
        modifier = Modifier.padding(12.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(4.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { option ->
                val chosen = selected == option
                val optionShape = RoundedCornerShape(12.dp)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(optionShape)
                        .clickable { onSelected(option) },
                    shape = optionShape,
                    color = if (chosen) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label(option),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                            color = if (chosen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> ThemeFontSelector(
    icon: ImageVector,
    title: String,
    description: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelected: (T) -> Unit,
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        PreferenceTemplate(title = { Text(title) }, description = { Text(description) }, startWidget = { Icon(icon, null) })
        options.forEach { option ->
            val chosen = selected == option
            ListItem(
                headlineContent = { Text(label(option), fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal) },
                leadingContent = { RadioButton(chosen, onClick = { onSelected(option) }) },
                modifier = Modifier.clickable { onSelected(option) }.heightIn(min = 48.dp),
                colors = ListItemDefaults.colors(containerColor = if (chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
            )
        }
    }
}

/**
 * 滑块设置卡片：标题右侧显示当前值标签（pill）。
 */
@Composable
private fun SettingsSliderCard(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    PreferenceSlider(
        title = title,
        valueLabel = valueLabel,
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        steps = steps,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

// ══════════════════════════════════════════════════════════════════════════════
// 配色方案选择器 Section
// ══════════════════════════════════════════════════════════════════════════════

/**
 * 将 Hex 字符串（"RRGGBB" 或 "#RRGGBB"）解析为 Color，失败返回 null
 */
// 计算颜色感知亮度
private fun Color.perceivedLuminance(): Float {
    val r = red.coerceIn(0f, 1f)
    val g = green.coerceIn(0f, 1f)
    val b = blue.coerceIn(0f, 1f)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

private fun parseHexColor(hex: String): Color? {
    val clean = hex.trimStart('#').trim()
    if (clean.length != 6) return null
    return runCatching {
        // 正确用法：Color(Int) 接收 ARGB 32位整数
        val argbInt = ("FF$clean").toLong(16).toInt()
        Color(argbInt)
    }.getOrNull()
}

private fun hexToArgbLong(hex6: String): Long {
    // 返回可存入 SharedPreferences getLong/putLong 的值（带 FF alpha 前缀的 ARGB 32位，存为 Long）
    return runCatching {
        "FF${hex6.uppercase()}".toLong(16)
    }.getOrDefault(0L)
}

private fun argbLongToColor(argbLong: Long): Color {
    // 从 SharedPreferences 存储的 Long (ARGB) 还原为 Color
    // 正确：Color(Int)，不要用 Color(ULong) ！
    return Color(argbLong.toInt())
}

/**
 * 将 Color 转为 6位 Hex 字符串（不含 #）
 */
private fun Color.toHexString(): String {
    val r = (red   * 255).toInt().coerceIn(0, 255)
    val g = (green * 255).toInt().coerceIn(0, 255)
    val b = (blue  * 255).toInt().coerceIn(0, 255)
    return "%02X%02X%02X".format(r, g, b)
}

private val editorSchemeKeys = setOf(
    "one_dark_pro", "dracula", "github_dark", "monokai_pro", "tokyo_night", "catppuccin", "solarized"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSchemeSection(
    colorSchemeKey      : String,
    colorSchemeEnabled  : Boolean,
    customPrimaryLong   : Long,
    customSecondaryLong : Long,
    customTertiaryLong  : Long,
    isDark              : Boolean,
    savedCustomSchemes  : List<SavedCustomScheme>,
    onSchemeSelected    : (String) -> Unit,
    onEnableScheme      : () -> Unit,
    onDisableScheme     : () -> Unit,
    onCustomColorChange : (channel: Int, colorLong: Long) -> Unit,
    onResetCustomColors : () -> Unit,
    onSaveCustomScheme  : (label: String) -> Unit,
    onDeleteCustomScheme: (String) -> Unit,
) {
    val currentPreset = findColorScheme(colorSchemeKey)

    fun resolvedColor(customLong: Long, presetLight: Color, presetDark: Color): Color {
        if (customLong != 0L) return argbLongToColor(customLong)
        return if (isDark) presetDark else presetLight
    }

    val resolvedPrimary   = resolvedColor(customPrimaryLong,   currentPreset.lightPrimary,   currentPreset.darkPrimary)
    val resolvedSecondary = resolvedColor(customSecondaryLong, currentPreset.lightSecondary,  currentPreset.darkSecondary)
    val resolvedTertiary  = resolvedColor(customTertiaryLong,  currentPreset.lightTertiary,   currentPreset.darkTertiary)

    val hasCustom = customPrimaryLong != 0L || customSecondaryLong != 0L || customTertiaryLong != 0L

    // 缓存过滤后的方案列表，避免每次重组都重新 filter（性能优化）
    val editorSchemes  = remember { PresetColorSchemes.filter { it.key in editorSchemeKeys } }
    val generalSchemes = remember { PresetColorSchemes.filter { it.key !in editorSchemeKeys && it.key != "system_default" } }

    // 开关状态直接由父层持久化的 colorSchemeEnabled 决定，不再维护本地副本
    // （本地副本 enabled 与父层状态不同步，是之前状态混乱的根源）

    var showPicker    by remember { mutableStateOf(false) }
    var pickerChannel by remember { mutableIntStateOf(0) }
    var hexInput      by remember { mutableStateOf("") }
    var hexError      by remember { mutableStateOf(false) }

    // ── 新建自定义配色对话框 ──────────────────────────────────────────────────
    var showCreateDialog  by remember { mutableStateOf(false) }
    var createName        by remember { mutableStateOf("") }
    var createPrimaryHex  by remember { mutableStateOf("") }
    var createSecondaryHex by remember { mutableStateOf("") }
    var createTertiaryHex by remember { mutableStateOf("") }
    var createPickerChannel by remember { mutableIntStateOf(0) } // 0=主 1=次 2=第三
    var showCreatePicker  by remember { mutableStateOf(false) }

    // ── 删除确认对话框 ────────────────────────────────────────────────────────
    var pendingDeleteKey  by remember { mutableStateOf<String?>(null) }
    var pendingDeleteLabel by remember { mutableStateOf("") }

    // ── 调色盘弹窗 ────────────────────────────────────────────────────────────
    if (showPicker) {
        val channelLabel = when (pickerChannel) { 1 -> "次要色"; 2 -> "第三色"; else -> "主色" }
        val currentHex = when (pickerChannel) {
            1 -> if (customSecondaryLong != 0L) argbLongToColor(customSecondaryLong).toHexString() else resolvedSecondary.toHexString()
            2 -> if (customTertiaryLong  != 0L) argbLongToColor(customTertiaryLong).toHexString()  else resolvedTertiary.toHexString()
            else -> if (customPrimaryLong != 0L) argbLongToColor(customPrimaryLong).toHexString()   else resolvedPrimary.toHexString()
        }
        val previewColor = parseHexColor(hexInput) ?: parseHexColor(currentHex) ?: Color.Gray

        AlertDialog(
            onDismissRequest = { showPicker = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(previewColor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    )
                    Text("自定义$channelLabel", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Hex 输入框
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { v ->
                            hexInput = v.filter { it.isLetterOrDigit() }.take(6).uppercase()
                            hexError = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Hex 颜色值（6位）") },
                        placeholder = { Text(currentHex, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) },
                        prefix = {
                            Text(
                                "#",
                                fontWeight = FontWeight.Bold,
                                color = if (hexError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (hexInput.length == 6) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(previewColor)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                )
                            }
                        },
                        isError = hexError,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        supportingText = {
                            if (hexError) Text("请输入有效的6位十六进制颜色值", color = MaterialTheme.colorScheme.error)
                            else Text("留空并点击「应用」可清除自定义，回归预设")
                        }
                    )

                    // ── 色板：编辑器常用 ──
                    Text("编辑器常用色", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                    val editorColors = listOf(
                        "61AFEF","98C379","E5C07B","C678DD","56B6C2","E06C75","ABB2BF",
                        "7AA2F7","9ECE6A","E0AF68","BB9AF7","73DACA","F7768E","C0CAF5"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        editorColors.forEach { hex ->
                            val c = parseHexColor(hex) ?: Color.Gray
                            val sel = hexInput.uppercase() == hex
                            Box(
                                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                                    .background(c)
                                    .border(if (sel) 2.5.dp else 0.dp,
                                        if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        RoundedCornerShape(8.dp))
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current)
                                    { hexInput = hex; hexError = false }
                            )
                        }
                    }

                    // ── 色板：通用色 ──
                    Text("通用色", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                    val generalColors = listOf(
                        "F44336","E91E63","9C27B0","3F51B5","2196F3","03A9F4",
                        "00BCD4","009688","4CAF50","CDDC39","FFC107","FF5722"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        generalColors.forEach { hex ->
                            val c = parseHexColor(hex) ?: Color.Gray
                            val sel = hexInput.uppercase() == hex
                            Box(
                                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                                    .background(c)
                                    .border(if (sel) 2.5.dp else 0.dp,
                                        if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        RoundedCornerShape(8.dp))
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current)
                                    { hexInput = hex; hexError = false }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (hexInput.isBlank()) {
                            onCustomColorChange(pickerChannel, 0L)
                            showPicker = false
                        } else {
                            val parsed = parseHexColor(hexInput)
                            if (parsed != null) {
                                onCustomColorChange(pickerChannel, hexToArgbLong(hexInput))
                                showPicker = false
                            } else { hexError = true }
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            }
        )
    }

    // ── 删除确认弹窗 ──────────────────────────────────────────────────────────
    if (pendingDeleteKey != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text("删除配色方案", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确定要删除「${pendingDeleteLabel}」吗？此操作无法撤销。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteKey?.let { onDeleteCustomScheme(it) }
                        pendingDeleteKey = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteKey = null }) { Text("取消") }
            }
        )
    }

    // ── 新建自定义配色对话框 ──────────────────────────────────────────────────
    if (showCreateDialog) {
        // 内嵌调色盘（用于新建流程）
        if (showCreatePicker) {
            val channelLabel = when (createPickerChannel) { 1 -> "次要色"; 2 -> "第三色"; else -> "主色" }
            val currentCreateHex = when (createPickerChannel) {
                1 -> createSecondaryHex
                2 -> createTertiaryHex
                else -> createPrimaryHex
            }
            val previewColor = parseHexColor(currentCreateHex) ?: Color.Gray

            AlertDialog(
                onDismissRequest = { showCreatePicker = false },
                shape = RoundedCornerShape(20.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(previewColor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        )
                        Text("选择$channelLabel", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutlinedTextField(
                            value = currentCreateHex,
                            onValueChange = { v ->
                                val filtered = v.filter { it.isLetterOrDigit() }.take(6).uppercase()
                                when (createPickerChannel) {
                                    1 -> createSecondaryHex = filtered
                                    2 -> createTertiaryHex  = filtered
                                    else -> createPrimaryHex = filtered
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Hex 颜色值（6位）") },
                            prefix = { Text("#", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            trailingIcon = {
                                if (currentCreateHex.length == 6) {
                                    Box(
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(previewColor)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            supportingText = { Text("输入 6 位十六进制颜色值，或从下方选色板选取") }
                        )
                        Text("编辑器常用色", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        val editorColors = listOf(
                            "61AFEF","98C379","E5C07B","C678DD","56B6C2","E06C75","ABB2BF",
                            "7AA2F7","9ECE6A","E0AF68","BB9AF7","73DACA","F7768E","C0CAF5"
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            editorColors.forEach { hex ->
                                val c = parseHexColor(hex) ?: Color.Gray
                                val sel = currentCreateHex.uppercase() == hex
                                Box(
                                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                                        .background(c)
                                        .border(if (sel) 2.5.dp else 0.dp,
                                            if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            RoundedCornerShape(8.dp))
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current) {
                                            when (createPickerChannel) {
                                                1 -> createSecondaryHex = hex
                                                2 -> createTertiaryHex  = hex
                                                else -> createPrimaryHex = hex
                                            }
                                        }
                                )
                            }
                        }
                        Text("通用色", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        val generalColors = listOf(
                            "F44336","E91E63","9C27B0","3F51B5","2196F3","03A9F4",
                            "00BCD4","009688","4CAF50","CDDC39","FFC107","FF5722"
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            generalColors.forEach { hex ->
                                val c = parseHexColor(hex) ?: Color.Gray
                                val sel = currentCreateHex.uppercase() == hex
                                Box(
                                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                                        .background(c)
                                        .border(if (sel) 2.5.dp else 0.dp,
                                            if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            RoundedCornerShape(8.dp))
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current) {
                                            when (createPickerChannel) {
                                                1 -> createSecondaryHex = hex
                                                2 -> createTertiaryHex  = hex
                                                else -> createPrimaryHex = hex
                                            }
                                        }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { showCreatePicker = false }, shape = RoundedCornerShape(10.dp)) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePicker = false }) { Text("取消") }
                }
            )
        } else {
            // 主创建对话框
            val pColor = parseHexColor(createPrimaryHex)   ?: MaterialTheme.colorScheme.primary
            val sColor = parseHexColor(createSecondaryHex) ?: MaterialTheme.colorScheme.secondary
            val tColor = parseHexColor(createTertiaryHex)  ?: MaterialTheme.colorScheme.tertiary
            val canSave = createPrimaryHex.length == 6 && createSecondaryHex.length == 6 && createTertiaryHex.length == 6

            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                shape = RoundedCornerShape(20.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.ColorLens, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("创建自定义配色", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // 名称输入
                        OutlinedTextField(
                            value = createName,
                            onValueChange = { createName = it.take(20) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("配色名称") },
                            placeholder = { Text("例如：我的夜间配色") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            supportingText = { Text("留空将自动命名") }
                        )
                        // 三色选择
                        Text("选择三个颜色", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            data class CreateCh(val name: String, val hex: String, val ch: Int, val color: Color)
                            listOf(
                                CreateCh("主色",  createPrimaryHex,   0, pColor),
                                CreateCh("次色",  createSecondaryHex, 1, sColor),
                                CreateCh("第三色", createTertiaryHex,  2, tColor),
                            ).forEach { ch ->
                                val filled = ch.hex.length == 6
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth().height(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ch.color)
                                            .border(
                                                width = if (filled) 2.dp else 1.5.dp,
                                                color = if (filled) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current) {
                                                createPickerChannel = ch.ch
                                                showCreatePicker = true
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (filled) Icons.Default.Check else Icons.Default.Edit,
                                            null, Modifier.size(15.dp),
                                            tint = if (ch.color.perceivedLuminance() > 0.45f) Color(0xFF1A1A1A) else Color.White
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        ch.name + if (filled) " ✦" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (filled) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = TextAlign.Center
                                    )
                                    if (filled) {
                                        Text(
                                            "#${ch.hex}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                        if (!canSave) {
                            Text(
                                "请为主色、次色和第三色各选择一种颜色",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (canSave) {
                                // 把三色写入临时 custom 状态，然后保存
                                onCustomColorChange(0, hexToArgbLong(createPrimaryHex))
                                onCustomColorChange(1, hexToArgbLong(createSecondaryHex))
                                onCustomColorChange(2, hexToArgbLong(createTertiaryHex))
                                onSaveCustomScheme(createName)
                                // 重置对话框状态
                                createName         = ""
                                createPrimaryHex   = ""
                                createSecondaryHex = ""
                                createTertiaryHex  = ""
                                showCreateDialog   = false
                            }
                        },
                        enabled = canSave,
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("保存") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        createName = ""; createPrimaryHex = ""; createSecondaryHex = ""; createTertiaryHex = ""
                        showCreateDialog = false
                    }) { Text("取消") }
                }
            )
        }
    }

    // ── 主卡片 ────────────────────────────────────────────────────────────────
    Column(modifier = Modifier.fillMaxWidth()) {
            // ── 标题行 + 开关 ──────────────────────────────────────────────
            ListItem(
                headlineContent = {
                    Text("配色方案", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                },
                supportingContent = {
                    if (colorSchemeEnabled) {
                        // 三色进度条
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 5.dp)) {
                            listOf(resolvedPrimary, resolvedSecondary, resolvedTertiary).forEach { c ->
                                Box(
                                    modifier = Modifier.height(3.dp).weight(1f)
                                        .clip(RoundedCornerShape(2.dp)).background(c)
                                )
                            }
                        }
                    } else {
                        Text("系统默认", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                },
                leadingContent = {
                    GradientIconBox(
                        icon = Icons.Default.Palette,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingContent = {
                    com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                        checked = colorSchemeEnabled,
                        onCheckedChange = null,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current
                ) {
                    if (!colorSchemeEnabled) onEnableScheme() else onDisableScheme()
                }
            )

            // ── 展开内容（开关打开才显示）────────────────────────────────
            AnimatedVisibility(
                visible = colorSchemeEnabled,
                enter = VdsMotion.fadeEnter + expandVertically(),
                exit  = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {

                        // ── 分组：编辑器专属 ──────────────────────────────
                        SchemeGroupLabel("💻", "代码编辑器配色")
                        SchemeSwatchGrid(
                            schemes = editorSchemes,
                            currentKey = colorSchemeKey,
                            hasCustom = hasCustom,
                            isDark = isDark,
                            onSelect = { key -> onSchemeSelected(key); onResetCustomColors() }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                        // ── 分组：通用配色 ────────────────────────────────
                        SchemeGroupLabel("🎨", "通用配色")
                        SchemeSwatchGrid(
                            schemes = generalSchemes,
                            currentKey = colorSchemeKey,
                            hasCustom = hasCustom,
                            isDark = isDark,
                            onSelect = { key -> onSchemeSelected(key); onResetCustomColors() }
                        )

                        // ── 分组：我的自定义配色 ──────────────────────────
                        if (savedCustomSchemes.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                            SchemeGroupLabel("⭐", "我的配色")
                            SavedCustomSchemeGrid(
                                schemes = savedCustomSchemes,
                                currentKey = colorSchemeKey,
                                hasCustom = hasCustom,
                                isDark = isDark,
                                onSelect = { scheme ->
                                    onSchemeSelected(scheme.key)
                                    // 恢复这套自定义配色的三个颜色
                                    onCustomColorChange(0, scheme.primaryLong)
                                    onCustomColorChange(1, scheme.secondaryLong)
                                    onCustomColorChange(2, scheme.tertiaryLong)
                                },
                                onDelete = { key ->
                                    val scheme = savedCustomSchemes.find { it.key == key }
                                    pendingDeleteKey   = key
                                    pendingDeleteLabel = scheme?.label ?: key
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                        // ── 创建自定义配色 按钮 ───────────────────────────────
                        OutlinedButton(
                            onClick = {
                                createName         = ""
                                createPrimaryHex   = ""
                                createSecondaryHex = ""
                                createTertiaryHex  = ""
                                showCreateDialog   = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.ColorLens, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("创建自定义配色", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun SchemeGroupLabel(emoji: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(emoji, style = MaterialTheme.typography.labelSmall)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchemeSwatchGrid(
    schemes    : List<AppColorScheme>,
    currentKey : String,
    hasCustom  : Boolean,
    isDark     : Boolean,
    onSelect   : (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
        schemes.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { scheme ->
            val selected = currentKey == scheme.key && !hasCustom
            val p = if (isDark) scheme.darkPrimary   else scheme.lightPrimary
            val s = if (isDark) scheme.darkSecondary else scheme.lightSecondary
            val t = if (isDark) scheme.darkTertiary  else scheme.lightTertiary

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                    )
                    .border(
                        width = if (selected) 2.dp else 0.7.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = LocalIndication.current)
                    { onSelect(scheme.key) }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                // 三色块
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(p, s, t).forEach { c ->
                        Box(Modifier.width(14.dp).height(18.dp).clip(RoundedCornerShape(3.dp)).background(c))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    scheme.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════════
// 用户自定义配色 数据结构 & 持久化
// ══════════════════════════════════════════════════════════════════════════════

/**
 * 用户保存的一套自定义配色（三色 ARGB Long + 唯一 key + 显示名）
 */
@Composable
private fun SettingsSearchDialog(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (SettingEntry) -> Unit,
) {
    val results = remember(query) {
        // Do not show unrelated settings before the user has entered a query.
        // This keeps the dialog focused and makes every result intentional.
        if (query.isBlank()) emptyList() else SettingSearchIndex.search(query)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("搜索设置") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("输入功能或关键词") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
                Spacer(Modifier.height(10.dp))
                if (results.isEmpty()) {
                    Text(
                        "没有找到相关设置",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(results, key = { it.id }) { entry ->
                            ListItem(
                                headlineContent = { Text(entry.title) },
                                supportingContent = { Text("${entry.category} · ${entry.description}") },
                                trailingContent = {
                                    Icon(Icons.Default.ChevronRight, contentDescription = "打开")
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { onSelect(entry) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

data class SavedCustomScheme(
    val key          : String,   // "custom_<timestamp>"
    val label        : String,   // 显示名，自动生成
    val primaryLong  : Long,
    val secondaryLong: Long,
    val tertiaryLong : Long,
)

/** 从 SharedPreferences 读取所有已保存的自定义配色 */
fun loadSavedCustomSchemes(prefs: android.content.SharedPreferences): List<SavedCustomScheme> {
    val keys = prefs.getStringSet("saved_custom_scheme_keys", emptySet()) ?: emptySet()
    return keys.mapNotNull { k ->
        val p = prefs.getLong("${k}_p", 0L)
        val s = prefs.getLong("${k}_s", 0L)
        val t = prefs.getLong("${k}_t", 0L)
        val label = prefs.getString("${k}_label", null) ?: return@mapNotNull null
        if (p == 0L && s == 0L && t == 0L) return@mapNotNull null
        SavedCustomScheme(k, label, p, s, t)
    }.sortedBy { it.key }
}

/** 保存一套自定义配色 */
fun saveCustomScheme(
    prefs    : android.content.SharedPreferences,
    primary  : Long,
    secondary: Long,
    tertiary : Long,
    customLabel: String? = null,
): SavedCustomScheme {
    val key = "custom_${System.currentTimeMillis()}"
    val existingCount = (prefs.getStringSet("saved_custom_scheme_keys", emptySet()) ?: emptySet()).size
    val label = if (!customLabel.isNullOrBlank()) customLabel.trim() else "自定义 ${existingCount + 1}"
    val allKeys = (prefs.getStringSet("saved_custom_scheme_keys", emptySet()) ?: emptySet()) + key
    SettingsRepository.edit(prefs) {
        putStringSet("saved_custom_scheme_keys", allKeys)
        putLong("${key}_p", primary)
        putLong("${key}_s", secondary)
        putLong("${key}_t", tertiary)
        putString("${key}_label", label)
    }
    return SavedCustomScheme(key, label, primary, secondary, tertiary)
}

/** 删除一套自定义配色 */
fun deleteCustomScheme(prefs: android.content.SharedPreferences, key: String) {
    val allKeys = (prefs.getStringSet("saved_custom_scheme_keys", emptySet()) ?: emptySet()) - key
    SettingsRepository.edit(prefs) {
        putStringSet("saved_custom_scheme_keys", allKeys)
        remove("${key}_p")
        remove("${key}_s")
        remove("${key}_t")
        remove("${key}_label")
    }
}

// ── 我的配色 FlowGrid（带删除按钮）────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedCustomSchemeGrid(
    schemes   : List<SavedCustomScheme>,
    currentKey: String,
    hasCustom : Boolean,
    isDark    : Boolean,
    onSelect  : (SavedCustomScheme) -> Unit,
    onDelete  : (String) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement   = Arrangement.spacedBy(7.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        schemes.forEach { scheme ->
            val selected = currentKey == scheme.key
            val p = argbLongToColor(scheme.primaryLong)
            val s = argbLongToColor(scheme.secondaryLong)
            val t = argbLongToColor(scheme.tertiaryLong)

            Box {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                        )
                        .border(
                            width = if (selected) 2.dp else 0.7.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current
                        ) { onSelect(scheme) }
                        .padding(horizontal = 9.dp, vertical = 7.dp)
                        .padding(top = 4.dp) // 为右上角删除按钮留空
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(p, s, t).forEach { c ->
                            Box(Modifier.width(14.dp).height(18.dp).clip(RoundedCornerShape(3.dp)).background(c))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        scheme.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                // 右上角删除按钮
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current
                        ) { onDelete(scheme.key) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "×",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
