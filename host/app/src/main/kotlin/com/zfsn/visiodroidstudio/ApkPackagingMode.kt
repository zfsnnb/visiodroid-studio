package com.zfsn.visiodroidstudio

enum class ApkPackagingMode {
    SHELL,
    COMPILE;

    companion object {
        fun fromName(value: String?): ApkPackagingMode = values().firstOrNull {
            it.toString().equals(value, ignoreCase = true)
        } ?: COMPILE
    }
}
