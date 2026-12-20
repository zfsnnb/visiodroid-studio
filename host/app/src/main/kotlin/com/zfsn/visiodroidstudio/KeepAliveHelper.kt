package com.zfsn.visiodroidstudio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.zfsn.visiodroidstudio.performance.PerformanceKeepAliveOwnership
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository

object KeepAliveHelper {
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canDrawOverlays(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openOverlaySettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun isOverlayKeepAliveEnabled(context: Context): Boolean =
        context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getBoolean("overlay_keep_alive_enabled", SettingsDefaults.OVERLAY_KEEP_ALIVE_ENABLED)

    fun setOverlayKeepAliveEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean("overlay_keep_alive_enabled", enabled) }
        if (enabled) startOverlayKeepAlive(context) else stopOverlayKeepAlive(context)
    }

    fun startOverlayKeepAlive(context: Context) {
        if (!canDrawOverlays(context)) return
        context.startService(Intent(context, OverlayKeepAliveService::class.java))
    }

    fun stopOverlayKeepAlive(context: Context) {
        PerformanceKeepAliveOwnership.shared.runIfGlobalDisableCanStop {
            context.startService(Intent(context, OverlayKeepAliveService::class.java).apply {
                action = OverlayKeepAliveService.ACTION_STOP
            })
        }
    }
}
