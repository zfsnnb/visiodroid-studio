package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSecuritySignalsSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir")))
    private fun source(path: String) = root.resolve("src/main/kotlin/$path").readText()

    @Test
    fun collectorReturnsTenLocallyHashedSignalsAndKeepsWidevineRawValueLocal() {
        val auth = source("com/zfsn/visiodroidstudio/UserAuthManager.kt")
        val collector = auth.substringAfter("object DeviceIdCollector {").substringBefore("object DynamicKeyManager")
        val collectBody = collector.substringAfter("fun collectIds(context: Context): List<String> = listOf(").substringBefore("\n    )")

        assertEquals(10, Regex("build[A-Za-z0-9]+\\(").findAll(collectBody).count())
        listOf("buildRootRiskId()", "buildBootSecurityId()", "buildVerifiedBootRiskId()").forEach {
            assertTrue("缺少设备安全信号：$it", collectBody.contains(it))
        }
        listOf("ROOT|", "BOOT_SECURITY|", "VERIFIED_BOOT|").forEach {
            assertTrue("安全信号必须进入独立哈希：$it", collector.contains(it))
        }
        assertTrue(collector.substringAfter("private fun buildRootRiskId()").substringBefore("// ── 维度 8").contains("sha256Hex("))
        assertTrue(collector.substringAfter("private fun buildBootSecurityId()").substringBefore("// ── 维度 9").contains("sha256Hex("))
        assertTrue(collector.substringAfter("private fun buildVerifiedBootRiskId()").substringBefore("private fun systemProperty").contains("sha256Hex("))
        val drmMethod = collector.substringAfter("private fun buildMediaDrmId()").substringBefore("// ── 维度 3")
        assertTrue(drmMethod.contains("sha256Hex(\"DRM|\" + rawId.joinToString"))
        assertFalse(drmMethod.contains("return rawId"))
        assertEquals(Regex("rawId").findAll(collector).count(), Regex("rawId").findAll(drmMethod).count())
        assertFalse(collector.contains("requestPermissions"))
        assertFalse(collector.contains("Manifest.permission"))
    }

    @Test
    fun clientNavigationAndDisclosureMatchDeviceSignalScope() {
        val projectList = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")
        val auth = source("com/zfsn/visiodroidstudio/ui/screens/AccountAuthScreen.kt")
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")

        assertTrue(projectList.contains("IconButton(onClick = onOpenAccount)"))
        assertTrue(projectList.contains("contentDescription = \"账户信息\""))
        assertTrue(projectList.contains("title = \"开发者工具箱\""))
        assertTrue(projectList.contains("onClick = onOpenToolbox"))
        assertTrue(auth.contains("设备安全信号"))
        assertTrue(auth.contains("本地哈希"))
        listOf("风险评分", "Root", "test-keys", "安全补丁", "Verified Boot", "不作为设备真实性认证").forEach {
            assertTrue("隐私政策缺少披露：$it", policy.contains(it))
        }
    }
}
