package com.zfsn.visiodroidstudio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 开源版：账号与在线状态占位实现。
 *
 * 开源版不包含登录、注册、会员、积分、签到、邀请、云备份、排行榜与心跳上报，
 * 所有接口均为本地空实现，`isLoggedIn` 恒为 false，不访问任何网络。
 */

data class RestrictionState(
    val banned: Boolean = false,
    val forceLogout: Boolean = false,
    val allowEditor: Boolean = true,
    val allowRegister: Boolean = true,
    val reason: String = "",
    val appealQq: String = "",
    val scope: String = "none",
    val bannedUntil: Long = 0L,
    val updatedAt: Long = 0L,
)

object SessionRestrictionManager {
    private val _state = MutableStateFlow(RestrictionState())
    val state: StateFlow<RestrictionState> = _state.asStateFlow()

    fun bootstrap(context: Context): RestrictionState = _state.value

    fun current(): RestrictionState = _state.value

    fun persist(context: Context, restriction: RestrictionState) {
        _state.value = restriction
    }

    fun clear(context: Context) {
        _state.value = RestrictionState()
    }
}

object UserAuthManager {

    data class BetaStatus(
        val status: String = "not_logged_in",
        val optIn: Boolean = false,
        val eligible: Boolean = false,
        val eligibilityMessage: String = "",
    )

    fun isLoggedIn(context: Context): Boolean = false

    fun getUsername(context: Context): String = ""

    fun getToken(context: Context): String = ""

    fun getAccountId(context: Context): String = ""

    fun getDeviceId(context: Context): String = ""

    fun getQQ(context: Context): String = ""

    fun getNickname(context: Context): String = ""

    fun getLevel(context: Context): String = ""

    fun getEmail(context: Context): String = ""

    fun saveQQ(context: Context, qq: String) = Unit

    fun logout(context: Context) = Unit

    fun markEditorSessionStart(context: Context) = Unit

    fun updateAccountId(context: Context, accountId: String) = Unit

    fun saveSession(context: Context, username: String, token: String, accountId: String) = Unit

    fun updateTokensAfterRefresh(context: Context, accessToken: String, refreshToken: String, accountId: String) = Unit

    fun getRestriction(context: Context): RestrictionState = RestrictionState()

    fun bootstrapRestriction(context: Context): RestrictionState = RestrictionState()

    val restrictionFlow: StateFlow<RestrictionState> = SessionRestrictionManager.state

    suspend fun refreshRestrictionFromServer(context: Context): RestrictionState? = null

    suspend fun flushEditorSession(context: Context) = Unit

    suspend fun recordTaskEvent(context: Context, event: String, increment: Int = 1): Boolean = false

    suspend fun notifyEditorOpen(context: Context) = Unit

    suspend fun notifyEditorClose(context: Context) = Unit

    suspend fun keepEditorOnline(context: Context) = Unit

    suspend fun notifyAppForeground(context: Context) = Unit

    suspend fun keepAppOnline(context: Context) = Unit

    suspend fun notifyAppBackground(context: Context) = Unit

    suspend fun fetchBetaStatus(context: Context): BetaStatus = BetaStatus()

    suspend fun setBetaOptIn(context: Context, optIn: Boolean): Pair<Boolean, String> =
        false to "开源版未提供内测通道"

    suspend fun applyForBeta(context: Context, reason: String): Pair<String?, String> =
        null to "开源版未提供内测通道"

    suspend fun fetchNextResetAt(): Long = 0L

    fun loadCachedLeaderboard(context: Context): Any? = null

    fun saveCachedLeaderboard(context: Context, json: org.json.JSONObject) = Unit
}

/** 开源版：网络调用包装（空实现，不发起请求）。 */
suspend inline fun runCatchingNetwork(crossinline block: suspend () -> Unit) {
    runCatching { block() }
}

/** 开源版：统计上报占位。 */
object YunJuStatsManager {
    fun addStartup() = Unit
    fun record(event: String) = Unit
}
