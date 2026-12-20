package com.zfsn.visiodroidstudio.utils

import android.util.Base64
import com.zfsn.visiodroidstudio.EncryptionAlgorithm
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.KeySpec
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 加密工具类
 * 用于 Web、APK、Node.js 项目的资源加密
 *
 * 说明：
 * 1) 对外保留旧的 String/Base64 API，避免现有调用点大面积改动
 * 2) 新增资源容器格式，供壳端按文件头直接解密，避免“Base64 文本/二进制密文”混用
 */
object EncryptionUtils {

    private const val AES_ALGORITHM = "AES"
    private const val AES_CBC_PKCS5_PADDING = "AES/CBC/PKCS5Padding"
    private const val AES_GCM_NO_PADDING = "AES/GCM/NoPadding"
    private const val RSA_ALGORITHM = "RSA"
    private const val RSA_ECB_PKCS1_PADDING = "RSA/ECB/PKCS1Padding"
    private const val DES_ALGORITHM = "DES"
    private const val DES_CBC_PKCS5_PADDING = "DES/CBC/PKCS5Padding"

    private const val RESOURCE_MAGIC = 0x56445332 // VDS2
    private const val RESOURCE_VERSION: Byte = 1
    private const val RESOURCE_FLAG_COMPRESSED: Byte = 0x1
    private const val RESOURCE_ALGO_AES_GCM: Byte = 0x1

    private val secureRandom = SecureRandom()

    data class ResourcePayload(
        val extension: String,
        val compressed: Boolean,
        val plainBytes: ByteArray
    )

