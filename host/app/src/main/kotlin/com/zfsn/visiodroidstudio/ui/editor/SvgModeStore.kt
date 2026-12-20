package com.zfsn.visiodroidstudio.ui.editor

import android.content.SharedPreferences

object SvgModeStore {
    const val DEFAULT_PREVIEW_MODE = true

    private fun projectPrefix(projectPath: String): String =
        "svg_preview_mode::${projectPath.length}:$projectPath::"

    fun key(projectPath: String, relativePath: String): String =
        "${projectPrefix(projectPath)}${relativePath.length}:$relativePath"

    fun migratedKey(storedKey: String, oldProjectPath: String, newProjectPath: String): String? {
        val oldPrefix = projectPrefix(oldProjectPath)
        if (!storedKey.startsWith(oldPrefix)) return null
        return projectPrefix(newProjectPath) + storedKey.removePrefix(oldPrefix)
    }

    fun migrateProjectPath(prefs: SharedPreferences, oldProjectPath: String, newProjectPath: String) {
        if (oldProjectPath == newProjectPath) return
        val entries = prefs.all.mapNotNull { (storedKey, value) ->
            val newKey = migratedKey(storedKey, oldProjectPath, newProjectPath) ?: return@mapNotNull null
            val previewMode = value as? Boolean ?: return@mapNotNull null
            Triple(storedKey, newKey, previewMode)
        }
        if (entries.isEmpty()) return
        prefs.edit().apply {
            entries.forEach { (oldKey, newKey, previewMode) ->
                putBoolean(newKey, previewMode)
                remove(oldKey)
            }
        }.apply()
    }

    fun relativePath(filePath: String, projectPath: String): String {
        val normalizedFilePath = filePath.replace('\\', '/')
        val normalizedProjectPath = projectPath.replace('\\', '/').trimEnd('/')
        if (normalizedFilePath != normalizedProjectPath && !normalizedFilePath.startsWith("$normalizedProjectPath/")) {
            return normalizedFilePath
        }
        val remainder = normalizedFilePath.removePrefix(normalizedProjectPath).trimStart('/')
        return remainder.ifBlank { normalizedFilePath }
    }

    fun read(prefs: SharedPreferences, projectPath: String, relativePath: String): Boolean =
        prefs.getBoolean(key(projectPath, relativePath), DEFAULT_PREVIEW_MODE)

    fun write(prefs: SharedPreferences, projectPath: String, relativePath: String, previewMode: Boolean) {
        prefs.edit().putBoolean(key(projectPath, relativePath), previewMode).apply()
    }
}
