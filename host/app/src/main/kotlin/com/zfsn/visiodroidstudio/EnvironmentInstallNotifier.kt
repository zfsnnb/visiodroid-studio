package com.zfsn.visiodroidstudio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object EnvironmentInstallNotifier {
    private const val CHANNEL_ID = "environment_install"
    private const val NOTIFICATION_ID = 26060601

    fun showProgress(context: Context, progress: Int, step: String) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID,
                baseBuilder(context)
                    .setContentTitle("编译环境正在安装")
                    .setContentText(step.take(90))
                    .setOngoing(true)
                    .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
                    .build()
            )
        }
    }

    fun showFinished(context: Context, success: Boolean, message: String) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID,
                baseBuilder(context)
                    .setContentTitle(if (success) "编译环境安装完成" else "编译环境安装失败")
                    .setContentText(message.take(90))
                    .setOngoing(false)
                    .setProgress(0, 0, false)
                    .build()
            )
        }
    }

    private fun baseBuilder(context: Context): NotificationCompat.Builder = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOnlyAlertOnce(true)

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, "编译环境安装", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }
}
