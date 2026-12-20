package com.zfsn.visiodroidstudio.ui.screens

import android.content.Context
import com.zfsn.visiodroidstudio.KeepAliveHelper
import com.zfsn.visiodroidstudio.backup.BackupFormat
import com.zfsn.visiodroidstudio.backup.BackupManager
import com.zfsn.visiodroidstudio.backup.BackupScope
import com.zfsn.visiodroidstudio.ui.editor.EditorPreferenceStore
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.theme.ThemeMode

object SettingsDefaults {
    const val PREFERENCES_NAME = "VisioDroid_Settings_Prefs"

    val APP_THEME_MODE = ThemeMode.SYSTEM
    const val EDITOR_THEME = "FOLLOW_APP"
    const val EDITOR_TAB_WIDTH = 4
    const val EDITOR_FONT_SIZE = 14f
    const val EDITOR_FONT_SIZE_MIN = 6f
    const val EDITOR_FONT_SIZE_MAX = 26f
    const val EDITOR_FONT_KEY = "assets:fonts/Outfit-Regular.ttf"
    const val GLOBAL_FONT_KEY = "assets:fonts/Outfit-Regular.ttf"
    const val COLOR_SCHEME_KEY = "system_default"
    const val CUSTOM_COLOR = 0L
    const val AUTO_OPEN_AFTER_CREATE = true
    const val TREE_COMPACT_FOLDERS = false
    const val TREE_LOAD_ANIMATION = true
    const val OVERLAY_KEEP_ALIVE_ENABLED = false
    const val SYMBOL_KEYS = """Tab { } ( ) [ ] < > ; = " ' : , . / \ + - * ! ? $ % & |"""

    const val BACKUP_ENABLED = false
    const val AUTO_BACKUP_ENABLED = true
    const val BACKUP_INTERVAL_MINUTES = 60
    val BACKUP_FORMAT = BackupFormat.ZIP
    val BACKUP_SCOPE = BackupScope.ALL

    val RESETTABLE: Map<String, Any?> = linkedMapOf(
        "background_build_enabled" to true,
        "background_environment_install_enabled" to true,
        "overlay_keep_alive_enabled" to OVERLAY_KEEP_ALIVE_ENABLED,
        "show_last_modified" to true,
        "show_type_tag" to true,
        "show_project_color_bar" to true,
        "app_theme_mode" to APP_THEME_MODE.name,
        "force_dark_mode" to false,
        "exit_unsaved_confirm_enabled" to true,
        "discard_guard_enabled" to false,
        "color_scheme_key" to COLOR_SCHEME_KEY,
        "color_scheme_enabled" to false,
        "custom_color_primary" to CUSTOM_COLOR,
        "custom_color_secondary" to CUSTOM_COLOR,
        "custom_color_tertiary" to CUSTOM_COLOR,
        "delete_confirm" to true,
        "haptic_feedback" to true,
        "haptic_strength" to 0.75f,
        "editor_enabled" to true,
        "pref_font_size" to EDITOR_FONT_SIZE,
        "pref_word_wrap" to false,
        "pref_line_numbers" to true,
        "pref_tab_width" to EDITOR_TAB_WIDTH,
        "pref_theme" to EDITOR_THEME,
        "pref_show_whitespace" to false,
        "pref_auto_complete" to true,
        "pref_ignore_case" to true,
        "pref_highlight_line" to true,
        "pref_code_highlight" to true,
        "pref_folding_enabled" to true,
        "pref_enable_tabs" to true,
        EditorPreferenceStore.KEY_AUTO_OPEN_AFTER_CREATE to AUTO_OPEN_AFTER_CREATE,
        "pref_symbol_keys" to SYMBOL_KEYS,
        "pref_highlight_brackets" to true,
        "pref_pin_line_number" to false,
        "pref_pinch_zoom" to true,
        "pref_sticky_selection" to false,
        "pref_restore_tree_state" to true,
        "pref_ui_topbar_style" to "default",
        "pref_ui_drawer_width" to 0.78f,
        "pref_ui_tree_font_size" to 13f,
        "pref_tree_sort_mode" to "name",
        "pref_tree_folders_first" to true,
        "pref_tree_show_detail" to false,
        "pref_tree_show_guide" to true,
        "pref_tree_always_select_open" to false,
        "pref_tree_cache_enabled" to true,
        "pref_tree_compact_folders" to TREE_COMPACT_FOLDERS,
        "pref_tree_load_animation" to TREE_LOAD_ANIMATION,
        "pref_ui_tab_height" to "normal",
        "pref_ui_symbol_height" to 40f,
        "pref_ui_line_spacing" to 1.1f,
        "pref_ui_show_breadcrumb" to true,
        "pref_ui_show_filename" to true,
        "pref_ui_show_filename_in_bar" to true,
        "pref_ui_tab_corner" to "medium",
        "pref_ui_show_symbol_bar" to true,
        "pref_ui_editor_padding" to 4,
        "pref_auto_save" to false,
        "pref_auto_save_delay" to 3,
        "pref_save_success_tip" to true,
        "pref_indent_guides" to true,
        "pref_minimap" to false,
        "pref_prettier_enabled" to true,
        "pref_prettier_tab_width" to 2,
        "pref_prettier_use_tabs" to false,
        "pref_prettier_semi" to true,
        "pref_prettier_single_quote" to false,
        "pref_prettier_print_width" to 80,
        "pref_prettier_trailing_comma" to "es5",
        "pref_font_scope" to "all",
        "pref_editor_font" to EDITOR_FONT_KEY,
        "pref_global_font" to GLOBAL_FONT_KEY,
        "pref_editor_text_action_order" to null,
        "pref_svg_toggle_x_fraction" to 1f,
        "pref_svg_toggle_y_fraction" to 0f,
        "backup_enabled" to BACKUP_ENABLED,
        "auto_backup_enabled" to AUTO_BACKUP_ENABLED,
        "backup_interval_minutes" to BACKUP_INTERVAL_MINUTES,
        "backup_format" to BACKUP_FORMAT.name,
        "backup_scope" to BACKUP_SCOPE.name,
        "backup_on_create" to true,
        "backup_on_rename" to false,
        "backup_max_count" to 10,
        "php_include_runtime" to true,
        "php_port" to 5511,
        "php_custom_runtime_dir" to "",
        "node_include_runtime" to true,
        "node_port" to 5520,
        "runtime_selected_abis" to null,
        "node_runtime_install_abi_mode" to "auto",
        "node_runtime_install_abis" to null,
        "node_runtime_manifest_url" to "",
        "acs_env_mirror_mode" to "domestic",
        "acs_env_custom_cmdline_url" to "",
        "acs_env_custom_sdk_repo_url" to "",
        "acs_env_custom_gradle_url" to "",
        "acs_env_custom_termux_base_url" to "",
        "acs_env_custom_acs_manifest_url" to "",
        "acs_env_custom_github_accelerator" to "",
    )

