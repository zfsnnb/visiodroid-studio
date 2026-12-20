package com.rk.components

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 全局对话框开关。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../components/GlobalToolbarActions.kt` 中的
 * `GlobalDialogs` 对象。上游的 `GlobalToolbarActions` Composable 依赖 Drawer 的
 * Tab 模型与 `MainActivity` 的 fileManager，VDS 未移植，故只保留这三个状态。
 *
 * 由 `EditorScreen` 观察并驱动对应的 VDS 对话框：
 *
 * | 状态 | 对应 VDS 行为 |
 * | --- | --- |
 * | [addDialog] | 新建文件/目录对话框（`showCreateDialog`） |
 * | [fileSearchDialog] | 文件与目录搜索 |
 * | [codeSearchDialog] | 全项目代码搜索 |
 */
object GlobalDialogs {
    val addDialog = MutableStateFlow(false)

    val fileSearchDialog = MutableStateFlow(false)

    val codeSearchDialog = MutableStateFlow(false)
}
