package com.zfsn.visiodroidstudio.nativebridge

enum class NativeModuleLanguage {
    C,
    CPP;

    companion object {
        fun fromName(value: String?): NativeModuleLanguage =
            values().firstOrNull { it.name == value?.trim() } ?: C
    }
}