    val ASSET_DYNAMIC: Set<String> = setOf(
        "saved_custom_scheme_keys",
        "backup_selected_projects",
        "backup_directory",
        "default_dir",
        "sidebar_background_uri",
    )

    val METADATA: Set<String> = setOf(
        "backup_last_time",
        "onboarding_done",
        "accepted_consent_version",
        "pinned_projects",
    )

    val DYNAMIC_KEY_PREFIXES: Set<String> = setOf(
        "custom_",
        "opened_tabs_",
        "tree_expanded_",
        "last_file_",
    )

    fun isDynamicKey(key: String): Boolean = DYNAMIC_KEY_PREFIXES.any(key::startsWith)

    init {
        require(RESETTABLE.keys.intersect(ASSET_DYNAMIC).isEmpty())
        require(RESETTABLE.keys.intersect(METADATA).isEmpty())
        require(ASSET_DYNAMIC.intersect(METADATA).isEmpty())
        validateResettable(RESETTABLE)
    }

    fun validateResettable(values: Map<String, Any?>) {
        values.forEach { (key, value) ->
            require(value == null || value is Boolean || value is Int || value is Float || value is Long || value is String) {
                "Unsupported reset value type for $key: ${value?.javaClass?.name}"
            }
        }
    }
}

enum class SettingsResetFailureDomain {
    PREFERENCES,
    THEME_RUNTIME,
    KEEP_ALIVE,
    BACKUP,
}

sealed interface SettingsResetResult {
    data object Success : SettingsResetResult
    data object PersistenceFailure : SettingsResetResult
    data class PartialFailure(val domains: Set<SettingsResetFailureDomain>) : SettingsResetResult
}

internal object SettingsResetCoordinator {
    private val lock = Any()

    fun run(
        persist: () -> Boolean,
        sideEffects: List<Pair<SettingsResetFailureDomain, () -> Unit>>,
    ): SettingsResetResult = synchronized(lock) {
        if (!persist()) return@synchronized SettingsResetResult.PersistenceFailure
        val failures = sideEffects.mapNotNull { (domain, action) ->
            runCatching(action).exceptionOrNull()?.let { domain }
        }.toSet()
        if (failures.isEmpty()) SettingsResetResult.Success else SettingsResetResult.PartialFailure(failures)
    }

    fun <T> edit(update: () -> T): T = synchronized(lock, update)
}

internal class BackupGenerationGate {
    private var generation = 0L

    fun snapshot(): Long = SettingsResetCoordinator.edit { generation }

    fun invalidate() = SettingsResetCoordinator.edit { generation++ }

    fun isCurrent(expected: Long): Boolean = SettingsResetCoordinator.edit { generation == expected }

    fun writeIfCurrent(expected: Long, write: () -> Unit): Boolean = SettingsResetCoordinator.edit {
        if (generation != expected) return@edit false
        write()
        true
    }
}

object SettingsRepository {
    fun edit(prefs: android.content.SharedPreferences, update: android.content.SharedPreferences.Editor.() -> Unit) {
        SettingsResetCoordinator.edit { prefs.edit().apply(update).apply() }
    }

    fun edit(context: Context, update: android.content.SharedPreferences.Editor.() -> Unit) {
        edit(context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE), update)
    }

    @Synchronized
    fun resetToDefaults(context: Context): SettingsResetResult {
        return SettingsResetCoordinator.run(
            persist = {
            val prefs = context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            SettingsDefaults.RESETTABLE.forEach { (key, value) ->
                when (value) {
                    null -> editor.remove(key)
                    is Boolean -> editor.putBoolean(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is String -> editor.putString(key, value)
                    else -> return@run false
                }
            }
            // commit is also a barrier for SharedPreferences apply writes queued before reset.
            editor.commit()
            },
            sideEffects = listOf(
                SettingsResetFailureDomain.THEME_RUNTIME to { AppThemeState.resetToDefaults() },
                SettingsResetFailureDomain.KEEP_ALIVE to { KeepAliveHelper.stopOverlayKeepAlive(context) },
                SettingsResetFailureDomain.BACKUP to { BackupManager.resetSettingsDomain(context) },
            ),
        )
    }
}
