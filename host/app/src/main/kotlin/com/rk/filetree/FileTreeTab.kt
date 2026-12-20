package com.rk.filetree

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rk.drawer.DrawerTab
import com.rk.file.FileObject
import com.rk.icons.Icon
import com.rk.resources.drawables

/**
 * 文件树侧栏标签页。
 *
 * 上游 `core/main/.../filetree/FileTreeTab.kt` 在 [Content] 里渲染整棵文件树；
 * VDS 的文件树是 `EditorScreen` 内的 `FileTreePanel`（`EditorFileTree.kt`），
 * 已经承担了渲染职责。因此这里只保留类型与 [root]，
 * 供命令系统判定「当前侧栏是否为文件树」（`global.search_file_folder` 的 `isEnabled`）。
 *
 * [Content] 留空是有意为之：渲染由 VDS 自己的 `FileTreePanel` 完成，
 * 若在此重复实现会出现两套并存的文件树 UI。
 */
class FileTreeTab(val root: FileObject) : DrawerTab() {
    @Composable
    override fun Content(modifier: Modifier) {
        // 渲染由 EditorScreen 的 FileTreePanel 负责，见类文档。
    }

    override fun getName(): String = root.getName()

    override fun getIcon(): Icon = Icon.ResourceIcon(drawables.folder)

    override fun equals(other: Any?): Boolean = this === other || (other is FileTreeTab && root == other.root)

    override fun hashCode(): Int = root.hashCode()
}
