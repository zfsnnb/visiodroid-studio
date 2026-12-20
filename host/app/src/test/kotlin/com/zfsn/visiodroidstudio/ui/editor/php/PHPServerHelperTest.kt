package com.zfsn.visiodroidstudio.ui.editor.php

import java.io.File
import java.net.ServerSocket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PHPServerHelperTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/php/PHPServerHelper.kt",
    ).readText()

    @Test
    fun phpLifecycleDoesNotStartOrStopMariaDb() {
        val start = source.substringAfter("fun startServer(").substringBefore("fun ensureServerReady(")
        val stop = source.substringAfter("fun stopServer()").substringBefore("private fun stopServerAndWait")

        assertFalse(start.contains("ProjectDatabaseRuntime"))
        assertFalse(start.contains("ProjectDatabaseManager"))
        assertFalse(stop.contains("ProjectDatabaseRuntime"))
        assertTrue(stop.contains("stopService(Intent(context, PHPProcess::class.java))"))
    }

    @Test
    fun readinessUsesValidatedHttpHealthResponse() {
        val ensureReady = source.substringAfter("fun ensureServerReady(").substringBefore("fun waitUntilReady(")
        val waitReady = source.substringAfter("fun waitUntilReady(").substringBefore("fun stopServer()")

        assertTrue(ensureReady.contains("isHttpReady("))
        assertTrue(waitReady.contains("isHttpReady("))
        assertFalse(ensureReady.contains("isReachable("))
        assertFalse(waitReady.contains("isReachable("))
        assertTrue(source.contains("PhpHttpReadinessProbe.isReady("))
    }

    @Test
    fun targetReadinessReusesMatchingHealthyIdentityBeforeStartupTransaction() {
        val targetReady = source.substringAfter("internal fun ensureServerReady(target:")
            .substringBefore("fun ensureServerReady(entryPath:")

        assertTrue(targetReady.contains("target.identity == identity(target.identity.port)"))
        assertTrue(targetReady.contains("isHttpReady(target)"))
        assertTrue(targetReady.contains("PHPProcess.reuseTarget(target)"))
        assertTrue(targetReady.indexOf("isHttpReady(target)") < targetReady.indexOf("startServer(target"))
    }

    @Test
    fun legacyReadinessChecksCurrentGenerationBeforeAllocatingReplacement() {
        val ensureReady = source.substringAfter("fun ensureServerReady(")
            .substringBefore("internal fun ensureServerReady(target:")

        assertTrue(ensureReady.contains("val current = PHPProcess.currentTarget()"))
        assertTrue(ensureReady.contains("current?.identity == identity(targetPort)"))
        assertTrue(ensureReady.indexOf("isHttpReady(current)") < ensureReady.indexOf("legacyTarget(targetPort)"))
    }

    @Test
    fun customPreviewPortUsesTheRequestedAvailablePort() {
        val candidate = ServerSocket(0).use { it.localPort }

        assertTrue(PHPServerHelper.canBindPort(candidate))
        ServerSocket(candidate).use {
            assertFalse(PHPServerHelper.canBindPort(candidate))
        }
    }
}
