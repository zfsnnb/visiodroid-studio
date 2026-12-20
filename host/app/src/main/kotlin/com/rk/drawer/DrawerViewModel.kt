package com.rk.drawer

import com.rk.file.FileObject
import com.rk.filetree.FileTreeTab

/**
 * 侧栏状态门面。
 *
 * 上游 `core/main/.../drawer/DrawerViewModel.kt` 是一个 `androidx.lifecycle.ViewModel`，
 * 用 StateFlow 维护 `drawerTabs` / `serviceTabs` 及当前选中项，并自行渲染整棵文件树。
 * VDS 的侧栏是 `EditorScreen` 内的 `ModalNavigationDrawer` + `FileTreePanel`，
 * 因此这里退化为进程内单例，只保留命令系统实际需要的成员：
 *
 * - [currentDrawerTab]：`global.search_file_folder` / `global.search_code` 的可用性判定
 * - [drawerTabs]：已打开的项目根目录
 *
 * 由 `EditorScreen` 在项目根目录变化时调用 [setFileTreeRoot] 同步。
 */
class DrawerViewModel {
    private val tabs = mutableListOf<DrawerTab>()

    private var currentIndex: Int = 0

    val drawerTabs: List<DrawerTab>
        get() = tabs.toList()

    val currentDrawerTab: DrawerTab?
        get() = tabs.getOrNull(currentIndex)

    /** 打开（或切换到）以 [fileObject] 为根的文件树侧栏。 */
    fun setFileTreeRoot(fileObject: FileObject) {
        val existing = tabs.indexOfFirst { it is FileTreeTab && it.root == fileObject }
        if (existing >= 0) {
            currentIndex = existing
            return
        }
        tabs += FileTreeTab(fileObject)
        currentIndex = tabs.lastIndex
    }

    fun clear() {
        tabs.clear()
        currentIndex = 0
    }

    companion object {
        /** 全局实例。上游通过 `MainActivity.instance!!.drawerViewModel` 访问。 */
        val instance: DrawerViewModel by lazy { DrawerViewModel() }
    }
}
