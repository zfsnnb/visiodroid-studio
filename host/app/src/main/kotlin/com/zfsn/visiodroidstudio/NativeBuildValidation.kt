package com.zfsn.visiodroidstudio

internal fun validateNativeBuildMode(config: ProjectConfigData, packagingMode: ApkPackagingMode): String? =
    if (config.nativeModuleEnabled && packagingMode == ApkPackagingMode.SHELL) {
        "原生模块仅支持编译打包"
    } else {
        null
    }
