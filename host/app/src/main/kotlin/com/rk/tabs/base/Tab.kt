package com.rk.tabs.base

import com.rk.file.FileObject

/**
 * 标签页抽象。
 *
 * Xed-Editor 的编辑器是「Tab 对象模型」（`MainViewModel.tabs: List<Tab>`），
 * VDS 的编辑器是 `EditorScreen.kt` 内的 `mutableStateMapOf<String, CodeEditor>` 实例池。
 * 本类型只保留 LSP 代码实际依赖的最小契约（`file`），由 [com.rk.tabs.editor.EditorTab]
 * 把 VDS 的实例池桥接成上游期望的形态。
 */
abstract class Tab {
    open val file: FileObject? = null
}
