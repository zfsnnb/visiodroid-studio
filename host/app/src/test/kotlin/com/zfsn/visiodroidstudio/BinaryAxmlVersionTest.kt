package com.zfsn.visiodroidstudio

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class BinaryAxmlVersionTest {
    @Test
    fun patchManifestUpdatesStringAndIntegerVersionAttributes() {
        val appRoot = File(System.getProperty("user.dir"))
        val apk = File(appRoot, "build/outputs/apk/debug/app-debug.apk")
        assumeTrue("Debug APK fixture missing: ${apk.absolutePath}", apk.isFile)
        val manifest = ZipFile(apk).use { zip ->
            zip.getInputStream(zip.getEntry("AndroidManifest.xml")).use { it.readBytes() }
        }

        val patched = BinaryAxmlPatcher.patchManifest(
            manifest,
            replacements = emptyMap(),
            permissions = emptyList(),
            versionName = "7.8.9",
            versionCode = 789
        )

        assertEquals("7.8.9", BinaryAxmlPatcher.readManifestVersion(patched).first)
        assertEquals(789, BinaryAxmlPatcher.readManifestVersion(patched).second)
    }
}
