package com.zfsn.visiodroidstudio.ui.editor.plugin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import kotlinx.coroutines.launch

// ─── 开发文档数据 ─────────────────────────────────────────────────────────────

private data class ApiEntry(
    val name: String,
    val desc: String,
    val params: List<Pair<String, String>>,   // 参数名 → 说明
    val example: String
)

private val apiEntries = listOf(
    ApiEntry(
        name = "PluginAPI.registerContribution(spec)",
        desc = "向宿主声明标准编辑器操作。宿主根据位置、图标、颜色语义和上下文条件统一渲染 Material 3 组件，并按 order 从小到大排序。",
        params = listOf(
            "id" to "String — 同一插件内唯一标识",
            "placement" to "String — toolbar | overflow_menu | file_context | status_bar | sidebar | tab_action | console_action",
            "title" to "String — 显示文字或图标的无障碍说明",
            "icon" to "String? — 受支持的 Material Icon 名称，未知名称使用统一扩展图标",
            "color" to "String? — 颜色语义：primary | secondary | tertiary | error | neutral",
            "order" to "Int? — 同一位置内的升序排列值，默认 0",
            "visibleWhen" to "String? — 可见条件，支持上下文标志、!、& 和 |",
            "enabledWhen" to "String? — 启用条件，语法与 visibleWhen 相同",
            "onClick" to "String — 点击时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerContribution({
  id: "format_current",
  placement: "toolbar",
  title: "格式化当前文件",
  icon: "auto_fix_high",
  color: "primary",
  order: 20,
  visibleWhen: "file_open & editable",
  enabledWhen: "editable",
  onClick: "formatCurrentFile"
});

function formatCurrentFile() {
  PluginAPI.showToast("开始格式化");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerTopBarAction(spec)",
        desc = "在编辑器顶部工具栏右侧注入一个图标按钮，适合放高频快捷操作（如运行、格式化、搜索）。每个插件最多建议注入 2 个，避免挤占顶栏空间。",
        params = listOf(
            "id" to "String — 按钮唯一标识，同一插件内不可重复",
            "title" to "String — 按钮悬浮提示文字（无障碍描述）",
            "icon" to "String? — Material Icon 名称（小写下划线，如 \"play_arrow\"）；留空则显示文字",
            "onClick" to "String — 点击时调用的 JS 函数名，函数需在同文件中定义",
            "enabled" to "Boolean? — 默认 true；设为 false 则按钮置灰不可点击"
        ),
        example = """
PluginAPI.registerTopBarAction({
  id: "run_fmt",
  title: "格式化代码",
  icon: "auto_fix_high",
  onClick: "onFormatClick",
  enabled: true
});

function onFormatClick() {
  PluginAPI.showToast("格式化完成");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerOverflowMenuItem(spec)",
        desc = "在顶部工具栏右上角三点菜单（overflow menu）中追加一个菜单项。适合放低频操作，如「关于」「设置」「帮助」等。",
        params = listOf(
            "id" to "String — 菜单项唯一标识",
            "title" to "String — 菜单项显示文字",
            "icon" to "String? — 可选，Material Icon 名称",
            "onClick" to "String — 点击时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerOverflowMenuItem({
  id: "about_plugin",
  title: "关于此插件",
  icon: "info",
  onClick: "onAboutClick"
});

function onAboutClick() {
  PluginAPI.showToast("版本 1.0.0 · 作者 zfsn");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerEditorBanner(spec)",
        desc = "在编辑器内容区顶部插入一条横幅卡片，适合展示持久性提示（如「未保存」「有错误」「新版本可用」），可带一个行动按钮。",
        params = listOf(
            "id" to "String — 横幅唯一标识",
            "title" to "String — 横幅主标题",
            "subtitle" to "String? — 副标题/详细说明，可选",
            "icon" to "String? — 左侧图标，Material Icon 名称",
            "actionLabel" to "String? — 行动按钮文字；不传则无按钮",
            "onClick" to "String? — 点击行动按钮调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerEditorBanner({
  id: "lint_warning",
  title: "发现 3 处语法警告",
  subtitle: "点击查看详情并一键修复",
  icon: "warning",
  actionLabel: "查看",
  onClick: "onLintClick"
});

function onLintClick() {
  PluginAPI.showToast("正在跳转到第一处警告…");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerUiSlot(spec)",
        desc = "向编辑器界面的指定锚点（anchor）注入一个卡片式 UI 组件，是最灵活的注入方式。不同 anchor 决定组件出现的位置，priority 决定多插件时的显示顺序（数字越大越靠前）。",
        params = listOf(
            "id" to "String — 插槽唯一标识",
            "anchor" to "String — 注入位置，见下方「支持的锚点」表格",
            "kind" to "String? — 卡片样式：\"card\"（默认带边框卡片）| \"chip\"（内联小标签）| \"banner\"（全宽横幅）",
            "title" to "String — 卡片标题",
            "subtitle" to "String? — 卡片副标题",
            "icon" to "String? — 卡片左侧图标",
            "actionLabel" to "String? — 行动按钮文字",
            "onClick" to "String? — 点击时调用的 JS 函数名",
            "priority" to "Int? — 排序优先级，默认 0，数字越大越靠前"
        ),
        example = """
// 在标签栏下方注入一个提示卡片
PluginAPI.registerUiSlot({
  id: "git_status",
  anchor: "editor.tabs.after",
  kind: "card",
  title: "Git: main 分支",
  subtitle: "2 个文件已修改，尚未提交",
  icon: "source",
  actionLabel: "提交",
  onClick: "onGitCommit",
  priority: 5
});

function onGitCommit() {
  PluginAPI.showToast("打开 Git 提交面板");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerStatusBarItem(spec)",
        desc = "在编辑器底部状态栏（信息条）中追加一个状态指示项，适合展示轻量实时信息，如行号、字符数、网络状态、脚本运行状态等。",
        params = listOf(
            "id" to "String — 状态项唯一标识",
            "label" to "String — 状态文字，建议简短（6 字以内）",
            "icon" to "String? — 状态图标，Material Icon 名称",
            "onClick" to "String? — 点击状态项时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerStatusBarItem({
  id: "word_count",
  label: "共 128 字",
  icon: "text_fields",
  onClick: "onWordCountClick"
});

function onWordCountClick() {
  PluginAPI.showToast("字数统计详情");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerFabAction(spec)",
        desc = "在编辑器右下角浮动按钮区（FAB Row）追加一个操作按钮，适合放「运行」「构建」「截图」等主要动作。多个插件各自追加，不会相互覆盖。",
        params = listOf(
            "id" to "String — FAB 按钮唯一标识",
            "title" to "String — 按钮文字（展开时显示）",
            "icon" to "String? — 按钮图标，Material Icon 名称",
            "onClick" to "String? — 点击时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerFabAction({
  id: "build_apk",
  title: "构建 APK",
  icon: "build",
  onClick: "onBuildClick"
});

function onBuildClick() {
  PluginAPI.showToast("开始构建…");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerCommand(spec)",
        desc = "注册一条可从命令面板（Command Palette）搜索并执行的命令。适合为功能建立快捷入口，用户可通过搜索关键词找到并触发。",
        params = listOf(
            "id" to "String — 命令唯一标识",
            "title" to "String — 命令显示名称，支持中文，建议动词开头（如「格式化当前文件」）",
            "icon" to "String? — 命令图标",
            "onClick" to "String? — 执行命令时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerCommand({
  id: "fmt_current",
  title: "格式化当前文件",
  icon: "auto_fix_high",
  onClick: "onFmtCurrent"
});

function onFmtCurrent() {
  PluginAPI.showToast("文件格式化完成");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerBreadcrumbBadge(spec)",
        desc = "在编辑器面包屑（路径导航栏）下方追加一个颜色标签，适合显示当前文件状态（如「有改动」「只读」「有错误」）。",
        params = listOf(
            "id" to "String — 徽章唯一标识",
            "text" to "String — 徽章文字，建议 4 字以内",
            "color" to "String? — 颜色语义：\"primary\"（蓝）| \"error\"（红）| \"warning\"（橙），不填则默认灰色",
            "onClick" to "String? — 点击徽章时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerBreadcrumbBadge({
  id: "file_status",
  text: "已修改",
  color: "warning",
  onClick: "onBadgeClick"
});

function onBadgeClick() {
  PluginAPI.showToast("文件有未保存的更改");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerSymbolKey(spec)",
        desc = "在编辑器底部符号键盘（Symbol Panel）中追加自定义符号按钮，适合为特定语言追加常用符号（如 λ、→、≤ 等）。",
        params = listOf(
            "id" to "String — 符号键唯一标识",
            "symbol" to "String — 实际插入到编辑器的字符",
            "label" to "String? — 按钮上显示的文字；留空则显示 symbol 本身"
        ),
        example = """
PluginAPI.registerSymbolKey({
  id: "sym_arrow",
  symbol: "=>",
  label: "=>"
});

PluginAPI.registerSymbolKey({
  id: "sym_lambda",
  symbol: "λ",
  label: "λ"
});""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.registerSidebar(spec)",
        desc = "注册一个侧边栏面板入口，点击后可打开右侧抽屉（目前宿主支持 position: \"right\"）。适合放工具面板、大纲视图、文档搜索等复杂功能。",
        params = listOf(
            "id" to "String — 侧边栏唯一标识",
            "title" to "String — 侧边栏标题",
            "subtitle" to "String? — 副标题，可选",
            "position" to "String? — 固定传 \"right\"（当前版本仅支持右侧）",
            "onClick" to "String? — 侧边栏打开时调用的 JS 函数名"
        ),
        example = """
PluginAPI.registerSidebar({
  id: "outline_panel",
  title: "大纲视图",
  subtitle: "展示当前文件结构",
  position: "right",
  onClick: "onSidebarOpen"
});

function onSidebarOpen() {
  PluginAPI.showToast("大纲面板已打开");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.showToast(message)",
        desc = "显示一条短暂的系统 Toast 提示，用于向用户反馈操作结果。这是插件唯一的主动通知方式，请避免频繁调用以免打扰用户。",
        params = listOf(
            "message" to "String — 提示文字，建议 15 字以内"
        ),
        example = """
function onRunClick() {
  // 执行逻辑…
  PluginAPI.showToast("运行成功 ✓");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.projectPath（属性）",
        desc = "获取当前打开项目的根目录绝对路径（字符串）。⚠ 在 Rhino JS 中，Kotlin 无参方法会被自动映射为属性，请使用 PluginAPI.projectPath 而非 PluginAPI.getProjectPath()，后者会报'找不到函数'错误。仅供路径拼接使用，插件沙箱内不能直接调用 Android File API。",
        params = emptyList(),
        example = """
// ✅ 正确写法（Rhino 属性访问）
var projectRoot = PluginAPI.projectPath;
// 例如返回："/storage/emulated/0/VisioDroidStudio/MyProject"
PluginAPI.showToast("项目路径：" + projectRoot);

// ❌ 错误写法（会报 TypeError）
// var projectRoot = PluginAPI.getProjectPath();""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.pluginId / pluginName（属性）",
        desc = "分别返回当前插件的 id（plugin.json 中定义的唯一标识）和 name（展示名称）。⚠ 在 Rhino JS 中，Kotlin 无参方法会被自动映射为属性，请使用 PluginAPI.pluginId 和 PluginAPI.pluginName 而非带括号的函数调用形式，否则会报 TypeError。",
        params = emptyList(),
        example = """
// ✅ 正确写法（Rhino 属性访问）
var id   = PluginAPI.pluginId;    // "my-plugin"
var name = PluginAPI.pluginName;  // "My Plugin"
PluginAPI.showToast(name + " 已初始化");

// ❌ 错误写法（会报 TypeError: Cannot find function）
// var id = PluginAPI.getPluginId();
// var name = PluginAPI.getPluginName();""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.getCurrentFileText() / setCurrentFileText(text)",
        desc = "读取或整体替换当前编辑器里的文本。适合格式化、清理、批量转换类插件；替换会保留文件的撤销栈。",
        params = listOf(
            "text" to "String — 新的完整文本"
        ),
        example = """
var text = PluginAPI.getCurrentFileText();
if (text) {
  PluginAPI.setCurrentFileText(text.replace(/[ \t]+$/gm, ""));
  PluginAPI.showToast("已清理行尾空格");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.getSelectionText() / replaceSelection(text)",
        desc = "读取当前选中的文字，或把选中区域替换为新内容。没有选中内容时会在光标处插入。",
        params = listOf(
            "text" to "String — 替换后的文字"
        ),
        example = """
var selected = PluginAPI.getSelectionText();
if (selected) {
  PluginAPI.replaceSelection(selected.toUpperCase());
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.readFile(path) / writeFile(path, content)",
        desc = "读写项目内的文件，路径相对于项目根目录。只能访问项目目录内的内容，越界路径会被拒绝。",
        params = listOf(
            "path" to "String — 项目内相对路径，如 \"src/index.html\"",
            "content" to "String — 写入内容（仅 writeFile）"
        ),
        example = """
var html = PluginAPI.readFile("index.html");
if (html) {
  PluginAPI.writeFile(".plugins/reports/size.txt", "长度：" + html.length);
  PluginAPI.showToast("已生成报告");
}""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.listFiles(path) / deleteFile(path)",
        desc = "列出目录内容（返回 JSON 数组字符串，每项含 name、path、isDirectory、size），或删除项目内的单个文件。",
        params = listOf(
            "path" to "String — 项目内相对目录，根目录传 \"\""
        ),
        example = """
var entries = JSON.parse(PluginAPI.listFiles(""));
var files = 0;
for (var i = 0; i < entries.length; i++) {
  if (!entries[i].isDirectory) files++;
}
PluginAPI.showToast("根目录有 " + files + " 个文件");""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.getSavedData(key, default) / saveData(key, value)",
        desc = "按插件隔离的持久化键值存储，重启应用后仍然保留，适合保存用户设置或统计计数。",
        params = listOf(
            "key" to "String — 键名",
            "default" to "String — 读取不到时的默认值",
            "value" to "String — 要保存的值"
        ),
        example = """
var count = parseInt(PluginAPI.getSavedData("runCount", "0"), 10);
PluginAPI.saveData("runCount", String(count + 1));
PluginAPI.showToast("已运行 " + (count + 1) + " 次");""".trimIndent()
    ),
    ApiEntry(
        name = "PluginAPI.readClipboard() / writeClipboard(text)",
        desc = "读取或写入系统剪贴板，适合做颜色转换、编码转换、代码片段复制等工具。",
        params = listOf(
            "text" to "String — 写入剪贴板的文字"
        ),
        example = """
var text = PluginAPI.readClipboard();
PluginAPI.writeClipboard(text.split("").reverse().join(""));
PluginAPI.showToast("已反转并复制");""".trimIndent()
    )
)

// 支持的锚点表
private data class AnchorEntry(val anchor: String, val position: String, val tip: String)

private val anchorTable = listOf(
    AnchorEntry("editor.header",       "编辑器内容区顶部",  "适合放全局提示横幅、任务进度条"),
    AnchorEntry("editor.tabs.after",   "标签栏正下方",      "适合放分组信息、标签提示、快捷开关"),
    AnchorEntry("editor.footer",       "编辑器内容区底部",  "适合放汇总信息、构建日志入口"),
    AnchorEntry("editor.status.after", "状态栏后",          "适合放行内状态说明，如 encoding、换行符"),
    AnchorEntry("drawer.top",          "左侧文件树顶部",    "适合放文件搜索框、项目筛选条件"),
    AnchorEntry("drawer.bottom",       "左侧文件树底部",    "适合放存储用量、快捷创建按钮")
)

// plugin.json 示例
private val sampleManifest = """
{
  "id": "my-plugin",
  "name": "My Plugin",
  "version": "1.0.0",
  "author": "your-name",
  "description": "一句话描述你的插件功能",
  "main": "main.js",
  "permissions": ["toast"]
}
""".trimIndent()

// 目录结构示例
private val sampleTree = """
.project/
  .plugins/
    my-plugin/
      plugin.json   ← 插件元数据（必须）
      main.js       ← 入口脚本（必须）
    another-plugin/
      plugin.json
      main.js
""".trimIndent()

// 完整 main.js 示例
private val sampleMainJs = """
// ─── 基础信息 ──────────────────────────────────────────────
var PLUGIN_ID = PluginAPI.pluginId;   // ⚠ Rhino 中用属性访问，不能加括号

// ─── 顶部工具栏 ────────────────────────────────────────────
PluginAPI.registerTopBarAction({
  id: "hello", title: "打个招呼",
  icon: "waving_hand", onClick: "onHello"
});

// ─── 右上角三点菜单 ────────────────────────────────────────
PluginAPI.registerOverflowMenuItem({
  id: "about", title: "关于插件",
  icon: "info", onClick: "onAbout"
});

// ─── 编辑器横幅 ────────────────────────────────────────────
PluginAPI.registerEditorBanner({
  id: "welcome",
  title: "插件已加载",
  subtitle: "点击右侧按钮体验效果",
  icon: "extension",
  actionLabel: "试一试",
  onClick: "onBannerClick"
});

// ─── UI 插槽（标签栏下方）────────────────────────────────
PluginAPI.registerUiSlot({
  id: "tip_card",
  anchor: "editor.tabs.after",
  kind: "card",
  title: "这是一个 UI 插槽",
  subtitle: "anchor = editor.tabs.after",
  icon: "widgets",
  actionLabel: "触发",
  onClick: "onSlotClick",
  priority: 10
});

// ─── 状态栏 ───────────────────────────────────────────────
PluginAPI.registerStatusBarItem({
  id: "status", label: "插件在线",
  icon: "circle", onClick: "onStatusClick"
});

// ─── FAB ─────────────────────────────────────────────────
PluginAPI.registerFabAction({
  id: "fab_run", title: "示例操作",
  icon: "play_arrow", onClick: "onFabClick"
});

// ─── 命令面板 ─────────────────────────────────────────────
PluginAPI.registerCommand({
  id: "say_hello", title: "插件：打个招呼",
  icon: "waving_hand", onClick: "onHello"
});

// ─── 符号键盘 ─────────────────────────────────────────────
PluginAPI.registerSymbolKey({ id: "sym_arrow", symbol: "=>", label: "=>" });

// ─── 面包屑徽章 ───────────────────────────────────────────
PluginAPI.registerBreadcrumbBadge({
  id: "badge_demo", text: "示例", color: "primary",
  onClick: "onBadgeClick"
});

// ─── 通知、上下文动作与快捷任务 ─────────────────────────────
PluginAPI.registerEditorNotice({
  id: "notice_demo", title: "检查完成",
  message: "当前文件可以继续编辑", level: "info",
  onClick: "onNoticeClick"
});
PluginAPI.registerContextAction({
  id: "context_format", title: "格式化当前内容",
  icon: "format", onClick: "onContextAction"
});
PluginAPI.registerQuickTask({
  id: "task_check", title: "运行项目检查",
  description: "执行插件提供的快速检查", icon: "play_arrow",
  onClick: "onQuickTask"
});

// ─── 回调函数 ─────────────────────────────────────────────
function onHello()      { PluginAPI.showToast("你好！我是 " + PluginAPI.pluginName); }
function onAbout()      { PluginAPI.showToast("插件 ID: " + PLUGIN_ID); }
function onBannerClick(){ PluginAPI.showToast("横幅按钮已触发"); }
function onSlotClick()  { PluginAPI.showToast("UI 插槽已触发"); }
function onStatusClick(){ PluginAPI.showToast("状态栏项已点击"); }
function onFabClick()   { PluginAPI.showToast("FAB 已触发"); }
function onBadgeClick() { PluginAPI.showToast("面包屑徽章已点击"); }
function onNoticeClick(){ PluginAPI.showToast("通知已点击"); }
function onContextAction(){ PluginAPI.showToast("上下文动作已执行"); }
function onQuickTask()  { PluginAPI.showToast("快捷任务已执行"); }
""".trimIndent()

// ─── 主入口（页面级切换） ─────────────────────────────────────────────────────

@Composable
fun PluginUiScreen(
    modifier: Modifier = Modifier,
    showHeader: Boolean = false,
    onBack: (() -> Unit)? = null,
    onImportZip: (() -> Unit)? = null,
    onImportFolder: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeveloperDocs by rememberSaveable { mutableStateOf(false) }

    val loadedPlugins = PluginManager.loadedPlugins
    val activePlugins = loadedPlugins.count { it.enabled }
    val totalPlugins = loadedPlugins.size
    val activeSlots = PluginManager.uiSlots.count { it.enabled }
    val totalCommands = PluginManager.commands.size
    val totalMenuItems = PluginManager.overflowMenuItems.size

    val refreshAction: suspend () -> Unit = {
        if (onRefresh != null) onRefresh()
        else PluginManager.refreshCurrentProject()
    }

    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        Box(modifier = Modifier.fillMaxSize()) {
            // ── 页面切换动画（与编辑器 previewVisible 动画风格一致）──
            AnimatedContent(
                targetState = showDeveloperDocs,
                transitionSpec = { VdsMotion.fadeContent },
                label = "plugin_page_transition"
            ) { inDocs ->
                if (inDocs) {
                    PluginMarkdownDocsScreen(
                        onBack = { showDeveloperDocs = false },
                        onNotify = { message ->
                            scope.launch { snackbarHostState.showSnackbar(message) }
                        },
                    )
                } else {
                    PluginManagerContent(
                        showHeader = showHeader,
                        onBack = onBack,
                        onOpenDocs = { showDeveloperDocs = true },
                        onRefresh = refreshAction,
                        onImportZip = onImportZip,
                        onImportFolder = onImportFolder,
                        loadedPlugins = loadedPlugins,
                        activePlugins = activePlugins,
                        totalPlugins = totalPlugins,
                        activeSlots = activeSlots,
                        totalCommands = totalCommands,
                        totalMenuItems = totalMenuItems
                    )
                }
            }

            // ── 复制成功 Snackbar ──
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }
    }
}

// ─── 插件管理内容页 ───────────────────────────────────────────────────────────

@Composable
private fun PluginManagerContent(
    showHeader: Boolean,
    onBack: (() -> Unit)?,
    onOpenDocs: () -> Unit,
    onRefresh: suspend () -> Unit,
    onImportZip: (() -> Unit)?,
    onImportFolder: (() -> Unit)?,
    loadedPlugins: List<PluginLoadedState>,
    activePlugins: Int,
    totalPlugins: Int,
    activeSlots: Int,
    totalCommands: Int,
    totalMenuItems: Int
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var pluginStatusFilter by rememberSaveable { mutableStateOf(PluginStatusFilter.ALL) }
    var isRefreshing by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var installingId by remember { mutableStateOf<String?>(null) }
    val installedIds = loadedPlugins.map { it.manifest.id }.toSet()
    val normalizedQuery = query.trim().lowercase()

    val visibleOfficial = officialPlugins.filter { plugin ->
        normalizedQuery.isEmpty() ||
            plugin.name.lowercase().contains(normalizedQuery) ||
            plugin.tagline.lowercase().contains(normalizedQuery) ||
            plugin.category.lowercase().contains(normalizedQuery) ||
            plugin.description.lowercase().contains(normalizedQuery)
    }

    val filteredPlugins = loadedPlugins.filter { plugin ->
        val matchesStatus = when (pluginStatusFilter) {
            PluginStatusFilter.ALL -> true
            PluginStatusFilter.ENABLED -> plugin.enabled && plugin.error.isNullOrBlank()
            PluginStatusFilter.DISABLED -> !plugin.enabled && plugin.error.isNullOrBlank()
            PluginStatusFilter.LOAD_FAILED -> !plugin.error.isNullOrBlank()
        }
        val matchesQuery = normalizedQuery.isEmpty() ||
            plugin.manifest.name.lowercase().contains(normalizedQuery) ||
            plugin.manifest.id.lowercase().contains(normalizedQuery) ||
            plugin.manifest.description.lowercase().contains(normalizedQuery)
        matchesStatus && matchesQuery
    }

    val runRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            scope.launch {
                try {
                    onRefresh()
                } finally {
                    isRefreshing = false
                }
            }
        }
    }

    val installOfficial: (OfficialPlugin) -> Unit = { plugin ->
        if (installingId == null) {
            installingId = plugin.id
            scope.launch {
                val dir = PluginManager.projectDir ?: java.io.File(context.filesDir.absolutePath)
                // 官方插件默认装到全局目录：装一次，所有项目共用。
                val result = PluginManager.installBundledPlugin(context, dir, plugin.id, PluginScope.GLOBAL)
                installingId = null
                android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                if (result.success) onRefresh()
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            PluginPageHeader(
                showBack = showHeader,
                onBack = onBack,
                onRefresh = runRefresh,
                isRefreshing = isRefreshing,
                onToggleSearch = { searchExpanded = !searchExpanded },
                activePlugins = activePlugins,
                totalPlugins = totalPlugins,
                activeSlots = activeSlots,
                totalCommands = totalCommands,
                totalMenuItems = totalMenuItems
            )
        }

        item {
            PluginActionRail(
                onOpenDocs = onOpenDocs,
                onImportZip = onImportZip,
                onImportFolder = onImportFolder
            )
        }

        if (searchExpanded) {
            item {
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    PluginSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onDismiss = {
                            query = ""
                            searchExpanded = false
                        }
                    )
                }
            }
        }

        if (visibleOfficial.isNotEmpty()) {
            item {
                OfficialPluginsSection(
                    plugins = visibleOfficial,
                    installedIds = installedIds,
                    installingId = installingId,
                    onInstall = installOfficial
                )
            }
        }

        item {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PluginSectionHeader(
                    title = "已安装插件",
                    subtitle = "管理当前项目与全局扩展",
                    count = loadedPlugins.size
                )
                PluginFilters(
                    statusFilter = pluginStatusFilter,
                    onStatusFilterChange = { pluginStatusFilter = it }
                )
            }
        }

        if (filteredPlugins.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    EmptyPluginsCard(hasInstalledPlugins = loadedPlugins.isNotEmpty())
                }
            }
        } else {
            items(filteredPlugins, key = { it.manifest.id }) { plugin ->
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
                    PluginItemCard(
                        plugin = plugin,
                        onToggle = { enabled ->
                            scope.launch { PluginManager.setPluginEnabled(plugin.manifest.id, enabled) }
                        },
                        onChangeScope = { target ->
                            scope.launch {
                                val result = PluginManager.movePluginToScope(plugin, target)
                                android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = {
                            scope.launch {
                                val result = PluginManager.deletePlugin(plugin)
                                android.widget.Toast.makeText(context, result.message, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}

// ─── 顶部标题区（非卡片） ─────────────────────────────────────────────────────

@Composable
private fun PluginPageHeader(
    showBack: Boolean,
    onBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    isRefreshing: Boolean,
    onToggleSearch: () -> Unit,
    activePlugins: Int,
    totalPlugins: Int,
    activeSlots: Int,
    totalCommands: Int,
    totalMenuItems: Int
) {
    val colors = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (showBack && onBack != null) 4.dp else 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack && onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            }
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    "插件中心",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                Text(
                    "扩展编辑器能力，保持界面清爽",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            IconButton(onClick = onToggleSearch) {
                Icon(Icons.Filled.Search, contentDescription = "搜索插件")
            }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PluginMetric("已启用", "$activePlugins/$totalPlugins", Modifier.weight(1f))
            PluginMetric("命令", totalCommands.toString(), Modifier.weight(1f))
            PluginMetric("界面插槽", activeSlots.toString(), Modifier.weight(1f))
            PluginMetric("菜单", totalMenuItems.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun PluginMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun PluginActionRail(
    onOpenDocs: () -> Unit,
    onImportZip: (() -> Unit)?,
    onImportFolder: (() -> Unit)?
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilledTonalButton(onClick = onOpenDocs) {
                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("开发文档", modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (onImportZip != null) {
            item {
                FilledTonalButton(onClick = onImportZip) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("导入压缩包", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        if (onImportFolder != null) {
            item {
                FilledTonalButton(onClick = onImportFolder) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("导入文件夹", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun PluginSectionHeader(
    title: String,
    subtitle: String,
    count: Int? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (count != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    count.toString(),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun PluginSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("搜索插件、功能或分类", style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "关闭搜索")
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(18.dp)
    )
}

// ─── 官方插件商店 ─────────────────────────────────────────────────────────────

@Composable
private fun OfficialPluginsSection(
    plugins: List<OfficialPlugin>,
    installedIds: Set<String>,
    installingId: String?,
    onInstall: (OfficialPlugin) -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PluginSectionHeader(
            title = "精选扩展",
            subtitle = "随应用内置，一键安装即可使用",
            count = plugins.size
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 1.dp)
        ) {
            items(plugins, key = { it.id }) { plugin ->
                OfficialPluginCard(
                    plugin = plugin,
                    installed = plugin.id in installedIds,
                    installing = installingId == plugin.id,
                    enabled = installingId == null,
                    onInstall = { onInstall(plugin) }
                )
            }
        }
    }
}

@Composable
private fun OfficialPluginCard(
    plugin: OfficialPlugin,
    installed: Boolean,
    installing: Boolean,
    enabled: Boolean,
    onInstall: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accent = when (plugin.category) {
        "数据" -> colors.primary
        "编辑" -> colors.secondary
        "文档" -> colors.tertiary
        "项目" -> colors.error
        "前端" -> colors.primary
        else -> colors.secondary
    }
    Surface(
        modifier = Modifier
            .width(240.dp)
            .heightIn(min = 220.dp),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        officialIcon(plugin.icon),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.12f)
                ) {
                    Text(
                        plugin.category,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
            }

            Text(
                plugin.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                plugin.tagline,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                plugin.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                plugin.features.take(3).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (installed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "已安装",
                            modifier = Modifier.padding(start = 5.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onPrimaryContainer
                        )
                    }
                }
            } else {
                Button(
                    onClick = onInstall,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    if (installing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onPrimary
                        )
                        Text("安装中", modifier = Modifier.padding(start = 6.dp))
                    } else {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("安装", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

private fun officialIcon(key: String): ImageVector = when (key) {
    "data_object" -> Icons.Filled.DataObject
    "cleaning" -> Icons.Filled.CleaningServices
    "list" -> Icons.AutoMirrored.Filled.FormatListBulleted
    "insights" -> Icons.Filled.Insights
    "checklist" -> Icons.Filled.Checklist
    "html" -> Icons.Filled.Html
    "palette" -> Icons.Filled.Palette
    else -> Icons.Filled.Code
}

// ─── 顶部标题栏 ───────────────────────────────────────────────────────────────

private enum class PluginStatusFilter(val label: String) {
    ALL("全部"),
    ENABLED("已启用"),
    DISABLED("已禁用"),
    LOAD_FAILED("加载失败")
}

@Composable
private fun PluginFilters(
    statusFilter: PluginStatusFilter,
    onStatusFilterChange: (PluginStatusFilter) -> Unit
) {
    // 单行等分四段，避免“加载失败”被 FlowRow 挤到第二行。
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PluginStatusFilter.entries.forEach { filter ->
            FilterChip(
                selected = statusFilter == filter,
                onClick = { onStatusFilterChange(filter) },
                label = {
                    Text(
                        filter.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ─── 统计状态行 ───────────────────────────────────────────────────────────────

// ─── 已安装插件列表 ───────────────────────────────────────────────────────────

@Composable
private fun InstalledPluginsSection(
    loadedPlugins: List<PluginLoadedState>,
    totalPlugins: Int,
    onTogglePlugin: (String, Boolean) -> Unit,
    onChangeScope: (PluginLoadedState, PluginScope) -> Unit,
    onDeletePlugin: (PluginLoadedState) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                "显示 ${loadedPlugins.size} / $totalPlugins 个",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (loadedPlugins.isEmpty()) {
            EmptyPluginsCard(hasInstalledPlugins = totalPlugins > 0)
        } else {
            loadedPlugins.forEach { plugin ->
                PluginItemCard(
                    plugin = plugin,
                    onToggle = { enabled -> onTogglePlugin(plugin.manifest.id, enabled) },
                    onChangeScope = { target -> onChangeScope(plugin, target) },
                    onDelete = { onDeletePlugin(plugin) }
                )
            }
        }
    }
}

@Composable
private fun EmptyPluginsCard(hasInstalledPlugins: Boolean) {
    OutlinedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Outlined.Extension,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Text(
                if (hasInstalledPlugins) "没有符合筛选条件的插件" else "暂无已安装插件",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (hasInstalledPlugins) "没有符合筛选条件的插件，请切换状态或清空搜索"
                else "从上方安装官方插件，或把自己的插件导入到 .plugins 目录",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class PermissionInfo(val label: String, val description: String)

/**
 * 权限键统一映射为中文名称与说明。清单里既可能写英文字段键（editor/toast），
 * 也可能写本地化文案（编辑当前文件/轻提示），两种写法都要能翻译，避免界面出现英文。
 */
private fun permissionInfo(permission: String): PermissionInfo? =
    when (permission.trim().lowercase()) {
        "editor", "edit", "edit_file", "编辑当前文件", "编辑文件" ->
            PermissionInfo("编辑文件", "可修改当前打开文件的内容")
        "editor.selection", "selection", "编辑选中内容" ->
            PermissionInfo("编辑选区", "可替换或插入你选中的文字")
        "file", "files", "read", "读取项目文件" ->
            PermissionInfo("读取项目", "可读取当前项目内的文件")
        "write", "write_file", "写入报告", "写入文件" ->
            PermissionInfo("写入文件", "可在项目内新建或覆盖文件")
        "toast", "轻提示", "提示" ->
            PermissionInfo("界面提示", "可弹出轻提示消息")
        "clipboard", "剪贴板" ->
            PermissionInfo("剪贴板", "可读取或写入系统剪贴板")
        "network", "网络" ->
            PermissionInfo("网络", "可发起网络请求")
        "ui", "界面" ->
            PermissionInfo("界面组件", "可在编辑器界面注入组件")
        "storage", "data", "存储" ->
            PermissionInfo("本地数据", "可保存插件自己的配置数据")
        else -> null
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginItemCard(
    plugin: PluginLoadedState,
    onToggle: (Boolean) -> Unit,
    onChangeScope: (PluginScope) -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var permissionsExpanded by remember { mutableStateOf(false) }
    val commandCount = PluginManager.commands.count { it.pluginId == plugin.manifest.id }
    val slotCount = PluginManager.uiSlots.count { it.pluginId == plugin.manifest.id }
    val statusCount = PluginManager.statusBarItems.count { it.pluginId == plugin.manifest.id }
    val targetScope = if (plugin.scope == PluginScope.GLOBAL) PluginScope.PROJECT else PluginScope.GLOBAL

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(
            1.dp,
            if (plugin.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 标题行 + 开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(
                            if (plugin.enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        officialPluginById(plugin.manifest.id)?.let { officialIcon(it.icon) }
                            ?: Icons.Filled.Extension,
                        contentDescription = null,
                        tint = if (plugin.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                               else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        plugin.manifest.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "v${plugin.manifest.version}" +
                            if (plugin.manifest.author.isNotBlank()) " · ${plugin.manifest.author}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = plugin.enabled, onCheckedChange = onToggle)
            }

            // 描述
            if (plugin.manifest.description.isNotBlank()) {
                Text(
                    plugin.manifest.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 能力标签 + 作用域，一行读完
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ScopeChip(plugin.scope)
                if (commandCount > 0) CapabilityChip("命令 $commandCount")
                if (slotCount > 0) CapabilityChip("插槽 $slotCount")
                if (statusCount > 0) CapabilityChip("状态栏 $statusCount")
            }

            // 权限：默认收起成一行中文胶囊，点开再看说明，避免卡片过高
            if (plugin.manifest.permissions.isNotEmpty()) {
                val labels = plugin.manifest.permissions.map { permission ->
                    permissionInfo(permission)?.label ?: permission.trim()
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { permissionsExpanded = !permissionsExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            "权限：${labels.joinToString("、")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (permissionsExpanded) Int.MAX_VALUE else 1,
                            overflow = if (permissionsExpanded) TextOverflow.Clip else TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (permissionsExpanded) "收起" else "详情",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    AnimatedVisibility(
                        visible = permissionsExpanded,
                        enter = VdsMotion.fadeEnter + expandVertically(),
                        exit = VdsMotion.fadeExit + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            plugin.manifest.permissions.forEach { permission ->
                                Text(
                                    "· ${permissionInfo(permission)?.description ?: "插件自带扩展权限"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 作用域切换 + 删除，都在卡片里完成
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onChangeScope(targetScope) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        if (targetScope == PluginScope.GLOBAL) Icons.Filled.Public else Icons.Filled.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        "改为${targetScope.label}",
                        modifier = Modifier.padding(start = 5.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { confirmDelete = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("删除", modifier = Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge)
                }
            }

            // 错误信息
            AnimatedVisibility(
                visible = !plugin.error.isNullOrBlank(),
                enter = VdsMotion.fadeEnter + expandVertically(),
                exit = VdsMotion.fadeExit + shrinkVertically()
            ) {
                if (!plugin.error.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Filled.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                plugin.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
            title = { Text("删除插件") },
            text = {
                val where = if (plugin.scope == PluginScope.GLOBAL) "全局目录" else "当前项目"
                Text("将从${where}删除「${plugin.manifest.name}」，插件文件会被移除且无法撤销。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

// ─── 开发文档页 ───────────────────────────────────────────────────────────────

@Composable
private fun PluginDeveloperDocsScreen(
    onBack: () -> Unit,
    onCopyCode: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶部标题栏（无刷新按钮）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                ) {
                    Text(
                        "开发文档",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "API 参考 · 示例代码 · 锚点列表",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── 1. 目录结构 ──────────────────────────────────────────────────
        item {
            DocSection(title = "目录结构", icon = Icons.Filled.FolderOpen) {
                Text(
                    "每个插件放在项目根目录 .plugins 下的独立子文件夹里。文件夹名建议与 plugin.json 中的 id 保持一致，便于辨认。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                CodeBlock("目录示例", sampleTree) { onCopyCode(sampleTree) }
            }
        }

        // ── 2. plugin.json ───────────────────────────────────────────────
        item {
            DocSection(title = "plugin.json — 插件清单", icon = Icons.Filled.Settings) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ManifestFieldRow("id", "String", "插件全局唯一标识，建议使用 kebab-case（如 my-plugin）。同一项目内不可重复，宿主以此区分不同插件。")
                    ManifestFieldRow("name", "String", "插件展示名称，显示在插件管理列表中。")
                    ManifestFieldRow("version", "String", "版本号，建议遵循 semver（如 1.0.0）。")
                    ManifestFieldRow("author", "String", "作者名，可选。")
                    ManifestFieldRow("description", "String", "一句话描述插件功能，显示在列表卡片中。")
                    ManifestFieldRow("main", "String", "入口 JS 文件名，相对于插件文件夹（默认 main.js）。")
                    ManifestFieldRow(
                        "permissions",
                        "Array<String>",
                        "权限声明列表，填写下方任一权限键即可（也兼容中文写法）。编辑文件=editor，编辑选区=editor.selection，读取项目=file，写入文件=write，界面提示=toast，剪贴板=clipboard，界面组件=ui，本地数据=storage。未声明的权限不会生效。"
                    )
                }
                Spacer(Modifier.height(8.dp))
                CodeBlock("plugin.json", sampleManifest) { onCopyCode(sampleManifest) }
            }
        }

        // ── 3. PluginAPI 全量参考 ────────────────────────────────────────
        item {
            DocSection(title = "PluginAPI — 完整 API 参考", icon = Icons.Filled.Code) {
                Text(
                    "在 main.js 中可直接调用 PluginAPI 对象上的所有方法。以下为全部可用 API，每个均附参数说明和可运行示例。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 每个 API 独立展示
        apiEntries.forEachIndexed { index, api ->
            item(key = "api_$index") {
                ApiEntryCard(api = api, onCopyCode = onCopyCode)
            }
        }

        // ── 4. 支持的锚点（registerUiSlot anchor 参数） ─────────────────
        item {
            DocSection(title = "支持的锚点（anchor）", icon = Icons.Filled.Widgets) {
                Text(
                    "registerUiSlot 的 anchor 参数决定组件在界面中的注入位置，以下是当前宿主支持的全部锚点。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                anchorTable.forEachIndexed { i, entry ->
                    if (i > 0) HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(top = 2.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.anchor,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${entry.position} — ${entry.tip}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // ── 5. 完整示例 main.js ──────────────────────────────────────────
        item {
            DocSection(title = "完整示例 main.js", icon = Icons.Filled.Code) {
                Text(
                    "以下示例涵盖了所有 API 的使用方式，可直接复制到你的插件 main.js 中运行，观察各注入点的效果。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                CodeBlock("main.js（完整示例）", sampleMainJs) { onCopyCode(sampleMainJs) }
            }
        }

        // ── 6. 注意事项 ────────────────────────────────────────────────
        item {
            DocSection(title = "注意事项 & 限制", icon = Icons.Filled.Info) {
                val notes = listOf(
                    "插件运行在 Rhino JS 沙箱中，无法直接访问 Android 系统 API（如 File、SharedPreferences）。",
                    "编辑器内核（语法解析、保存/打开逻辑）不对插件开放，无法从脚本中直接修改。",
                    "文件树底层结构、真实磁盘操作、拖拽排序等核心行为由宿主控制，插件不可干预。",
                    "plugin.json 中的 id 在同一项目内必须唯一，重复 id 会导致后安装的插件覆盖前者。",
                    "showToast 会在主线程显示，避免在短时间内频繁调用（如每帧调用），否则会堆叠大量 Toast。"
                )
                notes.forEachIndexed { i, note ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(bottom = if (i < notes.lastIndex) 6.dp else 0.dp)
                    ) {
                        Text(
                            "⚠",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

// ─── API 条目卡片 ─────────────────────────────────────────────────────────────

@Composable
private fun ApiEntryCard(api: ApiEntry, onCopyCode: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // API 名称 + 展开按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    api.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
                FilledTonalButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (expanded) "收起" else "展开",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            // 描述（始终显示）
            Text(
                api.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 展开内容：参数 + 示例
            AnimatedVisibility(
                visible = expanded,
                enter = VdsMotion.fadeEnter + expandVertically(),
                exit = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    if (api.params.isNotEmpty()) {
                        Text(
                            "参数",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        api.params.forEach { (name, desc) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .background(
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                            MaterialTheme.shapes.extraSmall
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Text(
                        "示例",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    CodeBlock(api.name.substringBefore("("), api.example) {
                        onCopyCode(api.example)
                    }
                }
            }
        }
    }
}

// ─── 通用 DocSection ──────────────────────────────────────────────────────────

@Composable
private fun DocSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

// ─── 代码块 ───────────────────────────────────────────────────────────────────

@Composable
private fun CodeBlock(title: String, code: String, onCopy: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 代码块标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // 复制按钮（点击后由外部 SnackbarHostState 显示提示）
                IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "复制代码",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            SelectionContainer {
                Text(
                    text = code,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

// ─── 通用小组件 ───────────────────────────────────────────────────────────────

/** 作用域徽标：全局 = 跨项目可用，本项目 = 仅当前项目。 */
@Composable
private fun ScopeChip(scope: PluginScope) {
    val color = if (scope == PluginScope.GLOBAL) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                if (scope == PluginScope.GLOBAL) Icons.Filled.Public else Icons.Filled.Folder,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Text(
                scope.label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@Composable
private fun CapabilityChip(text: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        )
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
private fun ManifestFieldRow(field: String, type: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.width(90.dp)) {
            Text(
                field,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                type,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
