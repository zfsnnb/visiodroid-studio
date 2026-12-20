package com.zfsn.visiodroidstudio.ads

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 开源版：广告运行时占位实现。
 *
 * 本工程不包含任何广告 SDK（穿山甲 / 优量汇 / 百度 / 快手 / 聚合），
 * 所有调用均为空操作，界面入口保持可用但不会展示广告。
 */

data class AdsSupportStats(
    val viewCount: Int = 0,
    val virtualAmount: String = "0.00",
)

data class RewardedAdEvent(
    val challengeId: String,
    val deviceId: String,
    val generation: Long,
    val anonymous: Boolean = false,
)

sealed interface RewardedAdResult {
    data class Verified(val event: RewardedAdEvent) : RewardedAdResult
    data class Failed(val message: String) : RewardedAdResult
    data object ClosedWithoutReward : RewardedAdResult
}

object AdsRuntime {
    private val mutablePolicy = MutableStateFlow(AdsPolicy.safeDefault())
    val policy: StateFlow<AdsPolicy> = mutablePolicy

    private val mutableGlobalSupport = MutableStateFlow(AdsSupportStats())
    val globalSupport: StateFlow<AdsSupportStats> = mutableGlobalSupport

    fun update(context: Context) = Unit

    fun requestSplash(activity: Activity): Boolean = false

    fun requestBanner(activity: Activity, container: ViewGroup, onLoaded: () -> Unit): Boolean {
        onLoaded()
        return false
    }

    fun clearBanner() = Unit

    fun tryShowPending(activity: Activity): Boolean = false

    fun onBuildSucceeded(isCompilePackaging: Boolean) = Unit

    suspend fun requestRewarded(activity: Activity, onResult: (RewardedAdResult) -> Unit): Boolean {
        onResult(RewardedAdResult.Failed("开源版未集成广告服务"))
        return false
    }

    fun supportViews(): Int = 0

    fun supportAmount(): String = "0.00"

    fun refreshGlobalSupport() = Unit

    fun destroy() = Unit
}
