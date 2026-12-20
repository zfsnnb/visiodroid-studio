package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.math.BigInteger
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

class SigningKeystoreValidatorTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun detectsPkcs12AndValidatesAliasAndKeyPassword() {
        val file = createStore("PKCS12")

        assertEquals("PKCS12", SigningKeystoreValidator.validate(file, STORE_PASSWORD, ALIAS, KEY_PASSWORD))
    }

    @Test
    fun detectsJksAndValidatesAliasAndKeyPassword() {
        val file = createStore("JKS")

        assertEquals("JKS", SigningKeystoreValidator.validate(file, STORE_PASSWORD, ALIAS, KEY_PASSWORD))
    }

    @Test
    fun rejectsWrongAliasAndWrongKeyPassword() {
        val file = createStore("JKS")

        assertTrue(runCatching {
            SigningKeystoreValidator.validate(file, STORE_PASSWORD, "missing", KEY_PASSWORD)
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            SigningKeystoreValidator.validate(file, STORE_PASSWORD, ALIAS, "wrong")
        }.exceptionOrNull() is IllegalArgumentException)
    }

    private fun createStore(type: String) = temp.newFile("signing-${type.lowercase()}").apply {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
        val subject = X500Name("CN=Task3 Test")
        val now = Date()
        val certificate = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(
                subject,
                BigInteger.ONE,
                Date(now.time - 60_000),
                Date(now.time + 86_400_000),
                subject,
                keyPair.public
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private))
        )
        val store = KeyStore.getInstance(type).apply { load(null, STORE_PASSWORD.toCharArray()) }
        store.setKeyEntry(ALIAS, keyPair.private, KEY_PASSWORD.toCharArray(), arrayOf(certificate))
        outputStream().use { store.store(it, STORE_PASSWORD.toCharArray()) }
    }

    companion object {
        private const val ALIAS = "release"
        private const val STORE_PASSWORD = "store-password"
        private const val KEY_PASSWORD = "key-password"
    }
}
