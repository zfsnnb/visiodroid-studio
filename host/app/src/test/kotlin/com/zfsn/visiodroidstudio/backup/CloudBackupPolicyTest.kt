package com.zfsn.visiodroidstudio.backup

import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudBackupPolicyTest {
    @Test
    fun defaultPolicyUsesFiveArchivesAndUnmeteredNetwork() {
        val config = CloudBackupConfig()

        assertEquals(5, config.localArchiveRetention)
        assertEquals(CloudBackupNetworkConstraint.UNMETERED, config.networkConstraint)
        assertEquals(CloudBackupFileNamePreset.STANDARD, config.fileNamePreset)
    }

    @Test
    fun publicValidationRejectsUnsupportedRetentionAndInvalidWebDavPath() {
        assertTrue(
            CloudBackupManager.validateConfig(
                validConfig().copy(localArchiveRetention = 7)
            )!!.contains("3、5、10 或 20")
        )
        assertTrue(
            CloudBackupManager.validateConfig(
                validConfig().copy(remotePath = "../private")
            )!!.contains("远端目录")
        )
        assertNull(CloudBackupManager.validateConfig(validConfig()))
    }

    @Test
    fun privateNetworkHttpIsAllowedButPublicHttpIsRejected() {
        assertNull(CloudBackupManager.validateConfig(validConfig().copy(endpoint = "http://192.168.1.10:5005/dav")))
        assertNull(CloudBackupManager.validateConfig(validConfig().copy(endpoint = "http://127.0.0.1:8080/dav")))
        assertTrue(
            CloudBackupManager.validateConfig(validConfig().copy(endpoint = "http://dav.example.com/dav"))!!
                .contains("公网地址必须使用 HTTPS")
        )
    }

    @Test
    fun filenamePresetsProduceSafeZipNamesAndPreview() {
        val at = Date(0)

        CloudBackupFileNamePreset.entries.forEach { preset ->
            val name = CloudBackupManager.buildArchiveName(preset, "all_projects", at)
            assertTrue(name.endsWith(".zip"))
            assertTrue(name.matches(Regex("[A-Za-z0-9_.-]+")))
            assertEquals(name, CloudBackupManager.previewArchiveName(preset, "all_projects", at))
        }
    }

    private fun validConfig() = CloudBackupConfig(
        endpoint = "https://backup.example.com/dav",
        remotePath = "VisioDroidStudio",
        username = "user",
        secret = "secret"
    )
}
