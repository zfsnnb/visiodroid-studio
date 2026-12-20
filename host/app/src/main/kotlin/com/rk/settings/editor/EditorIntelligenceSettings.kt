package com.rk.settings.editor

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rk.components.InfoBlock
import com.rk.components.SettingsItem
import com.rk.components.compose.preferences.base.PreferenceGroup
import com.rk.components.compose.preferences.base.PreferenceLayout
import com.rk.editor.Formatters
import com.rk.resources.strings
import com.rk.settings.Settings

/**
 * 编辑器智能能力设置页。
 *
 * 上游把这些开关散布在 `settings/editor/SettingsEditorScreen.kt`（约 45 项）与
 * `settings/editor/FormatterSettings.kt`（拖拽排序）里，两者都强依赖上游自己的
 * 设置总页框架与 `compose-dnd` 拖拽库（VDS 均未引入）。
 *
 * VDS 的编辑器设置总页是自有实现（`EditorScreen` 的偏好对话框），
 * 因此这里只收敛**本次迁移引入、且此前无任何界面可改**的开关，
 * 让它们不再只能用默认值：
 *
 * | 开关 | 作用 | 消费方 |
 * | --- | --- | --- |
 * | `textmate_suggestions` | 无 LSP 时的 TextMate 关键字补全 | `EditorLanguageManager.applyLanguage` |
 * | `auto_close_tags` | 输入 `>` 自动补 HTML/XML 闭合标签 | `AutoCloseTag` |
 * | `bullet_continuation` | Markdown 列表回车自动续项 | `BulletContinuation` |
 * | `format_on_save` | 保存前先格式化 | `EditorTab.save()` |
 * | `show_color_previews` | 编辑器内颜色预览色块 | `DefaultColorProvider` |
 * | `formatter_lsp` | 是否用语言服务器做格式化 | `Formatters.getPreferredSourceForFile` |
 * | `record_rpc` | 记录 JSON-RPC 原始帧到 LSP 日志 | `lspStreamLogger` |
 *
 * 格式化器优先级串（`Settings.formatters`）不在此暴露：VDS 目前只注册了
 * LSP 一个格式化器（`Formatters.providers` 为空），排序无意义。
 * 扩展注册进更多格式化器后再考虑移植上游的拖拽排序页。
 */
@Composable
fun EditorIntelligenceSettings() {
    val context = LocalContext.current

    var textmateSuggestions by remember { mutableStateOf(Settings.textmate_suggestions) }
    var autoCloseTags by remember { mutableStateOf(Settings.auto_close_tags) }
    var bulletContinuation by remember { mutableStateOf(Settings.bullet_continuation) }
    var formatOnSave by remember { mutableStateOf(Settings.format_on_save) }
    var showColorPreviews by remember { mutableStateOf(Settings.show_color_previews) }
    var lspFormatter by remember { mutableStateOf(Formatters.isLspFormatterEnabled()) }
    var recordRpc by remember { mutableStateOf(Settings.record_rpc) }
    var goToDefinition by remember { mutableStateOf(Settings.text_action_go_to_definition) }
    var findReferences by remember { mutableStateOf(Settings.text_action_find_references) }

    PreferenceLayout(label = stringResource(strings.editor)) {
        InfoBlock(
            icon = { Icon(imageVector = Icons.Outlined.Info, contentDescription = null) },
            text = stringResource(strings.info_lsp),
        )

        PreferenceGroup(heading = stringResource(strings.code_completion)) {
            SettingsItem(
                label = stringResource(strings.text_mate_suggestion),
                description = stringResource(strings.text_mate_suggestion_desc),
                default = textmateSuggestions,
                sideEffect = {
                    textmateSuggestions = it
                    Settings.textmate_suggestions = it
                },
            )
            SettingsItem(
                label = stringResource(strings.show_color_previews),
                description = stringResource(strings.show_color_previews_desc),
                default = showColorPreviews,
                sideEffect = {
                    showColorPreviews = it
                    Settings.show_color_previews = it
                },
            )
        }

        PreferenceGroup(heading = stringResource(strings.text_toolbar_actions)) {
            SettingsItem(
                label = stringResource(strings.go_to_definition),
                description = stringResource(strings.text_action_go_to_definition_desc),
                default = goToDefinition,
                sideEffect = {
                    goToDefinition = it
                    Settings.text_action_go_to_definition = it
                },
            )
            SettingsItem(
                label = stringResource(strings.go_to_references),
                description = stringResource(strings.text_action_find_references_desc),
                default = findReferences,
                sideEffect = {
                    findReferences = it
                    Settings.text_action_find_references = it
                },
            )
        }

        PreferenceGroup(heading = stringResource(strings.manage_formatters)) {
            SettingsItem(
                label = stringResource(strings.format_on_save),
                description = stringResource(strings.format_on_save_desc),
                default = formatOnSave,
                sideEffect = {
                    formatOnSave = it
                    Settings.format_on_save = it
                },
            )
            SettingsItem(
                label = Formatters.LSP_FORMATTER_ID.uppercase(),
                description = stringResource(strings.formatter_lsp_desc),
                default = lspFormatter,
                sideEffect = {
                    lspFormatter = it
                    Formatters.setLspFormatterEnabled(it)
                },
            )
        }

        PreferenceGroup(heading = stringResource(strings.editor)) {
            SettingsItem(
                label = stringResource(strings.auto_close_tags),
                description = stringResource(strings.auto_close_tags_desc),
                default = autoCloseTags,
                sideEffect = {
                    autoCloseTags = it
                    Settings.auto_close_tags = it
                },
            )
            SettingsItem(
                label = stringResource(strings.bullet_continuation),
                description = stringResource(strings.bullet_continuation_desc),
                default = bulletContinuation,
                sideEffect = {
                    bulletContinuation = it
                    Settings.bullet_continuation = it
                },
            )
        }

        PreferenceGroup(heading = stringResource(strings.debug)) {
            SettingsItem(
                label = stringResource(strings.record_rpc_traffic),
                description = stringResource(strings.record_rpc_traffic_desc),
                default = recordRpc,
                sideEffect = {
                    recordRpc = it
                    Settings.record_rpc = it
                },
            )
        }

        Spacer(modifier = Modifier.height(60.dp))
    }
}
