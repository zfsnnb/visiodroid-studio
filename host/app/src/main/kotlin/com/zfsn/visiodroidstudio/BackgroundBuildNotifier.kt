package com.zfsn.visiodroidstudio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object BackgroundBuildNotifier {
    private const val CHANNEL_ID = "background_build"
    private const val NOTIFICATION_ID = 26060602

    fun showProgress(context: Context, packagingMode: ApkPackagingMode, progress: Int, step: String) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID,
                baseBuilder(context)
                    .setContentTitle("${backgroundPackagingModeLabel(packagingMode)}进行中")
                    .setContentText(packagingNotificationText(packagingMode, step))
                    .setOngoing(true)
                    .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
                    .build()
            )
        }
    }

    fun showFinished(context: Context, packagingMode: ApkPackagingMode, success: Boolean, message: String) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID,
                baseBuilder(context)
                    .setContentTitle("${backgroundPackagingModeLabel(packagingMode)}${if (success) "完成" else "失败"}")
                    .setContentText(packagingNotificationText(packagingMode, message))
                    .setOngoing(false)
                    .setProgress(0, 0, false)
                    .build()
            )
        }
    }

    fun showCancelled(context: Context, packagingMode: ApkPackagingMode) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NOTIFICATION_ID,
                baseBuilder(context)
                    .setContentTitle("${backgroundPackagingModeLabel(packagingMode)}已中断")
                    .setContentText(packagingNotificationText(packagingMode, "后台任务已停止"))
                    .setOngoing(false)
                    .setProgress(0, 0, false)
                    .build()
            )
        }
    }

    private fun baseBuilder(context: Context): NotificationCompat.Builder = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_upload)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOnlyAlertOnce(true)

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, "后台 APK 构建", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }
}

internal fun packagingNotificationText(packagingMode: ApkPackagingMode, message: String): String =
    "${backgroundPackagingModeLabel(packagingMode)}：$message".take(90)
