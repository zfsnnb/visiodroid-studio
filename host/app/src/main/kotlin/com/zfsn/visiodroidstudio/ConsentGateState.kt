package com.zfsn.visiodroidstudio

const val CURRENT_CONSENT_VERSION = 3
const val REQUIRED_CONSENT_READ_MILLIS = 8_000L

fun hasReachedPolicyBottom(
    scrollValue: Int,
    maxScrollValue: Int,
    layoutReady: Boolean
): Boolean = layoutReady && (maxScrollValue == 0 || scrollValue >= maxScrollValue)

data class ConsentGateState(
    val foregroundReadMillis: Long = 0L,
    val reachedBottom: Boolean = false,
    val isForeground: Boolean = true,
    val isPersisting: Boolean = false,
    val consentGranted: Boolean = false,
    val errorMessage: String? = null
) {
    val canAgree: Boolean
        get() = foregroundReadMillis >= REQUIRED_CONSENT_READ_MILLIS && reachedBottom && !isPersisting

    fun onForegroundElapsed(elapsedMillis: Long): ConsentGateState = if (isForeground) {
        copy(foregroundReadMillis = (foregroundReadMillis + elapsedMillis).coerceAtMost(REQUIRED_CONSENT_READ_MILLIS))
    } else {
        this
    }

    fun onScrollChanged(reachedBottom: Boolean): ConsentGateState = copy(reachedBottom = reachedBottom)

    fun onForegroundChanged(isForeground: Boolean): ConsentGateState = copy(isForeground = isForeground)

    fun onPersistStarted(): ConsentGateState = copy(isPersisting = true, errorMessage = null)

    fun onPersistResult(success: Boolean): ConsentGateState = copy(
        isPersisting = false,
        consentGranted = success,
        errorMessage = if (success) null else "协议同意状态保存失败，请重试"
    )

    companion object {
        fun requiresConsent(acceptedVersion: Int, currentVersion: Int): Boolean = acceptedVersion < currentVersion
    }
}
