package com.zfsn.visiodroidstudio.mcp

import java.net.BindException
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpPortConfigurationTest {
    @Test
    fun validatesConfiguredPortRange() {
        assertNull(McpFeatureSettings.validatePort(""))
        assertNull(McpFeatureSettings.validatePort("abc"))
        assertNull(McpFeatureSettings.validatePort("1023"))
        assertEquals(1024, McpFeatureSettings.validatePort("1024"))
        assertEquals(8766, McpFeatureSettings.validatePort(" 8766 "))
        assertEquals(65535, McpFeatureSettings.validatePort("65535"))
        assertNull(McpFeatureSettings.validatePort("65536"))
    }

    @Test
    fun classifyMapsCauseChainToDiagnosticCodesWithoutLeakingImplementationNames() {
        val bindException = IllegalStateException("a.b.c.ObfuscatedStartup", BindException("Address already in use"))
        val bind = McpStartupError.classify(bindException, 8766)
        assertEquals("engine_bind_failed", bind.code)
        assertEquals("binding", bind.stage)
        assertEquals("MCP 服务无法绑定端口 8766，请确认端口可用后重试", bind.message)

        val socketClosed = McpStartupError.classify(IllegalStateException(SocketException("socket closed")), 8766)
        assertEquals("engine_bind_failed", socketClosed.code)
        assertEquals("binding", socketClosed.stage)

        val socketInUse = McpStartupError.classify(SocketException("Address already in use"), 8766)
        assertEquals("engine_bind_failed", socketInUse.code)

        val ioFailure = McpStartupError.classify(java.io.IOException("broken pipe"), 8766)
        assertEquals("engine_bind_failed", ioFailure.code)

        val generic = McpStartupError.classify(IllegalStateException("x.y.Z"), 8766)
        assertEquals("engine_factory_failed", generic.code)
        assertEquals("engine_creating", generic.stage)
        assertEquals("MCP 引擎创建失败", generic.message)
        assertFalse(generic.message.contains("IllegalStateException"))
        assertFalse(generic.message.contains("x.y.Z"))

        val linkage = McpStartupError.classify(NoClassDefFoundError("missing.Class"), 8766)
        assertEquals("runtime_linkage_failed", linkage.code)
        assertEquals("engine_creating", linkage.stage)
        assertFalse(linkage.message.contains("missing.Class"))

        val verifyError = McpStartupError.classify(VerifyError("bad verifier"), 8766)
        assertEquals("runtime_linkage_failed", verifyError.code)

        val readiness = McpStartupError.classify(
            IllegalStateException("wrap", McpEngineReadinessException("no connector", null)),
            8766
        )
        assertEquals("engine_readiness_failed", readiness.code)

        val timeout = McpStartupError.classify(McpStartupTimeoutException(30_000), 8766)
        assertEquals("startup_timeout", timeout.code)
        assertEquals("binding", timeout.stage)
    }

    @Test
    fun diagnosticsCapturesFullDiagnosticInfoAndClears() {
        McpDiagnostics.clear()
        val error = NoClassDefFoundError("io.ktor.server.cio.CIO")
        error.initCause(ClassNotFoundException("io.ktor.server.cio.CIO"))
        McpDiagnostics.logStartupFailure(error, "engine_creating", "runtime_linkage_failed")
        val info = McpDiagnostics.lastDiagnosticInfo
        assertTrue(info.contains("诊断码: runtime_linkage_failed"))
        assertTrue(info.contains("阶段: engine_creating"))
        assertTrue(info.contains("错误: java.lang.NoClassDefFoundError: io.ktor.server.cio.CIO"))
        assertTrue(info.contains("原因链:"))
        assertTrue(info.contains("- java.lang.NoClassDefFoundError: io.ktor.server.cio.CIO"))
        assertTrue(info.contains("- java.lang.ClassNotFoundException: io.ktor.server.cio.CIO"))
        assertTrue(info.contains("SDK版本: MCP 0.14.0 / Ktor 3.4.3"))
        assertTrue(info.contains("设备: Android"))
        McpDiagnostics.clear()
        assertEquals("", McpDiagnostics.lastDiagnosticInfo)
    }
}
