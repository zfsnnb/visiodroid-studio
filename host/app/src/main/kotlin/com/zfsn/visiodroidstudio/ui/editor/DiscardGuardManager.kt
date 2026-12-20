package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * ★ 退出未保存"二级保护"管理器
 *
 * 当用户开启二级保护后，在编辑器里点击"放弃更改"退出时并不会真正丢弃内容：
 * 未保存内容仍以草稿（draft）形式保留，并记录一条待处理标记。
 * 回到主页（项目列表）时会弹出提示，让用户在冷静状态下二次选择：
 *  - 保存更改：把草稿内容写回项目文件
 *  - 确认放弃：删除草稿，真正放弃修改
 *
 * 该功能默认关闭，需要在设置中手动开启（依赖"退出未保存提示"开启）。
 */
object DiscardGuardManager {

    private const val PREFS_NAME = "discard_guard"
    private const val KEY_PENDING = "pending_json"

    data class PendingDiscard(
        val projectPath: String,
        val projectName: String,
        val filePaths: List<String>
    )

    fun record(context: Context, projectPath: String, projectName: String, filePaths: List<String>) {
        if (filePaths.isEmpty()) return
        val json = JSONObject().apply {
            put("projectPath", projectPath)
            put("projectName", projectName)
            put("files", JSONArray(filePaths))
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PENDING, json.toString()).apply()
    }

    fun pending(context: Context): PendingDiscard? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val files = json.optJSONArray("files") ?: JSONArray()
            PendingDiscard(
                projectPath = json.optString("projectPath"),
                projectName = json.optString("projectName"),
                filePaths = (0 until files.length()).map { files.optString(it) }.filter { it.isNotBlank() }
            ).takeIf { it.projectPath.isNotBlank() && it.filePaths.isNotEmpty() }
        }.getOrNull()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_PENDING).apply()
    }

    private fun draftFileFor(context: Context, projectPath: String, filePath: String): File =
        File(editorDraftDirectory(context.filesDir, projectPath), "${filePath.hashCode()}.draft")

    /**
     * 保存更改：把草稿内容写回项目文件。
     * @return 成功写回的文件数
     */
    fun applyDrafts(context: Context, pending: PendingDiscard): Int {
        var applied = 0
        pending.filePaths.forEach { path ->
            val draft = draftFileFor(context, pending.projectPath, path)
            if (draft.exists() && draft.isFile) {
                runCatching {
                    val target = File(path)
                    target.parentFile?.mkdirs()
                    target.writeText(draft.readText())
                    draft.delete()
                    applied++
                }
            }
        }
        clear(context)
        return applied
    }

    /**
     * 确认放弃：删除草稿文件，真正丢弃修改。
     */
    fun discardDrafts(context: Context, pending: PendingDiscard) {
        pending.filePaths.forEach { path ->
            runCatching { draftFileFor(context, pending.projectPath, path).delete() }
        }
        clear(context)
    }
}
