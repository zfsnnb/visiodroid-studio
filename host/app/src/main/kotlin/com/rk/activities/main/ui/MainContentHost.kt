package com.rk.activities.main.ui

import androidx.compose.material3.SnackbarHostState
import java.lang.ref.WeakReference

/**
 * 主界面（编辑器）的 SnackbarHostState 全局引用。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../activities/main/ui/MainContentHost.kt:52`。
 * LSP 用它在编辑器界面提示「服务器未安装 / 有更新 / 连接失败」。
 * 由 `EditorScreen` 在挂载时写入。
 */
var snackbarHostStateRef: WeakReference<SnackbarHostState?> = WeakReference(null)
