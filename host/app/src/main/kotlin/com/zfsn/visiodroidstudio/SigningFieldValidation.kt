package com.zfsn.visiodroidstudio

data class ValidatedSigningFields(
    val alias: String,
    val storePassword: String,
    val keyPassword: String
)

fun validateCustomSigningFields(
    enabled: Boolean,
    hasKeystore: Boolean,
    alias: String,
    storePassword: String,
    keyPassword: String
): ValidatedSigningFields? {
    if (!enabled) return null
    require(hasKeystore) { "自定义签名缺少 Keystore 文件" }
    require(alias.isNotBlank()) { "自定义签名缺少 Keystore alias" }
    require(storePassword.isNotEmpty()) { "自定义签名缺少 store password" }
    require(keyPassword.isNotEmpty()) { "自定义签名缺少 key password" }
    return ValidatedSigningFields(alias, storePassword, keyPassword)
}
