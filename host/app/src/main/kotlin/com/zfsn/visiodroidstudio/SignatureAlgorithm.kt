package com.zfsn.visiodroidstudio

/**
 * 签名算法枚举（符合市场规范）
 */
enum class SignatureAlgorithm(val displayName: String, val description: String) {
    SHA256withRSA("SHA256withRSA", "SHA-256哈希算法 + RSA加密，Android推荐标准"),
    SHA1withRSA("SHA1withRSA", "SHA-1哈希算法 + RSA加密，旧版兼容"),
    SHA512withRSA("SHA512withRSA", "SHA-512哈希算法 + RSA加密，最高安全性"),
    SHA256withECDSA("SHA256withECDSA", "SHA-256哈希算法 + ECDSA加密，高效安全"),
    SHA512withECDSA("SHA512withECDSA", "SHA-512哈希算法 + ECDSA加密，最高安全级别")
}
