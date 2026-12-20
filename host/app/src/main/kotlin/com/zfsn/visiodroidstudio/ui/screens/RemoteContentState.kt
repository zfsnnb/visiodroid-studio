package com.zfsn.visiodroidstudio.ui.screens

sealed interface RemoteContentState<out T> {
    data object Loading : RemoteContentState<Nothing>
    data class Content<T>(val value: T, val isStale: Boolean = false) : RemoteContentState<T>
    data class Empty<T>(val value: T) : RemoteContentState<T>
    data class Error<T>(val message: String, val staleValue: T? = null) : RemoteContentState<T>
}
