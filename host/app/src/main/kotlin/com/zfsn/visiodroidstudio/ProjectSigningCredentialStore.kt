package com.zfsn.visiodroidstudio

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object ProjectSigningCredentialStore {
    internal const val MAX_KEYSTORE_BYTES = 16L * 1024L * 1024L
    private const val KEY_ALIAS = "vds_project_signing_credentials_v1"
    private const val PREFS_NAME = "project_signing_credentials"
    private const val REFERENCE_BYTES = 24
    private val referencePattern = Regex("^[a-f0-9]{48}$")

    sealed interface LoadResult {
        data class Success(val config: ProjectSigningConfig) : LoadResult
        data class Failure(val message: String, val cause: Throwable? = null) : LoadResult
    }

    fun store(context: Context, projectId: String, sourceUri: Uri, alias: String, storePassword: String, keyPassword: String, existingReference: String = ""): String {
        require(ProjectIdentity.isValid(projectId)) { "项目 ID 无效" }
        require(existingReference.isBlank() || isValidReference(existingReference)) { "旧签名凭据引用无效" }
        val fields = requireNotNull(validateCustomSigningFields(true, true, alias, storePassword, keyPassword))
        val reference = newReference()
        val root = File(context.filesDir, "signing").canonicalFile.apply { if (!exists() && !mkdirs()) error("无法创建签名存储目录") }
        val staging = File(root, ".tmp-$reference-${System.nanoTime()}").apply { if (!mkdirs()) error("无法创建临时签名目录") }
        val tempKeystore = checkedChild(staging, "keystore")
        var plain: ByteArray? = null
        var decryptedValidation: ByteArray? = null
        try {
            copyLimited(context, sourceUri, tempKeystore)
            SigningKeystoreValidator.validate(tempKeystore, fields.storePassword, fields.alias, fields.keyPassword)
            checkedChild(staging, "owner").writeText(projectId)
            restrictPermissions(staging, true)
            restrictPermissions(tempKeystore, false)
            plain = JSONObject().apply {
                put("projectId", projectId)
                put("replacesReference", existingReference)
                put("alias", fields.alias)
                put("storePassword", fields.storePassword)
                put("keyPassword", fields.keyPassword)
            }.toString().toByteArray(Charsets.UTF_8)
            val encrypted = encrypt(plain!!)
            decryptedValidation = decrypt(encrypted)
            require(JSONObject(String(decryptedValidation, Charsets.UTF_8)).getString("projectId") == projectId) { "签名凭据提交验证失败" }
            val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val target = checkedChild(root, reference)
            atomicReplace(staging, target)
            if (!preferences.edit().putString(reference, encrypted).commit()) {
                target.deleteRecursively()
                error("签名凭据元数据提交失败")
            }
            return reference
        } catch (error: Exception) {
            throw SigningConfigurationException("保存签名凭据失败", error)
        } finally {
            plain?.let { Arrays.fill(it, 0) }
            decryptedValidation?.let { Arrays.fill(it, 0) }
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    fun loadResult(context: Context, projectId: String, reference: String): LoadResult {
        if (!ProjectIdentity.isValid(projectId)) return LoadResult.Failure("项目 ID 无效")
        if (!isValidReference(reference)) return LoadResult.Failure("签名凭据引用无效，请重新选择 Keystore")
        return try {
            val root = File(context.filesDir, "signing").canonicalFile
            val keystore = checkedChild(checkedChild(root, reference), "keystore")
            require(keystore.isFile && keystore.length() in 1..MAX_KEYSTORE_BYTES) { "签名 Keystore 缺失或损坏，请重新选择" }
            val encrypted = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(reference, null)
                ?: error("签名凭据元数据缺失，请重新选择")
            val decrypted = decrypt(encrypted)
            val json = try { JSONObject(String(decrypted, Charsets.UTF_8)) } finally { Arrays.fill(decrypted, 0) }
            val metadataProjectId = json.optString("projectId")
            if (metadataProjectId != projectId) throw SigningConfigurationException("签名凭据属于其他项目")
            val alias = json.getString("alias")
            val storePassword = json.getString("storePassword")
            val keyPassword = json.getString("keyPassword")
            SigningKeystoreValidator.validate(keystore, storePassword, alias, keyPassword)
            LoadResult.Success(ProjectSigningConfig(keystore, alias, storePassword, keyPassword))
        } catch (error: Exception) {
            LoadResult.Failure("签名凭据密文、KeyStore 或项目绑定校验失败，请重新选择 Keystore", error)
        }
    }

    fun load(context: Context, projectId: String, reference: String): ProjectSigningConfig? = when (val result = loadResult(context, projectId, reference)) {
        is LoadResult.Success -> result.config
        is LoadResult.Failure -> null
    }

    fun restore(context: Context, projectId: String, config: ProjectConfigData): ProjectConfigData {
        if (!config.enableCustomSignature) return config
        val stored = loadResult(context, projectId, config.signingReference)
        return when (stored) {
            is LoadResult.Success -> config.copy(keystoreFileUri = Uri.fromFile(stored.config.keystoreFile), keystoreAlias = stored.config.alias, keystoreStorePwd = stored.config.storePassword, keystoreKeyPwd = stored.config.keyPassword)
            is LoadResult.Failure -> throw SigningConfigurationException(stored.message, stored.cause)
        }
    }

    fun clear(context: Context, projectId: String, reference: String) {
        if (!isValidReference(reference)) return
        require(ProjectIdentity.isValid(projectId)) { "项目 ID 无效" }
        val target = checkedChild(File(context.filesDir, "signing").canonicalFile, reference)
        val owner = checkedChild(target, "owner")
        require(owner.isFile && owner.readText() == projectId) { "签名凭据属于其他项目或缺少所有者元数据" }
        val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        check(preferences.edit().remove(reference).commit()) { "签名凭据清理失败" }
        if (target.exists() && !target.deleteRecursively()) throw IOException("签名凭据文件清理失败")
    }

    fun discard(context: Context, projectId: String, reference: String) = clear(context, projectId, reference)

    private fun copyLimited(context: Context, source: Uri, target: File) {
        val sourceFile = source.path?.let(::File)?.takeIf { it.isFile }?.canonicalFile
        if (sourceFile != null) sourceFile.inputStream().use { copyLimited(it, target) }
        else context.contentResolver.openInputStream(source)?.use { copyLimited(it, target) } ?: error("无法读取自定义 Keystore")
    }

    private fun copyLimited(input: java.io.InputStream, target: File) {
        target.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            try {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_KEYSTORE_BYTES) { "自定义 Keystore 文件超过 16 MiB 限制" }
                    output.write(buffer, 0, count)
                }
                output.flush()
            } finally { Arrays.fill(buffer, 0) }
        }
    }

    private fun checkedChild(parent: File, name: String): File {
        val child = File(parent, name).canonicalFile
        require(child.path.startsWith(parent.path + File.separator)) { "签名存储路径越界" }
        return child
    }

    private fun restrictPermissions(file: File, directory: Boolean) {
        check(file.setReadable(false, false) && file.setWritable(false, false) && file.setExecutable(false, false)) { "权限设置失败" }
        check(file.setReadable(true, true) && file.setWritable(true, true) && (!directory || file.setExecutable(true, true))) { "权限设置失败" }
    }

    private fun atomicReplace(source: File, target: File) {
        if (target.exists() && !target.deleteRecursively()) error("旧签名凭据替换失败")
        try { Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE) }
        catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(source.toPath(), target.toPath()) }
    }

    private fun isValidReference(reference: String) = referencePattern.matches(reference)
    private fun newReference() = ByteArray(REFERENCE_BYTES).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(plain)
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): ByteArray {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        var iv: ByteArray? = null
        var ciphertext: ByteArray? = null
        try {
            require(combined.size > 12) { "签名凭据密文无效" }
            iv = combined.copyOfRange(0, 12)
            ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        } finally {
            Arrays.fill(combined, 0)
            iv?.let { Arrays.fill(it, 0) }
            ciphertext?.let { Arrays.fill(it, 0) }
        }
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
}
