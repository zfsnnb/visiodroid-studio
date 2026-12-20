package com.zfsn.visiodroidstudio

import java.io.File
import java.security.KeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Termux 的 openjdk 包不保证携带 lib/security/cacerts。该文件缺失或为空时
 * JVM 的信任锚集合为空，Gradle Wrapper 下载发行版、Gradle 拉取 Maven 依赖
 * 等所有 HTTPS 请求都会失败：
 *   java.security.InvalidAlgorithmParameterException:
 *   the trustAnchors parameter must be non-empty
 *
 * 因此随 APK 内置一份由 cert.pem 生成的 PKCS12 信任库，安装与构建时补进 JDK。
 *
 * 注意：Termux 的 openjdk 包把 lib/security/cacerts 做成指向
 * /data/data/com.termux/... 的绝对软链。本 App 的前缀不是 com.termux，
 * 这条软链在设备上一定是断的；必须先删链本身，再写入内置信任库。
 */
class JdkTrustStoreTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val store = File(appRoot, "src/main/assets/acs-env/certs/cacerts.p12")
    private val installer = File(
        appRoot,
        "src/main/assets/acs-env/scripts/vds-env-install.sh"
    ).readText()

    private fun loadStore(): KeyStore = KeyStore.getInstance("PKCS12").apply {
        store.inputStream().use { load(it, "changeit".toCharArray()) }
    }

    private fun trustedCount(ks: KeyStore): Int =
        ks.aliases().toList().count { ks.isCertificateEntry(it) }

    @Test
    fun trustStoreShipsAsLoadablePkcs12() {
        assertTrue("内置信任库缺失：${store.absolutePath}", store.isFile)
        val count = trustedCount(loadStore())
        assertTrue("信任库根证书过少：$count", count > 100)
    }

    @Test
    fun trustedRootsMatchBundledCertificateBundle() {
        // 两者必须同源：只更新 cert.pem 而忘记重新生成信任库，会让 JDK 少一批根证书。
        val pem = File(appRoot, "src/main/assets/acs-env/certs/cert.pem").readText()
        val expected = Regex("-----BEGIN CERTIFICATE-----").findAll(pem).count()
        val actual = trustedCount(loadStore())
        assertEquals("信任库与 cert.pem 数量不一致", expected, actual)
    }

    @Test
    fun installerInstallsTrustStoreBeforeAnyHttpsDownload() {
        assertTrue(installer.contains("vds_ensure_jdk_cacerts() {"))
        assertTrue(installer.contains("../certs/cacerts.p12"))
        // 必须在 JDK 解析完成后立刻补齐：wrapper 下载发行版就要用到信任库。
        val resolve = installer.substringAfter("vds_resolve_java() {")
            .substringBefore("install_jdk() {")
        assertTrue(resolve.contains("vds_ensure_jdk_cacerts \"\$VDS_JAVA_HOME\""))
    }

    @Test
    fun runtimeRepairReplacesSymlinkBeforeWriting() {
        // 构建前的自愈逻辑同样不能跟着 Termux 的绝对软链写。
        val source = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/AcsEnvironmentManager.kt"
        ).readText()
        val fn = source.substringAfter("fun ensureJavaTrustStore(")
            .substringBefore("private fun isUsableTrustStore")
        assertTrue("没有识别 cacerts 软链", fn.contains("isSymbolicLink(target)"))
        assertTrue("写信任库前没有删除软链", fn.contains("target.delete()"))
        assertTrue("没有处理 jssecacerts 的优先级", fn.contains("jssecacerts"))
    }

    @Test
    fun repairedTrustStoreForcesFreshGradleJvm() {
        // 旧 daemon 可能已经缓存了空信任锚，补好信任库后本次必须避开它。
        val source = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/AcsGradleBuildService.kt"
        ).readText()
        assertTrue(source.contains("trustStoreRepaired"))
        assertTrue(source.contains("copy(daemon = false)"))
    }

    @Test
    fun installerReplacesTermuxAbsoluteCacertsSymlink() {
        // Termux 的 cacerts 是绝对软链，cp 会跟着断链写到不存在的 Termux 目录。
        // 安装脚本必须先识别软链、删掉链本身，再写内置信任库。
        val fn = installer.substringAfter("vds_ensure_jdk_cacerts() {")
            .substringBefore("vds_resolve_java() {")
        assertTrue("缺少软链识别", fn.contains("[ -L \"\$vds_cacerts_target\" ]"))
        assertTrue("写信任库前没有删除软链", fn.contains("rm -f \"\$vds_cacerts_target\""))
        assertTrue("没有处理 jssecacerts 的优先级", fn.contains("jssecacerts"))
    }

    @Test
    fun usableTrustStoreIsNotOverwritten() {
        // 已有有效信任库时必须保留，避免覆盖发行包自带的更新根证书。
        val fn = installer.substringAfter("vds_ensure_jdk_cacerts() {")
            .substringBefore("vds_resolve_java() {")
        assertTrue(fn.contains("4096"))
        assertTrue(fn.contains("3082"))
        assertTrue(fn.contains("feed"))
        assertTrue(fn.contains("return 0"))
    }
}
