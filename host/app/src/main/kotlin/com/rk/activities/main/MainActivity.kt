package com.rk.activities.main

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import com.rk.VdsTerminalAdapter

/**
 * Xed-Editor `MainActivity` 的适配桩。
 *
 * LSP 代码用 `MainActivity.instance` 做两件事：
 * 1. 作为 [android.content.Context] 构造 Intent 并 `startActivity`（连接失败 snackbar 的深链跳转）
 * 2. 取 `viewModel` 以枚举打开的编辑器标签页
 *
 * VDS 的 Activity 是 `com.zfsn.visiodroidstudio.MainActivity`，通过
 * [VdsTerminalAdapter.currentActivity] 获取；ViewModel 用 [MainViewModel] 的进程内单例。
 */
object MainActivity {
    /**
     * 当前活动的 Activity 句柄。
     *
     * 与上游一致，调用点使用 `instance!!`；无前台 Activity 时抛出，
     * 但所有调用点都在协程或 `runCatching` 内，不会导致崩溃。
     */
    val instance: MainActivityHandle?
        get() = VdsTerminalAdapter.currentActivity()?.let(::MainActivityHandle)
}

/**
 * 承载 Activity 与 ViewModel 的句柄。
 *
 * 继承 [ContextWrapper] 以便 LSP 代码里的 `Intent(activity, X::class.java)` 原样工作。
 */
class MainActivityHandle(private val activity: Activity) : ContextWrapper(activity) {
    val viewModel: MainViewModel
        get() = MainViewModel.instance

    override fun startActivity(intent: Intent) {
        activity.startActivity(intent)
    }

    val androidActivity: Activity
        get() = activity
}
