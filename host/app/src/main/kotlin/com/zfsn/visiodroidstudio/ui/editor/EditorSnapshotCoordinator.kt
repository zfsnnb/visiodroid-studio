package com.zfsn.visiodroidstudio.ui.editor

import androidx.annotation.MainThread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

internal data class EditorDraftPathMigration(
    val oldPath: String,
    val newPath: String,
    val sourceDraft: File,
    val targetDraft: File
)

internal fun editorDraftDirectory(filesDir: File, projectPath: String): File =
    File(filesDir, "editor_drafts/${projectPath.hashCode()}")

internal fun planEditorDraftMigrations(
    candidatePaths: Iterable<String>,
    oldPath: String,
    newPath: String,
    oldDraftDir: File,
    newDraftDir: File
): List<EditorDraftPathMigration> = candidatePaths
    .distinct()
    .mapNotNull { path ->
        val migratedPath = when {
            path == oldPath -> newPath
            path.startsWith(oldPath + File.separator) -> newPath + path.removePrefix(oldPath)
            else -> return@mapNotNull null
        }
        EditorDraftPathMigration(
            oldPath = path,
            newPath = migratedPath,
            sourceDraft = File(oldDraftDir, "${path.hashCode()}.draft"),
            targetDraft = File(newDraftDir, "${migratedPath.hashCode()}.draft")
        )
    }

/** The supplied scope and every public method must be used on the main thread. */
@MainThread
internal class EditorSnapshotCoordinator(
    private val scope: CoroutineScope
) {
    private class PendingSnapshot(
        val snapshot: () -> String,
        val publish: (String) -> Unit,
        var job: Job? = null
    )

    private val pendingByPath = linkedMapOf<String, PendingSnapshot>()

    @MainThread
    fun submit(
        path: String,
        snapshot: () -> String,
        publish: (String) -> Unit
    ) {
        pendingByPath.remove(path)?.job?.cancel()
        val pending = PendingSnapshot(snapshot, publish)
        pendingByPath[path] = pending
        pending.job = scope.launch {
            try {
                delay(200)
                val text = pending.snapshot()
                if (pendingByPath[path] !== pending || !currentCoroutineContext().isActive) return@launch
                pending.publish(text)
            } finally {
                if (pendingByPath[path] === pending) pendingByPath.remove(path)
            }
        }
    }

    @MainThread
    fun cancel(path: String) {
        pendingByPath.remove(path)?.job?.cancel()
    }

    @MainThread
    fun cancelAll() {
        val pending = pendingByPath.values.toList()
        pendingByPath.clear()
        pending.forEach { it.job?.cancel() }
    }

    @MainThread
    fun flush(path: String) {
        val pending = pendingByPath.remove(path) ?: return
        pending.job?.cancel()
        runCatching { pending.publish(pending.snapshot()) }
    }

    @MainThread
    fun flushAll() {
        val pending = pendingByPath.values.toList()
        pendingByPath.clear()
        pending.forEach { it.job?.cancel() }
        pending.forEach { request -> runCatching { request.publish(request.snapshot()) } }
    }
}
