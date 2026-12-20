package com.zfsn.visiodroidstudio

import android.content.Context
import java.io.File
import java.math.BigInteger
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

object DefaultSigningManager {
    internal const val DEFAULT_SIGNING_RELATIVE_PATH = "signing/default-signing.p12"
    internal const val DEFAULT_SIGNING_ASSET_PATH = "keystore/debug.p12"
    private const val DEFAULT_ALIAS = "vds-default"
    private const val DEFAULT_PASSWORD = "vds-default-signing"
    internal const val DEFAULT_ALIAS_FOR_TEST = DEFAULT_ALIAS
    internal const val DEFAULT_PASSWORD_FOR_TEST = DEFAULT_PASSWORD
    private const val BUNDLED_ALIAS = "123456"
    private const val BUNDLED_PASSWORD = "123456"
    private val lock = Any()

    fun resolve(context: Context): ProjectSigningConfig = synchronized(lock) {
        val target = File(context.filesDir, DEFAULT_SIGNING_RELATIVE_PATH)
        if (target.isFile) return@synchronized existingConfig(target)

        check(target.parentFile?.mkdirs() != false) { "无法创建默认签名目录" }
        val temp = File.createTempFile("default-signing-", ".p12", target.parentFile)
        try {
            val copiedAsset = runCatching {
                context.assets.open(DEFAULT_SIGNING_ASSET_PATH).use { input ->
                    temp.outputStream().use(input::copyTo)
                }
            }.isSuccess
            if (!copiedAsset) generatePkcs12(temp)
            val prepared = if (copiedAsset) bundledConfig(temp) else validatedConfig(temp)
            publish(temp, target)
            prepared.copy(keystoreFile = target)
        } finally {
            Files.deleteIfExists(temp.toPath())
        }
    }

    private fun validatedConfig(file: File): ProjectSigningConfig {
        SigningKeystoreValidator.validate(file, DEFAULT_PASSWORD, DEFAULT_ALIAS, DEFAULT_PASSWORD)
        return ProjectSigningConfig(file, DEFAULT_ALIAS, DEFAULT_PASSWORD, DEFAULT_PASSWORD)
    }

    private fun bundledConfig(file: File): ProjectSigningConfig {
        SigningKeystoreValidator.validate(file, BUNDLED_PASSWORD, BUNDLED_ALIAS, BUNDLED_PASSWORD)
        return ProjectSigningConfig(file, BUNDLED_ALIAS, BUNDLED_PASSWORD, BUNDLED_PASSWORD)
    }

    private fun existingConfig(file: File): ProjectSigningConfig =
        runCatching { validatedConfig(file) }.getOrElse { bundledConfig(file) }

    private fun generatePkcs12(target: File) {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
        val now = System.currentTimeMillis()
        val subject = X500Name("CN=VisioDroid Studio Default Signer")
        val certificateBuilder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger(160, SecureRandom()).abs(),
            Date(now - 86_400_000L),
            Date(now + 20L * 365 * 24 * 60 * 60 * 1000),
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certificate = JcaX509CertificateConverter().getCertificate(certificateBuilder.build(signer))
        val password = DEFAULT_PASSWORD.toCharArray()
        try {
            KeyStore.getInstance("PKCS12").apply {
                load(null, password)
                setKeyEntry(DEFAULT_ALIAS, keyPair.private, password, arrayOf(certificate))
                target.outputStream().use { store(it, password) }
            }
        } finally {
            password.fill('\u0000')
        }
    }

    internal fun generatePkcs12ForTest(target: File) = generatePkcs12(target)

    private fun publish(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            try {
                Files.move(source.toPath(), target.toPath())
            } catch (_: FileAlreadyExistsException) {
                existingConfig(target)
            }
        } catch (_: FileAlreadyExistsException) {
            existingConfig(target)
        }
    }
}
