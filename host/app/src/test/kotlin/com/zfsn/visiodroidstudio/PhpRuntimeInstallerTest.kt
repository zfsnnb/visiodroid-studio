package com.zfsn.visiodroidstudio

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhpRuntimeInstallerTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun installsVerifiedArchiveAndReusesOnlyExactMarker() {
        val archive = runtimeZip()
        val target = File(temporaryFolder.root, "php")
        val identity = PhpRuntimeInstaller.Identity(
            assetStamp = 123L,
            runtimeSha = sha256(archive),
            archiveLength = archive.length(),
            appVersion = 10L
        )

        PhpRuntimeInstaller.install(archive, target, identity)
        val installed = File(target, "lib/libandroid-support.so")
        assertTrue(installed.isFile)
        installed.writeText("kept")
        PhpRuntimeInstaller.install(archive, target, identity)
        assertEquals("kept", installed.readText())

        val changed = identity.copy(appVersion = 11L)
        PhpRuntimeInstaller.install(archive, target, changed)
        assertEquals("runtime", installed.readText())
    }

    @Test
    fun invalidArchiveRollsBackPreviousRuntime() {
        val good = runtimeZip()
        val target = File(temporaryFolder.root, "php")
        val identity = PhpRuntimeInstaller.Identity(1L, sha256(good), good.length(), 10L)
        PhpRuntimeInstaller.install(good, target, identity)

        val bad = File(temporaryFolder.root, "bad.zip").apply { writeText("bad") }
        val error = runCatching {
            PhpRuntimeInstaller.install(bad, target, identity.copy(runtimeSha = sha256(bad), archiveLength = bad.length()))
        }.exceptionOrNull()

        assertTrue(error != null)
        assertTrue(File(target, "lib/libandroid-support.so").isFile)
        assertFalse(File(temporaryFolder.root, "php.staging").exists())
    }

    @Test
    fun cancellationDuringDigestLeavesRuntimeAndCleansStaging() {
        val archive = runtimeZip()
        val target = File(temporaryFolder.root, "php")
        val identity = PhpRuntimeInstaller.Identity(1L, sha256(archive), archive.length(), 10L)
        var checks = 0

        val error = runCatching {
            PhpRuntimeInstaller.install(archive, target, identity) { ++checks < 2 }
        }.exceptionOrNull()

        assertTrue(error is InterruptedException)
        assertFalse(target.exists())
        assertFalse(File(temporaryFolder.root, ".php.staging").exists())
    }

    private fun runtimeZip(): File = File(temporaryFolder.root, "lib.zip").also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("lib/libandroid-support.so"))
            zip.write("runtime".toByteArray())
            zip.closeEntry()
        }
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes())
        .joinToString("") { "%02x".format(it) }
}
