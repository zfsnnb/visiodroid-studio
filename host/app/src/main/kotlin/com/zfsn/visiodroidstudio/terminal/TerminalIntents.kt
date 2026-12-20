package com.zfsn.visiodroidstudio.terminal

import android.content.Context
import android.content.Intent
import com.rk.activities.terminal.Terminal

object TerminalIntents {
    fun create(context: Context, projectPath: String? = null): Intent =
        Intent(context, Terminal::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            projectPath?.takeIf { it.isNotBlank() }?.let {
                putExtra("cwd", it)
            }
        }

    fun guestWorkingDirectory(projectPath: String?): String {
        val normalized = projectPath?.trim().orEmpty()
        val basename = normalized
            .trimEnd('/', '\\')
            .substringAfterLast('/')
            .substringAfterLast('\\')
        val safeName = basename
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .takeIf {
                normalized.isNotEmpty() && normalized.any { char -> char != '/' && char != '\\' } &&
                    it.isNotEmpty() && it != "." && it != ".."
            }
            ?: "project"
        return "/workspace/$safeName"
    }
}
