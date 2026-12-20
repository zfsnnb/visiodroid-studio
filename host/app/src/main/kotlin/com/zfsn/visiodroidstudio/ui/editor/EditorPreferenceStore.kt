package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository

object EditorPreferenceStore {
    const val PREFERENCES_NAME = "VisioDroid_Settings_Prefs"
    const val KEY_AUTO_OPEN_AFTER_CREATE = "pref_editor_auto_open_after_create"

    fun isAutoOpenAfterCreate(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_OPEN_AFTER_CREATE, SettingsDefaults.AUTO_OPEN_AFTER_CREATE)

    fun setAutoOpenAfterCreate(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean(KEY_AUTO_OPEN_AFTER_CREATE, enabled) }
    }
}
