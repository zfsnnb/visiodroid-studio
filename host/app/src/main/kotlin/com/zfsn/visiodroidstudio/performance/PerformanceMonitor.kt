package com.zfsn.visiodroidstudio.performance

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import com.zfsn.visiodroidstudio.OverlayKeepAliveService
import com.zfsn.visiodroidstudio.KeepAliveHelper
import java.io.File

data class PerformanceSample(
    val timestampMs: Long,
    val fps: Float,
    val frameTimeMs: Float?,
    val memoryMb: Float? = null
)

class PerformanceSampleRepository(private val maxSamples: Int = 120) {
    private val samples = ArrayDeque<PerformanceSample>()

    @Synchronized
    fun add(sample: PerformanceSample) {
        samples += sample
        while (samples.size > maxSamples) samples.removeAt(0)
    }

    @Synchronized
    fun snapshot(): List<PerformanceSample> = samples.toList()

    @Synchronized
    fun clear() = samples.clear()
}

class PerformanceMonitor(
    private val context: Context,
    private val projectDir: File,
    val repository: PerformanceSampleRepository = PerformanceSampleRepository()
) {
    private val appContext = context.applicationContext
    private var chartWindow: PerformanceOverlayWindowManager? = null
    private var capsuleWindow: PerformanceOverlayWindowManager? = null
    private var pendingMode: String? = null
    private val windowOwnership = PerformanceWindowOwnershipState()
    fun recordFrame(
        frameTimeMs: Float?,
        timestampMs: Long = System.currentTimeMillis(),
        memoryMb: Float? = null
    ) {
        val validFrameTime = frameTimeMs?.takeIf { it > 0f }
        val fps = validFrameTime?.let { 1000f / it } ?: 0f
        repository.add(PerformanceSample(timestampMs, fps, validFrameTime, memoryMb?.takeIf { it > 0f }))
        val snapshot = repository.snapshot()
        chartWindow?.update(snapshot)
        capsuleWindow?.update(snapshot)
    }
    fun openCapsule(): Result<Unit> {
        val manager = capsuleWindow ?: PerformanceOverlayWindowManager(appContext) { onWindowClosed("capsule") }
            .also { capsuleWindow = it }
        if (!manager.hasPermission()) {
            pendingMode = "capsule"
            openPermissionSettings()
            return Result.failure(IllegalStateException("悬浮窗权限未开启"))
        }
        manager.update(repository.snapshot())
        return manager.showCapsule().onSuccess {
            if (windowOwnership.opened(PerformanceWindowMode.CAPSULE)) KeepAliveScope.acquire(appContext)
        }
    }

    fun openChart(baseUrl: String = "file:///android_asset/", chartUrl: String = "performance-overlay/index.html"): Result<Unit> {
        val manager = chartWindow ?: PerformanceOverlayWindowManager(appContext) { onWindowClosed("chart") }
            .also { chartWindow = it }
        if (!manager.hasPermission()) {
            pendingMode = "chart"
            openPermissionSettings()
            return Result.failure(IllegalStateException("悬浮窗权限未开启"))
        }
        manager.update(repository.snapshot())
        return manager.showChart().onSuccess {
            if (windowOwnership.opened(PerformanceWindowMode.CHART)) KeepAliveScope.acquire(appContext)
        }
    }
    fun onLifecycleEvent(event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_RESUME && pendingMode != null && Settings.canDrawOverlays(appContext)) {
            val mode = pendingMode
            pendingMode = null
            if (mode == "capsule") openCapsule() else openChart()
        }
    }
    fun closeChart() {
        chartWindow?.close()
        chartWindow = null
    }

    fun closeAll() {
        pendingMode = null
        chartWindow?.close()
        capsuleWindow?.close()
        chartWindow = null
        capsuleWindow = null
        if (windowOwnership.closeAll()) KeepAliveScope.release(appContext)
    }
    fun samplingContinuesWhenPanelClosed(): Boolean = repository.snapshot().isNotEmpty()

    private fun openPermissionSettings() {
        appContext.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${appContext.packageName}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun onWindowClosed(mode: String) {
        val windowMode = if (mode == "chart") PerformanceWindowMode.CHART else PerformanceWindowMode.CAPSULE
        if (windowOwnership.closed(windowMode)) KeepAliveScope.release(appContext)
    }
}

internal enum class PerformanceWindowMode { CAPSULE, CHART }

internal class PerformanceWindowOwnershipState {
    var isCapsuleOpen = false
        private set
    var isChartOpen = false
        private set
    var hasLease = false
        private set

    fun opened(mode: PerformanceWindowMode): Boolean {
        if (mode == PerformanceWindowMode.CAPSULE) isCapsuleOpen = true else isChartOpen = true
        if (hasLease) return false
        hasLease = true
        return true
    }

    fun closed(mode: PerformanceWindowMode): Boolean {
        if (mode == PerformanceWindowMode.CAPSULE) isCapsuleOpen = false else isChartOpen = false
        if (isCapsuleOpen || isChartOpen || !hasLease) return false
        hasLease = false
        return true
    }

    fun closeAll(): Boolean {
        isCapsuleOpen = false
        isChartOpen = false
        if (!hasLease) return false
        hasLease = false
        return true
    }
}

private object KeepAliveScope {
    private val ownership = PerformanceKeepAliveOwnership.shared

    fun acquire(context: Context) {
        if (ownership.acquire() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context))) {
            runCatching { context.startService(Intent(context, OverlayKeepAliveService::class.java)) }
        }
    }

    fun release(context: Context) {
        if (ownership.release(KeepAliveHelper.isOverlayKeepAliveEnabled(context))) {
            runCatching {
                context.startService(Intent(context, OverlayKeepAliveService::class.java).apply {
                    action = OverlayKeepAliveService.ACTION_STOP
                })
            }
        }
    }
}

internal class PerformanceKeepAliveOwnership {
    private var leases = 0

    @Synchronized
    fun acquire(): Boolean {
        leases++
        return leases == 1
    }

    @Synchronized
    fun release(globalEnabled: Boolean): Boolean {
        if (leases == 0) return false
        leases--
        return leases == 0 && !globalEnabled
    }

    @Synchronized
    fun canStopForGlobalDisable(): Boolean = leases == 0

    fun runIfGlobalDisableCanStop(stop: () -> Unit): Boolean = synchronized(this) {
        if (leases != 0) return@synchronized false
        stop()
        true
    }

    companion object {
        val shared = PerformanceKeepAliveOwnership()
    }
}
