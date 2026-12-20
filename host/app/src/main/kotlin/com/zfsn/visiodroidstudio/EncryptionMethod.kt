package com.zfsn.visiodroidstudio

/**
 * 加密方式枚举
 */
enum class EncryptionMethod(val displayName: String) {
    AES("AES"),
    GCM("GCM"),
    HYBRID("HYBRID"),
    BUNDLE("BUNDLE"),
    RSA("RSA"),
    DES("DES")
}
