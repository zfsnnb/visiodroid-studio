package com.zfsn.visiodroidstudio

enum class WebResourceMode {
    BUNDLED_ASSETS,
    DEX_ENCRYPTED,
    SO_ENCRYPTED;

    companion object {
        fun fromName(value: String?): WebResourceMode = values().firstOrNull {
            it.toString().equals(value, ignoreCase = true)
        } ?: BUNDLED_ASSETS
    }
}
