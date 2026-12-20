package com.zfsn.visiodroidstudio.update

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDownloadCoordinatorSourceTest {
    private val source = File(System.getProperty("user.dir"))
        .resolve("src/main/kotlin/com/zfsn/visiodroidstudio/update/UpdateDownloadCoordinator.kt")
        .readText()

    @Test
    fun downloadedApkRequiresHttpsAndIdentityVerification() {
        assertTrue(source.contains("url.startsWith(\"https://\")"))
        assertTrue(source.contains("packageInfo?.packageName == app.packageName"))
        assertTrue(source.contains("archiveCode >"))
        assertTrue(source.contains("archiveSigningDigest"))
        assertTrue(source.contains("installedSigningDigest"))
        assertTrue(source.contains("安装包签名不匹配"))
    }
}
