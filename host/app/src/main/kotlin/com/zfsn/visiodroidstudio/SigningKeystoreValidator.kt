package com.zfsn.visiodroidstudio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.util.Arrays

object SigningKeystoreValidator {
    val supportedFormats = listOf("PKCS12", "JKS", "BKS")

    private val supportedExtensions = setOf("jks", "keystore", "p12", "pfx", "bks")

    data class Loaded(val format: String, val keyStore: KeyStore)

    /**
     * 校验用户选择的文件是否可能是密钥库。
     * 返回 null 表示通过；否则返回可直接展示给用户的错误信息。
     * 只检查扩展名与文件头，不读取密码、不尝试解密。
     */
    fun validatePickedFile(context: Context, uri: Uri): String? {
        val displayName = queryDisplayName(context, uri)
        val extension = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (extension !in supportedExtensions) {
            return "不支持的文件类型：${displayName ?: uri.lastPathSegment ?: "未知文件"}。\n" +
                "请选择 JKS/PKCS12/BKS 密钥库：.jks、.keystore、.p12、.pfx、.bks"
        }
        val head = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8)
                val count = input.read(buffer)
                if (count <= 0) null else buffer.copyOf(count)
            }
        }.getOrNull() ?: return "无法读取所选文件，请重新选择"
        val detected = detectFormat(head)
            ?: return "文件内容不是有效的密钥库：${displayName ?: "所选文件"}\n" +
                "请重新导出为 JKS/PKCS12/BKS 后再选择"
        return null
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

    private fun detectFormat(head: ByteArray): String? {
        if (head.size >= 4) {
            val magic = head.copyOf(4).fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 0xff) }
            when (magic) {
                0xFEEDFEEDL -> return "JKS"
                1L, 2L -> return "BKS"
            }
        }
        // PKCS#12 是 DER 编码的 ASN.1 SEQUENCE，首字节固定为 0x30。
        if (head.isNotEmpty() && (head[0].toInt() and 0xff) == 0x30) return "PKCS12"
        return null
    }

    fun load(file: File, storePassword: String): Loaded {
        val storeChars = storePassword.toCharArray()
        try {
            return formatCandidates(file).firstNotNullOfOrNull { format ->
                runCatching {
                    val store = KeyStore.getInstance(format)
                    file.inputStream().use { store.load(it, storeChars) }
                    Loaded(format, store)
                }.getOrNull()
            } ?: throw IllegalArgumentException("无法加载自定义 Keystore，请检查 PKCS12/JKS/BKS 格式和 store password")
        } finally {
            Arrays.fill(storeChars, '\u0000')
        }
    }

    fun validate(file: File, storePassword: String, alias: String, keyPassword: String): String {
        val keyChars = keyPassword.toCharArray()
        try {
            val loaded = load(file, storePassword)
            val key = runCatching { loaded.keyStore.getKey(alias, keyChars) }.getOrNull()
            require(key is PrivateKey) { "无法读取自定义签名私钥，请检查 alias 和 key password" }
            requireNotNull(loaded.keyStore.getCertificate(alias)) { "自定义签名 alias 缺少证书" }
            return loaded.format
        } finally {
            Arrays.fill(keyChars, '\u0000')
        }
    }

    private fun formatCandidates(file: File): List<String> {
        val prefix = file.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
        val magic = prefix.fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 0xff) }
        val preferred = when (magic) {
            0xFEEDFEEDL -> "JKS"
            1L, 2L -> "BKS"
            else -> "PKCS12"
        }
        return listOf(preferred) + supportedFormats.filterNot { it == preferred }
    }
}
