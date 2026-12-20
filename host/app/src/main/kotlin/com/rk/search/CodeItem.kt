package com.rk.search

import com.rk.file.FileObject
import com.rk.search.utils.Snippet

/**
 * 代码位置条目，用于「跳转定义 / 查找引用」出现多个结果时的选择列表。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../search/CodeItemRow.kt` 的 `CodeItem`。
 */
data class CodeItem(
    val snippet: Snippet,
    val file: FileObject,
    val isHidden: Boolean = false,
    val line: Int,
    val column: Int,
    val isOpen: Boolean = false,
    val onClick: () -> Unit,
)
