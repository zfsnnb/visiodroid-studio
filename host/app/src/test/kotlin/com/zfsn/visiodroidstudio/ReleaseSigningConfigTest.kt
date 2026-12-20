package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正式签名配置必须真正生效。
 *
 * 真实故障：把 VDS_RELEASE_* 写进 local.properties 后重新 assembleRelease，
 * APK 仍然被 debug 证书签出。原因是 signingProperty() 只查
 * gradleProperty / environmentVariable，**完全不读 local.properties**，
 * 而它自己的报错文案却写着 "must be configured in local.properties or
 * Gradle properties"。
 *
 * 这个不一致非常危险：配置静默失效 → 回退到 debug 密钥 → 发布出去的是
 * 开发证书。等发现问题时已装机用户无法覆盖升级。
 */
class ReleaseSigningConfigTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val gradle = File(appRoot, "build.gradle.kts").readText()

    private fun signingPropertyBody(): String {
        val start = gradle.indexOf("fun signingProperty(")
        require(start >= 0) { "找不到 signingProperty" }
        return gradle.substring(start, gradle.indexOf("\nfun releaseSigningMaterial()", start))
    }

    @Test
    fun signingPropertyReadsLocalProperties() {
        val body = signingPropertyBody()
        assertTrue(
            "signingProperty 必须读取 local.properties，否则密钥配置会静默失效并回退到 debug 证书",
            body.contains("local.properties")
        )
        assertTrue("应从 local.properties 解析属性", body.contains("Properties()"))
    }

    @Test
    fun signingMaterialResolutionOrderIsDocumented() {
        val body = signingPropertyBody()
        // 顺序：Gradle 属性 > 环境变量 > local.properties
        val gp = body.indexOf("gradleProperty")
        val env = body.indexOf("environmentVariable")
        val local = body.indexOf("local.properties")
        assertTrue("应优先读 Gradle 属性", gp >= 0)
        assertTrue("其次读环境变量", env >= 0)
        assertTrue("最后读 local.properties", local >= 0)
        assertTrue("Gradle 属性优先于环境变量", gp < env)
        assertTrue("环境变量优先于 local.properties", env < local)
    }

    @Test
    fun releaseMaterialsStillRejectDebugKeystoreAndDefaultPasswords() {
        // 允许读 local.properties 不能削弱这些安全校验。
        val release = gradle.substringAfter("fun releaseSigningMaterial()")
            .substringBefore("fun releaseSigningCertificateDigest()")
        assertTrue("必须拒绝 debug 密钥库", release.contains("debug.p12"))
        assertTrue("必须拒绝默认口令", release.contains("\"123456\""))
        assertTrue("必须要求外部密钥库存在", release.contains("storeFile.isFile"))
    }
}
