package com.zfsn.visiodroidstudio.baselineprofile

import android.os.Build

internal fun requireArm64Target() {
    check(Build.VERSION.SDK_INT >= MIN_PROFILE_API) {
        "Baseline Profile requires API $MIN_PROFILE_API or newer; found API ${Build.VERSION.SDK_INT}"
    }
    check(Build.SUPPORTED_ABIS.firstOrNull() == REQUIRED_ABI) {
        "Baseline Profile requires a connected $REQUIRED_ABI device; found ${Build.SUPPORTED_ABIS.joinToString()}"
    }
}

internal const val REQUIRED_ABI = "arm64-v8a"
internal const val MIN_PROFILE_API = 28
