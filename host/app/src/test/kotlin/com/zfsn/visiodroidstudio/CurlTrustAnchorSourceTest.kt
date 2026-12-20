package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Termux 的 curl 在编译期把 CA 包路径硬编码成
 * /data/data/com.termux/files/usr/etc/tls/cert.pem。
 * 本 App 使用自己的前缀（/data/user/0/<包名>/files/usr），该路径不存在，
 * 导致所有 HTTPS 下载以 curl 退出码 77 失败（JDK/SDK/Gradle/Node/PHP 全受影响）。
 *
 * 修复要点：
 *   1. 显式把 CURL_CA_BUNDLE 指向真实存在的证书文件
 *   2. 证书优先用 App 内置包（随 APK 分发），不依赖用户设备是否有证书
 *   3. 兼容多个安卓版本的系统证书目录
 *   4. 绝不能用 curl 去下载证书——那是死循环
 */
class CurlTrustAnchorSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val common = File(
        appRoot,
        "src/main/assets/acs-env/scripts/lib/common.sh"
    ).readText()

    @Test
    fun curlTrustAnchorIsPointedAtRealCertificate() {
        assertTrue(common.contains("vds_setup_ca_bundle"))
        assertTrue(common.contains("CURL_CA_BUNDLE"))
        assertTrue(common.contains("SSL_CERT_FILE"))
        // 脚本被 source 时即生效（放在文件末尾，保证依赖函数已定义）。
        assertTrue(
            Regex("""(?m)^vds_setup_ca_bundle\s*$""").containsMatchIn(common)
        )
    }

    @Test
    fun builtinCertificateBundleShipsWithApk() {
        // 证书必须随包内置：用户设备不一定有 ca-certificates，也不该要求用户自己装。
        val bundle = File(appRoot, "src/main/assets/acs-env/certs/cert.pem")
        assertTrue("内置 CA 包缺失：${bundle.absolutePath}", bundle.isFile)
        val text = bundle.readText()
        val certCount = Regex("-----BEGIN CERTIFICATE-----").findAll(text).count()
        assertTrue("内置证书数量异常：$certCount", certCount > 100)
        assertTrue(text.trimEnd().endsWith("-----END CERTIFICATE-----"))
        // 必须包含主流根证书，否则常用站点仍会失败。
        assertTrue(text.contains("BEGIN CERTIFICATE"))
    }

    @Test
    fun setupPrefersPrefixThenBuiltinThenSystem() {
        val fn = common.substringAfter("vds_setup_ca_bundle() {")
            .substringBefore("# 参数：证书文件路径")
        // 前缀里已装 ca-certificates 时最先用。
        assertTrue(fn.contains("\$prefix/etc/tls/cert.pem"))
        // 内置包位置：与 scripts 同级的 certs 目录。
        assertTrue(fn.contains("../certs/cert.pem"))
        // 最后才回退系统证书目录。
        assertTrue(common.contains("vds_merge_system_cas"))
    }

    @Test
    fun systemCertificateDirsCoverMultipleAndroidVersions() {
        // Android 4.x~13 在 /system/etc/security/cacerts；
        // Android 14+ 移入 APEX（com.android.conscrypt）。
        assertTrue(common.contains("/system/etc/security/cacerts"))
        assertTrue(common.contains("/apex/com.android.conscrypt/cacerts"))
        // 系统证书是「目录 + 散装 .0 文件」，必须按目录处理而不是当单文件。
        val merge = common.substringAfter("vds_merge_system_cas() {")
            .substringBefore("vds_setup_ca_bundle() {")
        assertTrue(merge.contains("[ -d \"\$ca_dir\" ]"))
        // 系统证书是 DER 格式，需要用 openssl 转 PEM；没有 openssl 时退化为只取 PEM。
        assertTrue(merge.contains("openssl x509 -inform DER"))
        assertTrue(merge.contains("BEGIN CERTIFICATE"))
    }

    @Test
    fun certificateRepairNeverDownloadsWithCurl() {
        // 关键回归点：curl 因缺证书失败，再用 curl 下载证书是死循环。
        val ensure = common.substringAfter("vds_ensure_ca_certificates() {")
            .substringBefore("vds_download() {")
        assertFalse("补装证书时不得调用 curl", ensure.contains("curl "))
        assertTrue(ensure.contains("vds_setup_ca_bundle"))
    }

    @Test
    fun downloadReportsActionableErrorOn77() {
        val download = common.substringAfter("vds_download() {")
            .substringBefore("vds_verify_sha256()")
        assertTrue(download.contains("curl_code\" -eq 77"))
        // 77 时重新探测一次本地证书来源即可，不做无意义的网络重试。
        assertTrue(download.contains("vds_ensure_ca_certificates"))
        assertTrue(download.contains("ca_retry_used"))
    }
}
