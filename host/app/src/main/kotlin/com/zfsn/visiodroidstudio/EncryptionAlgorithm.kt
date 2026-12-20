package com.zfsn.visiodroidstudio

/**
 * 加密算法枚举
 *
 * 兼容旧项目的同时，增加更稳妥的 GCM 方案。
 */
enum class EncryptionAlgorithm(val displayName: String, val description: String) {
    AES_256_CBC("AES-256-CBC", "兼容旧项目的 CBC 方案"),
    AES_128_GCM("AES-128-GCM", "认证加密，适合小体积文本"),
    AES_256_GCM("AES-256-GCM", "推荐：逐文件随机 IV 的认证加密"),
    AES_256_GCM_COMPRESSED("AES-256-GCM + 压缩", "先压缩再加密，适合 HTML/CSS/JS"),
    RSA_2048("RSA-2048", "保留兼容项，实际文件加密不推荐"),
    RSA_4096("RSA-4096", "保留兼容项，实际文件加密不推荐"),
    DES_3("3DES", "旧项目兼容项，不建议继续使用")
}
