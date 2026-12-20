package com.zfsn.visiodroidstudio.encryption

import com.zfsn.visiodroidstudio.ProtectionOption
import java.io.File

/**
 * 资源保护接口（开源版占位实现）。
 *
 * 开源版不包含任何加密、密钥派生或混淆算法，`process` 仅返回空结果，
 * 打包产物保持明文；保留本对象只为维持打包流程与既有配置格式的兼容。
 */
object ProtectionProcessor {

    /** 开源版固定为 0，表示不做任何算法处理。 */
    const val ALGO_NONE: Byte = 0x00
    const val ALGO_AES_GCM: Byte = ALGO_NONE
    const val ALGO_AES_CBC_HMAC: Byte = ALGO_NONE
    const val ALGO_CHACHA20: Byte = ALGO_NONE

    const val CONFIG_CARRIER_MAGIC = "VDSOPEN"
    const val CONFIG_CARRIER_MAGIC_V4 = "VDSOPEN4"
    const val BUNDLED_ENVELOPE_VERSION = 0

    fun process(
        webDir: File,
        options: Set<ProtectionOption>,
        packageName: String,
        signingFingerprint: String,
        buildId: String
    ): ProtectionBuildResult = ProtectionBuildResult()

    fun applyConfigObfuscate(
        vdsConfig: File,
        packageName: String,
        carrierName: String = "vds_config.json",
        iterations: Int = 0,
        signingFingerprint: String? = null
    ) {
        // 不做任何配置混淆或加密
    }
}

data class ProtectionBuildResult(
    val algoId: Int = 0,
    val saltOrKeyBase64: String? = null,
    val encryptedFiles: List<String> = emptyList(),
    val fileMapping: Map<String, String> = emptyMap(),
    val usedKeyDerivation: Boolean = false,
    val junkInjection: Boolean = false,
    val sigFingerprint: String = "0".repeat(64)
)
