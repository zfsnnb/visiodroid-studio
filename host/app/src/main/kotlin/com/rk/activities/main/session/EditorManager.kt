package com.rk.activities.main.session

import com.rk.activities.main.MainViewModel
import com.rk.file.FileObject
import com.rk.tabs.editor.EditorTab
import io.github.rosemoe.sora.event.SelectionChangeEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 打开文件并跳转到指定位置。
 *
 * 结构与 Xed-Editor `core/main/.../activities/main/session/EditorManager.kt` 的
 * `jumpToPosition` 一致：先确保目标文件已打开，等待内容渲染完成，再设置选区并滚动到可见区。
 * 打开动作本身由 `EditorScreen` 通过 [MainViewModel.openFileHandler] 注入。
 */
class EditorManager(private val viewModel: MainViewModel) {

    val tabs: List<EditorTab>
        get() = viewModel.editorTabs

    suspend fun openFile(fileObject: FileObject, projectRoot: FileObject? = null) {
        val handler = viewModel.openFileHandler ?: return
        withContext(Dispatchers.Main) { handler(fileObject, projectRoot) }
    }

    suspend fun jumpToPosition(
        file: FileObject,
        projectRoot: FileObject? = null,
        lineStart: Int,
        charStart: Int,
        lineEnd: Int,
        charEnd: Int,
    ) {
        openFile(file, projectRoot)

        val targetTab =
            withTimeoutOrNull(JUMP_OPEN_TIMEOUT_MS) {
                var tab: EditorTab? = null
                while (tab == null) {
                    tab = viewModel.editorTabs.find { it.file?.getAbsolutePath() == file.getAbsolutePath() }
                    if (tab == null) kotlinx.coroutines.delay(POLL_INTERVAL_MS)
                }
                tab
            } ?: return

        // Wait until editor content is rendered
        withTimeoutOrNull(JUMP_RENDER_TIMEOUT_MS) { targetTab.editorState.contentRendered.await() } ?: return

        withContext(Dispatchers.Main) {
            targetTab.editorState.editor
                .get()
                ?.setSelectionRegion(lineStart, charStart, lineEnd, charEnd, SelectionChangeEvent.CAUSE_SEARCH)

            targetTab.editorState.editor.get()?.ensureSelectionVisible()
        }
    }

    private companion object {
        const val JUMP_OPEN_TIMEOUT_MS = 5_000L
        const val JUMP_RENDER_TIMEOUT_MS = 5_000L
        const val POLL_INTERVAL_MS = 16L
    }
}
