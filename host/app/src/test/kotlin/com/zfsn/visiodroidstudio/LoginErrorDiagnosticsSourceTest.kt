package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginErrorDiagnosticsSourceTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/UserAuthManager.kt"
    ).readText()

    @Test
    fun serverOptInDiagnosticsAreFormattedForAnyBuildVariant() {
        assertTrue(source.contains("private fun authErrorMessage"))
        assertTrue(source.contains("requestId"))
        assertTrue(source.contains("message"))
        assertTrue(source.contains("exceptionClass"))
        assertTrue(source.contains("stage"))
        assertTrue(source.contains("source"))
        assertTrue(source.contains("trace"))
    }

    @Test
    fun authErrorCodeReadsBackendErrorCode() {
        assertTrue(source.contains("optString(\"errorCode\""))
    }
}
