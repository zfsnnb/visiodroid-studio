package com.zfsn.visiodroidstudio.ui.editor.plugin

/**
 * 编辑器与插件之间的最小桥接层。
 *
 * 插件脚本运行在 Rhino 后台线程，所有方法都必须由宿主切回主线程执行，
 * 因此这里只暴露读取/替换当前文档的简单操作，不做任何 UI 渲染。
 */
interface PluginEditorHost {
    fun currentFilePath(): String?
    fun currentFileText(): String?
    fun currentSelection(): String?
    fun setCurrentFileText(text: String): Boolean
    fun insertText(text: String): Boolean
    fun replaceSelection(text: String): Boolean
}