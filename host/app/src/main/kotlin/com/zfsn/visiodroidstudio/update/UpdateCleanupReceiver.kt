package com.zfsn.visiodroidstudio.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 应用更新完成后清理缓存目录里的安装包，避免占用用户存储空间。
 * 新版本启动时 VisioDroidStudioApp 也会做一次兜底清理。
 */
class UpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        Thread {
            try {
                UpdateDownloadCoordinator.cleanupCachedUpdates(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
