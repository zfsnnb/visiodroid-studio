package com.zfsn.visiodroidstudio.ui.settings

internal sealed interface SettingDestination {
    data class Anchor(val id: String) : SettingDestination
    data object Mcp : SettingDestination
    data object CloudBackup : SettingDestination
    data object Update : SettingDestination
    data object Terminal : SettingDestination
    data object Environment : SettingDestination
    data object Background : SettingDestination
    data object Privacy : SettingDestination
    data object Donate : SettingDestination
    data class SettingsRoute(val route: String) : SettingDestination
}

internal data class SettingNavigationRequest(
    val targetId: String,
    val destination: SettingDestination,
    val nonce: Long
)

internal class SettingNavigationRequestFactory {
    private var nextNonce = 0L

    fun create(targetId: String, destination: SettingDestination): SettingNavigationRequest =
        SettingNavigationRequest(targetId, destination, ++nextNonce)
}
