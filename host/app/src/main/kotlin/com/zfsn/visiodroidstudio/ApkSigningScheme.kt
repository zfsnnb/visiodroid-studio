package com.zfsn.visiodroidstudio

import android.os.Build

enum class ApkSigningScheme(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    V1_V2(
        displayName = "V1 + V2（标准兼容）",
        shortName = "V1+V2",
        description = "最低兼容组合，适用于所有 Android 版本"
    ),
    V1_V2_V3(
        displayName = "V1 + V2 + V3（增强安全）",
        shortName = "V1+V2+V3",
        description = "Android 9.0+ 支持，提供更高签名安全性"
    );

    val v1: Boolean get() = true
    val presetV2: Boolean get() = true
    val presetV3: Boolean get() = this == V1_V2_V3

    companion object {
        fun fromName(name: String?): ApkSigningScheme =
            values().find { it.name == name } ?: getRecommended()

        fun getRecommended(): ApkSigningScheme = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> V1_V2_V3
            else -> V1_V2
        }

        fun getRecommendedReason(): String = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                "当前设备 Android ${Build.VERSION.RELEASE}，支持 V3 签名"
            else ->
                "当前设备 Android ${Build.VERSION.RELEASE}，推荐标准兼容组合"
        }
    }
}
