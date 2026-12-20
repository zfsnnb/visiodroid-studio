package com.zfsn.visiodroidstudio

import java.io.File
import java.security.KeyStoreException
import java.security.MessageDigest

object SigningCertificateFingerprint {
    fun fromKeystore(keystoreFile: File, storePassword: String, alias: String): String {
        val keyStore = SigningKeystoreValidator.load(keystoreFile, storePassword).keyStore
        val certificate = keyStore.getCertificate(alias)
            ?: throw KeyStoreException("无法读取签名证书，请检查 keystore alias。")
        return MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { "%02X".format(it) }
            .also { require(it.length == 64 && it.any { character -> character != '0' }) { "签名证书 SHA-256 无效" } }
    }
}
