package com.zfsn.visiodroidstudio.ui.editor

enum class EditorMenuGroup(val label: String) {
    EDIT("编辑"),
    INTELLIGENCE("智能"),
    PROJECT("项目"),
    TOOLS("工具")
}

fun editorTopBarStatusLabel(
    isEditableTextFile: Boolean,
    fileExtension: String,
    dirty: Boolean = false,
    diagnosticCount: Int = 0
): String {
    val type = fileExtension.ifBlank { "Text" }.uppercase()
    if (!isEditableTextFile) return "$type 预览"
    val problemState = if (diagnosticCount > 0) "$diagnosticCount 问题" else null
    return listOf(type, problemState, "未保存".takeIf { dirty }).filterNotNull().joinToString(" · ")
}
