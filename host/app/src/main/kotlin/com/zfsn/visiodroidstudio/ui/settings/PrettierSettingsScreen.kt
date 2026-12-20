package com.zfsn.visiodroidstudio.ui.settings

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rk.lsp.PrettierFormatter
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PrettierSettingsScreen(
    onBack: () -> Unit,
    highlightRequested: Boolean = false,
    onHighlightFinished: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
    }
    var options by remember { mutableStateOf(PrettierFormatter.loadOptions(context)) }
    var status by remember { mutableStateOf<PrettierFormatter.Status?>(null) }
    var statusCheckGeneration by remember { mutableIntStateOf(0) }
    var pulseOn by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    fun update(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        options = PrettierFormatter.loadOptions(context)
    }

    LaunchedEffect(statusCheckGeneration) {
        status = null
        status = withContext(Dispatchers.Default) { PrettierFormatter.diagnose(context.applicationContext) }
    }
    LaunchedEffect(highlightRequested) {
        if (!highlightRequested) return@LaunchedEffect
        repeat(8) {
            pulseOn = !pulseOn
            delay(250)
        }
        pulseOn = false
        onHighlightFinished()
    }
    val statusBackground by animateColorAsState(
        targetValue = if (pulseOn) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = tween(180),
        label = "prettier_search_highlight",
    )
    val formatterAvailable = status?.available != false

    PreferenceLayout(
        label = "代码格式化",
        onBack = onBack,
        actions = {
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Default.Info, contentDescription = "格式化说明")
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(20.dp),
            color = statusBackground,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val currentStatus = status
                Icon(
                    imageVector = if (currentStatus?.available == false) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = when {
                        currentStatus == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        currentStatus.available -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                )
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text("Prettier ${PrettierFormatter.OFFICIAL_VERSION}", fontWeight = FontWeight.SemiBold)
                    Text(
                        currentStatus?.message ?: "正在检测格式化资源…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { statusCheckGeneration++ }) {
                    Icon(Icons.Default.Refresh, contentDescription = "重新检测")
                }
            }
        }

        PreferenceGroup(heading = "运行状态") {
            PreferenceTemplate(
                modifier = Modifier.clickable {
                    update { putBoolean(PrettierFormatter.PreferenceKeys.ENABLED, !options.enabled) }
                },
                enabled = formatterAvailable,
                title = { Text("启用 Prettier 格式化") },
                description = { Text("编辑器中的格式化与保存时格式化统一使用 Prettier") },
                endWidget = {
                    ExpressiveSwitch(
                        checked = options.enabled,
                        enabled = formatterAvailable,
                        onCheckedChange = {
                            update { putBoolean(PrettierFormatter.PreferenceKeys.ENABLED, it) }
                        },
                    )
                },
            )
        }

        PreferenceGroup(
            heading = "缩进与行宽",
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            PreferenceSlider(
                modifier = Modifier.padding(vertical = 8.dp),
                title = "缩进宽度",
                valueLabel = "${options.tabWidth}",
                value = options.tabWidth.toFloat(),
                onValueChange = { value ->
                    update { putInt(PrettierFormatter.PreferenceKeys.TAB_WIDTH, value.toInt().coerceIn(1, 8)) }
                },
                valueRange = 1f..8f,
                steps = 6,
                enabled = options.enabled,
            )
            PreferenceDivider()
            PreferenceTemplate(
                modifier = Modifier.padding(vertical = 8.dp).clickable(enabled = options.enabled) {
                    update { putBoolean(PrettierFormatter.PreferenceKeys.USE_TABS, !options.useTabs) }
                },
                title = { Text("使用制表符缩进") },
                description = { Text(if (options.useTabs) "使用 Tab" else "使用空格") },
                endWidget = {
                    ExpressiveSwitch(
                        checked = options.useTabs,
                        enabled = options.enabled,
                        onCheckedChange = { update { putBoolean(PrettierFormatter.PreferenceKeys.USE_TABS, it) } },
                    )
                },
            )
            PreferenceDivider()
            PreferenceSlider(
                modifier = Modifier.padding(vertical = 8.dp),
                title = "单行最大宽度",
                valueLabel = "${options.printWidth}",
                value = options.printWidth.toFloat(),
                onValueChange = { value ->
                    update { putInt(PrettierFormatter.PreferenceKeys.PRINT_WIDTH, value.toInt().coerceIn(40, 200)) }
                },
                valueRange = 40f..200f,
                steps = 15,
                enabled = options.enabled,
            )
        }

        PreferenceGroup(heading = "JavaScript 与 TypeScript") {
            PrettierBooleanPreference(
                title = "保留分号",
                description = "在语句末尾输出分号",
                checked = options.semi,
                enabled = options.enabled,
                onCheckedChange = { update { putBoolean(PrettierFormatter.PreferenceKeys.SEMI, it) } },
            )
            PreferenceDivider()
            PrettierBooleanPreference(
                title = "使用单引号",
                description = "优先使用单引号而不是双引号",
                checked = options.singleQuote,
                enabled = options.enabled,
                onCheckedChange = { update { putBoolean(PrettierFormatter.PreferenceKeys.SINGLE_QUOTE, it) } },
            )
            PreferenceDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("尾随逗号", style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("none" to "不添加", "es5" to "ES5", "all" to "全部").forEach { (value, label) ->
                        FilterChip(
                            selected = options.trailingComma == value,
                            enabled = options.enabled,
                            onClick = { update { putString(PrettierFormatter.PreferenceKeys.TRAILING_COMMA, value) } },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        PreferenceGroup(heading = "通用格式选项") {
            PrettierBooleanPreference(
                title = "对象括号留空格",
                description = "例如 { foo: bar }",
                checked = options.bracketSpacing,
                enabled = options.enabled,
                onCheckedChange = { update { putBoolean(PrettierFormatter.PreferenceKeys.BRACKET_SPACING, it) } },
            )
            PreferenceDivider()
            PrettierChoicePreference(
                title = "箭头函数括号",
                value = options.arrowParens,
                choices = listOf("always" to "始终保留", "avoid" to "单参数省略"),
                enabled = options.enabled,
                onSelected = { update { putString(PrettierFormatter.PreferenceKeys.ARROW_PARENS, it) } },
            )
            PreferenceDivider()
            PrettierChoicePreference(
                title = "Markdown 换行",
                value = options.proseWrap,
                choices = listOf("preserve" to "保持原样", "always" to "自动换行", "never" to "不换行"),
                enabled = options.enabled,
                onSelected = { update { putString(PrettierFormatter.PreferenceKeys.PROSE_WRAP, it) } },
            )
            PreferenceDivider()
            PrettierChoicePreference(
                title = "行尾格式",
                value = options.endOfLine,
                choices = listOf("lf" to "LF", "crlf" to "CRLF", "cr" to "CR", "auto" to "自动"),
                enabled = options.enabled,
                onSelected = { update { putString(PrettierFormatter.PreferenceKeys.END_OF_LINE, it) } },
            )
        }

        Spacer(modifier = Modifier.padding(bottom = 12.dp))
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("Prettier 说明") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("支持语言", style = MaterialTheme.typography.titleSmall)
                    Text("JavaScript、TypeScript、HTML、Vue、CSS、SCSS、Less、JSON、Markdown 和 YAML")
                    Text("执行方式", style = MaterialTheme.typography.titleSmall)
                    Text("格式化任务在后台 V8 沙盒中执行，不阻塞编辑器主线程。")
                    Text("不可用时", style = MaterialTheme.typography.titleSmall)
                    Text("系统缺少可用 V8 运行环境时，格式化会被全局禁用并显示明确提示。")
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { showInfo = false }) { Text("知道了") } },
        )
    }

}

@Composable
private fun PrettierChoicePreference(
    title: String,
    value: String,
    choices: List<Pair<String, String>>,
    enabled: Boolean,
    onSelected: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.forEach { (key, label) ->
                FilterChip(
                    selected = value == key,
                    enabled = enabled,
                    onClick = { onSelected(key) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun PrettierBooleanPreference(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    PreferenceTemplate(
        modifier = Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) },
        enabled = enabled,
        title = { Text(title) },
        description = { Text(description) },
        endWidget = {
            ExpressiveSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}
