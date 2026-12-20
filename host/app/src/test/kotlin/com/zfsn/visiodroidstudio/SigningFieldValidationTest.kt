package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SigningFieldValidationTest {
    private data class SigningFields(
        val hasKeystore: Boolean,
        val alias: String,
        val storePassword: String,
        val keyPassword: String
    )

    @Test
    fun disabledCustomSigningUsesDefaultKeystoreWithoutCredentials() {
        assertNull(validateCustomSigningFields(false, false, "", "", ""))
    }

    @Test
    fun enabledCustomSigningRejectsEveryMissingFieldBeforeGradle() {
        val cases = listOf(
            SigningFields(false, "alias", "store", "key"),
            SigningFields(true, "", "store", "key"),
            SigningFields(true, "alias", "", "key"),
            SigningFields(true, "alias", "store", "")
        )
        cases.forEach { values ->
            val result = runCatching {
                validateCustomSigningFields(
                    enabled = true,
                    hasKeystore = values.hasKeystore,
                    alias = values.alias,
                    storePassword = values.storePassword,
                    keyPassword = values.keyPassword
                )
            }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        }
    }

    @Test
    fun completeCustomSigningFieldsArePreserved() {
        val result = validateCustomSigningFields(true, true, "release", "store-secret", "key-secret")
        assertEquals("release", result?.alias)
        assertEquals("store-secret", result?.storePassword)
        assertEquals("key-secret", result?.keyPassword)
    }
}