    /**
     * 生成 AES 密钥
     */
    fun generateAESKey(keySize: Int = 256): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(AES_ALGORITHM)
        runCatching {
            keyGenerator.init(keySize, secureRandom)
        }.getOrElse {
            keyGenerator.init(128, secureRandom)
        }
        return keyGenerator.generateKey()
    }

    /**
     * 生成随机 IV
     */
    fun generateIV(ivSize: Int = 12): ByteArray {
        val iv = ByteArray(ivSize)
        secureRandom.nextBytes(iv)
        return iv
    }

    /**
     * 生成随机字节数组
     */
    fun randomBytes(size: Int): ByteArray = ByteArray(size).also(secureRandom::nextBytes)

    /**
     * 从包名 + salt 派生 AES 密钥
     */
    fun deriveAesKey(passphrase: String, salt: ByteArray, keySize: Int = 256): SecretKey {
        // OWASP 2023: PBKDF2-HMAC-SHA256 最低 310,000 次迭代
        val spec: KeySpec = PBEKeySpec(passphrase.toCharArray(), salt, 310_000, keySize)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, AES_ALGORITHM)
    }

    /**
     * 用包名派生出来的密钥包裹主密钥，返回 Base64。
     */
    fun wrapMasterKey(
        masterKey: ByteArray,
        packageName: String,
        salt: ByteArray,
        wrapIv: ByteArray
    ): String {
        val derivedKey = deriveAesKey(packageName, salt)
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.ENCRYPT_MODE, derivedKey, GCMParameterSpec(128, wrapIv))
        return encodeBase64(cipher.doFinal(masterKey))
    }

    /**
     * 解包主密钥。
     */
    fun unwrapMasterKey(
        wrappedKeyBase64: String,
        packageName: String,
        salt: ByteArray,
        wrapIv: ByteArray
    ): ByteArray {
        val derivedKey = deriveAesKey(packageName, salt)
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.DECRYPT_MODE, derivedKey, GCMParameterSpec(128, wrapIv))
        return cipher.doFinal(decodeBase64(wrappedKeyBase64))
    }

    /**
     * AES-GCM 原始字节加密
     */
    fun encryptAesGcm(data: ByteArray, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(data)
    }

    /**
     * AES-GCM 原始字节解密
     */
    fun decryptAesGcm(encryptedData: ByteArray, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(encryptedData)
    }

    /**
     * AES-256-CBC 加密
     */
    fun encryptAES256CBC(data: ByteArray, key: SecretKey, iv: ByteArray): String {
        val cipher = Cipher.getInstance(AES_CBC_PKCS5_PADDING)
        val keySpec = SecretKeySpec(key.encoded, AES_ALGORITHM)
        val ivSpec = IvParameterSpec(iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
        return encodeBase64(cipher.doFinal(data))
    }

    /**
     * AES-256-CBC 解密
     */
    fun decryptAES256CBC(encryptedData: String, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_CBC_PKCS5_PADDING)
        val keySpec = SecretKeySpec(key.encoded, AES_ALGORITHM)
        val ivSpec = IvParameterSpec(iv)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
        return cipher.doFinal(decodeBase64(encryptedData))
    }

    /**
     * AES-128-GCM 加密
     */
    fun encryptAES128GCM(data: ByteArray, key: SecretKey, iv: ByteArray): String {
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        val keySpec = SecretKeySpec(key.encoded, AES_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        return encodeBase64(cipher.doFinal(data))
    }

    /**
     * AES-128-GCM 解密
     */
    fun decryptAES128GCM(encryptedData: String, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        val keySpec = SecretKeySpec(key.encoded, AES_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        return cipher.doFinal(decodeBase64(encryptedData))
    }

    /**
     * DES 加密（保留兼容）
     */
    fun encryptDES(data: ByteArray, key: SecretKey, iv: ByteArray): String {
        val cipher = Cipher.getInstance(DES_CBC_PKCS5_PADDING)
        val keySpec = SecretKeySpec(key.encoded, DES_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, IvParameterSpec(iv))
        return encodeBase64(cipher.doFinal(data))
    }

    /**
     * DES 解密（保留兼容）
     */
    fun decryptDES(encryptedData: String, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(DES_CBC_PKCS5_PADDING)
        val keySpec = SecretKeySpec(key.encoded, DES_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv))
        return cipher.doFinal(decodeBase64(encryptedData))
    }

    /**
     * 生成 MD5 哈希
     */
    fun generateMD5(data: String): String = digestHex("MD5", data)

    /**
     * 生成 SHA-256 哈希
     */
    fun generateSHA256(data: String): String = digestHex("SHA-256", data)

    /**
     * 生成 SHA-512 哈希
     */
    fun generateSHA512(data: String): String = digestHex("SHA-512", data)

    private fun digestHex(algorithm: String, data: String): String {
        val md = MessageDigest.getInstance(algorithm)
        return md.digest(data.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /**
     * 生成随机密钥字符串
     */
    fun generateRandomKey(length: Int = 32): String {
        // 使用 SecureRandom 保证密码学安全，避免 chars.random() 依赖非安全随机源
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*"
        return buildString(length) {
            repeat(length) { append(chars[secureRandom.nextInt(chars.length)]) }
        }
    }

    /**
     * 字符串转密钥
     */
    fun stringToSecretKey(keyString: String, algorithm: String = AES_ALGORITHM): SecretKey {
        val keyBytes = keyString.toByteArray().copyOf(32)
        return SecretKeySpec(keyBytes, algorithm)
    }

    /**
     * Base64 编码
     */
    fun encodeBase64(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)

    /**
     * Base64 解码
     */
    fun decodeBase64(encodedData: String): ByteArray = Base64.decode(encodedData, Base64.DEFAULT)

    /**
     * 对资源字节做加密容器封装。
     *
     * 容器结构：
     *   magic[4] + version[1] + flags[1] + algo[1] + extLen[1] + ivLen[1] + payloadLen[4] + ext + iv + payload + junk?
     */
    fun encryptResourceEnvelope(
        plainBytes: ByteArray,
        extension: String,
        masterKey: ByteArray,
        compress: Boolean = true,
        junkBytes: ByteArray? = null
    ): ByteArray {
        val ext = extension.lowercase().trim('.')
        val payloadSource = if (compress && shouldCompress(ext)) compressBytes(plainBytes) else plainBytes
        val iv = generateIV(12)
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(masterKey, AES_ALGORITHM),
            GCMParameterSpec(128, iv)
        )
        val encryptedPayload = cipher.doFinal(payloadSource)

        val extBytes = ext.toByteArray(Charsets.UTF_8)
        require(extBytes.size <= 255) { "Extension too long: $ext" }
        require(iv.size <= 255) { "IV too long" }

        val headerSize = 4 + 1 + 1 + 1 + 1 + 1 + 4 + extBytes.size + iv.size
        val totalSize = headerSize + encryptedPayload.size + (junkBytes?.size ?: 0)
        val buffer = ByteBuffer.allocate(totalSize)
        buffer.putInt(RESOURCE_MAGIC)
        buffer.put(RESOURCE_VERSION)
        buffer.put(if (payloadSource.size != plainBytes.size) RESOURCE_FLAG_COMPRESSED else 0)
        buffer.put(RESOURCE_ALGO_AES_GCM)
        buffer.put(extBytes.size.toByte())
        buffer.put(iv.size.toByte())
        buffer.putInt(encryptedPayload.size)
        buffer.put(extBytes)
        buffer.put(iv)
        buffer.put(encryptedPayload)
        junkBytes?.let { buffer.put(it) }
        return buffer.array()
    }

    /**
     * 解析资源容器并解密。
     */
    fun decryptResourceEnvelope(
        encryptedBytes: ByteArray,
        masterKey: ByteArray
    ): ResourcePayload {
        require(encryptedBytes.size >= 12) { "Encrypted payload too short" }
        val buffer = ByteBuffer.wrap(encryptedBytes)
        val magic = buffer.int
        require(magic == RESOURCE_MAGIC) { "Unsupported encrypted resource format" }

        val version = buffer.get()
        require(version == RESOURCE_VERSION) { "Unsupported encrypted resource version: $version" }

        val flags = buffer.get()
        val algorithmId = buffer.get()
        require(algorithmId == RESOURCE_ALGO_AES_GCM) { "Unsupported encrypted resource algorithm: $algorithmId" }

        val extLen = buffer.get().toInt() and 0xFF
        val ivLen = buffer.get().toInt() and 0xFF
        val payloadLen = buffer.int
        require(extLen >= 0 && ivLen > 0 && payloadLen >= 0) { "Corrupted encrypted resource header" }
        require(buffer.remaining() >= extLen + ivLen + payloadLen) { "Corrupted encrypted resource body" }

        val extBytes = ByteArray(extLen)
        buffer.get(extBytes)
        val iv = ByteArray(ivLen)
        buffer.get(iv)
        val payload = ByteArray(payloadLen)
        buffer.get(payload)

        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(masterKey, AES_ALGORITHM),
            GCMParameterSpec(128, iv)
        )
        val decrypted = cipher.doFinal(payload)
        val plain = if ((flags.toInt() and RESOURCE_FLAG_COMPRESSED.toInt()) != 0) {
            decompressBytes(decrypted)
        } else {
            decrypted
        }
        return ResourcePayload(
            extension = String(extBytes, Charsets.UTF_8).ifBlank { "bin" },
            compressed = (flags.toInt() and RESOURCE_FLAG_COMPRESSED.toInt()) != 0,
            plainBytes = plain
        )
    }

    /**
     * 旧版/兼容版文件内容加密：返回 Base64 字符串
     */
    fun encryptFileContent(
        fileContent: String,
        key: SecretKey,
        iv: ByteArray,
        algorithm: EncryptionAlgorithm
    ): String {
        val data = fileContent.toByteArray(Charsets.UTF_8)
        return when (algorithm) {
            EncryptionAlgorithm.AES_256_CBC -> encryptAES256CBC(data, key, iv)
            EncryptionAlgorithm.AES_128_GCM -> encryptAES128GCM(data, key, iv)
            EncryptionAlgorithm.AES_256_GCM -> encodeBase64(encryptAesGcm(data, key, iv))
            EncryptionAlgorithm.AES_256_GCM_COMPRESSED -> {
                val compressed = compressBytes(data)
                encodeBase64(encryptAesGcm(compressed, key, iv))
            }
            EncryptionAlgorithm.DES_3 -> encryptDES(data, key, iv)
            EncryptionAlgorithm.RSA_2048,
            EncryptionAlgorithm.RSA_4096 -> encryptAES256CBC(data, key, iv)
        }
    }

    /**
     * 旧版/兼容版文件内容解密：返回字符串
     */
    fun decryptFileContent(
        encryptedContent: String,
        key: SecretKey,
        iv: ByteArray,
        algorithm: EncryptionAlgorithm
    ): String {
        val decrypted = when (algorithm) {
            EncryptionAlgorithm.AES_256_CBC -> decryptAES256CBC(encryptedContent, key, iv)
            EncryptionAlgorithm.AES_128_GCM -> decryptAES128GCM(encryptedContent, key, iv)
            EncryptionAlgorithm.AES_256_GCM -> decryptAesGcm(decodeBase64(encryptedContent), key, iv)
            EncryptionAlgorithm.AES_256_GCM_COMPRESSED -> decompressBytes(
                decryptAesGcm(decodeBase64(encryptedContent), key, iv)
            )
            EncryptionAlgorithm.DES_3 -> decryptDES(encryptedContent, key, iv)
            EncryptionAlgorithm.RSA_2048,
            EncryptionAlgorithm.RSA_4096 -> decryptAES256CBC(encryptedContent, key, iv)
        }
        return String(decrypted, Charsets.UTF_8)
    }

    fun encryptBytes(
        data: ByteArray,
        key: SecretKey,
        iv: ByteArray,
        algorithm: EncryptionAlgorithm
    ): ByteArray {
        return when (algorithm) {
            EncryptionAlgorithm.AES_256_CBC -> decodeBase64(encryptAES256CBC(data, key, iv))
            EncryptionAlgorithm.AES_128_GCM -> decodeBase64(encryptAES128GCM(data, key, iv))
            EncryptionAlgorithm.AES_256_GCM -> encryptAesGcm(data, key, iv)
            EncryptionAlgorithm.AES_256_GCM_COMPRESSED -> encryptAesGcm(compressBytes(data), key, iv)
            EncryptionAlgorithm.DES_3 -> decodeBase64(encryptDES(data, key, iv))
            EncryptionAlgorithm.RSA_2048,
            EncryptionAlgorithm.RSA_4096 -> decodeBase64(encryptAES256CBC(data, key, iv))
        }
    }

    fun decryptBytes(
        encryptedBytes: ByteArray,
        key: SecretKey,
        iv: ByteArray,
        algorithm: EncryptionAlgorithm
    ): ByteArray {
        return when (algorithm) {
            EncryptionAlgorithm.AES_256_CBC -> decryptAES256CBC(encodeBase64(encryptedBytes), key, iv)
            EncryptionAlgorithm.AES_128_GCM -> decryptAES128GCM(encodeBase64(encryptedBytes), key, iv)
            EncryptionAlgorithm.AES_256_GCM -> decryptAesGcm(encryptedBytes, key, iv)
            EncryptionAlgorithm.AES_256_GCM_COMPRESSED -> decompressBytes(decryptAesGcm(encryptedBytes, key, iv))
            EncryptionAlgorithm.DES_3 -> decryptDES(encodeBase64(encryptedBytes), key, iv)
            EncryptionAlgorithm.RSA_2048,
            EncryptionAlgorithm.RSA_4096 -> decryptAES256CBC(encodeBase64(encryptedBytes), key, iv)
        }
    }

    private fun shouldCompress(extension: String): Boolean {
        return extension.lowercase() in setOf(
            "html", "htm", "css", "js", "mjs", "json", "xml", "txt", "svg", "md", "properties", "map"
        )
    }

    private fun compressBytes(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, false)
        deflater.setInput(input)
        deflater.finish()

        val out = ByteArrayOutputStream(input.size)
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buffer)
            out.write(buffer, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun decompressBytes(input: ByteArray): ByteArray {
        val inflater = Inflater(false)
        inflater.setInput(input)
        val out = ByteArrayOutputStream(input.size * 2)
        val buffer = ByteArray(4096)
        try {
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && inflater.needsInput()) break
                out.write(buffer, 0, count)
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }
}
