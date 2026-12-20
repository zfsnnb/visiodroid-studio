package com.zfsn.visiodroidstudio

import android.app.ActivityManager
import android.content.Context

/**
 * 构建堆策略：决定 Gradle / R8 的 JVM 堆上限（-Xmx）。
 *
 * 背景：设备本地编译把 Gradle 直接跑在手机上，堆上限长期固定 1536 MB。
 * Release 打包的 R8 阶段峰值内存明显高于 Debug，堆不够时构建 JVM 会被系统
 * 回收，日志表现为「Gradle 输出读取已中断：read interrupted by close() on
 * another thread」或退出码 137，看起来像日志读取 bug，实际是内存问题。
 *
 * 策略：
 * 1. 推荐值按整机内存推算（约 35%），256 MB 对齐，区间 [1536, 4096]；
 * 2. 输入上限按整机内存的 50% 兜底，避免在小内存机型上把系统拖死；
 * 3. 升级时若用户仍停留在旧默认值 1536，自动抬到推荐值（只做一次）。
 */
object BuildHeapAdvisor {

    const val PREFS_NAME = "apk_build_settings"
    const val KEY_MEMORY_LIMIT_MB = "memory_limit_mb"
    const val KEY_HEAP_POLICY_VERSION = "heap_policy_version"
    const val HEAP_POLICY_VERSION = 2

    /** 旧版本默认值，升级迁移时的判定基准。 */
    const val LEGACY_DEFAULT_HEAP_MB = 1536

    /** 推荐值下限：低于此值 Release/R8 基本跑不完。 */
    const val RECOMMENDED_FLOOR_MB = 1536

    /** 用户手动可填的下限与硬上限。 */
    const val MIN_HEAP_MB = 1024
    const val MAX_HEAP_MB = 4096

    private const val RECOMMENDED_RAM_SHARE = 0.35
    private const val INPUT_RAM_SHARE = 0.5
    private const val HEAP_STEP_MB = 256

    fun deviceTotalRamMb(context: Context): Int = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        (info.totalMem / (1024L * 1024L)).toInt()
    }.getOrDefault(0).coerceAtLeast(0)

    fun recommendedHeapMb(context: Context): Int = recommendedHeapMbForRam(deviceTotalRamMb(context))

    fun recommendedHeapMbForRam(totalRamMb: Int): Int {
        if (totalRamMb <= 0) return LEGACY_DEFAULT_HEAP_MB
        val raw = (totalRamMb * RECOMMENDED_RAM_SHARE).toInt()
        val stepped = ((raw + HEAP_STEP_MB / 2) / HEAP_STEP_MB) * HEAP_STEP_MB
        return stepped.coerceIn(RECOMMENDED_FLOOR_MB, MAX_HEAP_MB)
    }

    fun maxAllowedHeapMb(totalRamMb: Int): Int {
        if (totalRamMb <= 0) return MAX_HEAP_MB
        val ceiling = ((totalRamMb * INPUT_RAM_SHARE).toInt() / HEAP_STEP_MB) * HEAP_STEP_MB
        return ceiling.coerceIn(MIN_HEAP_MB, MAX_HEAP_MB)
    }

    fun normalizeHeapMb(mb: Int, totalRamMb: Int): Int = mb.coerceIn(MIN_HEAP_MB, maxAllowedHeapMb(totalRamMb))

    /**
     * 读取生效的构建堆，并在策略版本落后时完成一次性迁移。
     * 迁移后立即写回，后续读取不再重复计算。
     */
    fun loadHeapMb(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val totalRamMb = deviceTotalRamMb(context)
        val stored = prefs.getInt(KEY_MEMORY_LIMIT_MB, LEGACY_DEFAULT_HEAP_MB)
        val effective = normalizeHeapMb(stored, totalRamMb)
        val policyVersion = prefs.getInt(KEY_HEAP_POLICY_VERSION, 1)
        if (policyVersion >= HEAP_POLICY_VERSION) return effective

        val migrated = if (stored <= LEGACY_DEFAULT_HEAP_MB) {
            maxOf(recommendedHeapMbForRam(totalRamMb), effective)
        } else {
            effective
        }
        prefs.edit()
            .putInt(KEY_MEMORY_LIMIT_MB, migrated)
            .putInt(KEY_HEAP_POLICY_VERSION, HEAP_POLICY_VERSION)
            .apply()
        return migrated
    }

    fun saveHeapMb(context: Context, mb: Int): Int {
        val normalized = normalizeHeapMb(mb, deviceTotalRamMb(context))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MEMORY_LIMIT_MB, normalized)
            .putInt(KEY_HEAP_POLICY_VERSION, HEAP_POLICY_VERSION)
            .apply()
        return normalized
    }
}
