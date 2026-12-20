package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

class AcsEnvironmentManagerTest {
    @Test
    fun defaultNdkVersionMatchesBundledDownloadVersion() {
        // 必须与 ACS 清单里实际发布的 arm64 版本一致，否则 findAcsPackage 精确匹配失败。
        assertEquals("29.0.14033849", AcsEnvironmentManager.NDK_VERSION)
    }

    @Test
    fun sdkLicensesAreWrittenAsCompleteOfficialSet() {
        val sdk = createTempDirectory("sdklic").toFile()
        try {
            AcsEnvironmentManager.ensureAndroidSdkLicenses(sdk)

            // sdkmanager 写出的官方 8 份许可，少一份就可能在将来某个包上再次提问。
            val expected = setOf(
                "android-sdk-license",
                "android-sdk-preview-license",
                "android-googletv-license",
                "android-googlexr-license",
                "android-sdk-arm-dbt-license",
                "google-gdk-license",
                "microxr-sysimage-license",
                "mips-android-sysimage-license"
            )
            assertEquals(expected, AcsEnvironmentManager.androidSdkLicenseFileNamesForTest())

            val dir = File(sdk, "licenses")
            assertTrue("licenses 目录必须存在", dir.isDirectory)
            expected.forEach { name ->
                val f = File(dir, name)
                assertTrue("缺少许可文件：$name", f.isFile)
                val lines = f.readLines().filter { it.isNotBlank() }
                assertTrue("$name 至少要有一行摘要", lines.isNotEmpty())
                // 摘要必须是 40 位十六进制，否则 sdkmanager 不认。
                lines.forEach { h ->
                    assertTrue("$name 含非法摘要：$h", Regex("^[0-9a-f]{40}$").matches(h.trim()))
                }
                assertTrue("$name 必须以换行结尾", f.readText().endsWith("\n"))
            }

            // 新版权限摘要必须在，否则 platform-tools/build-tools 仍会提示。
            val sdkLicense = File(dir, "android-sdk-license").readLines().map { it.trim() }
            assertTrue(
                "android-sdk-license 必须含当前版本的摘要",
                sdkLicense.contains("24333f8a63b6825ea9c5514f83c2829b004d1fee")
            )
        } finally {
            sdk.deleteRecursively()
        }
    }

    @Test
    fun aapt2ApkInputContractUsesPackagedArm64NativeLibrary() {
        val appRoot = File(System.getProperty("user.dir")).let { dir ->
            if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
        }
        val gradle = File(appRoot, "build.gradle.kts").readText()
        val manager = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/AcsEnvironmentManager.kt").readText()
        val buildService = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/AcsGradleBuildService.kt").readText()

        assertTrue(gradle.contains("jniLibs.srcDir(\"src/main/jniLibs\")"))
        assertTrue(manager.contains("const val BUNDLED_AAPT2_LIBRARY_NAME = \"libaapt2.so\""))
        assertTrue(manager.contains("File(context.applicationInfo.nativeLibraryDir, BUNDLED_AAPT2_LIBRARY_NAME)"))
        assertTrue(buildService.contains("AcsEnvironmentManager.bundledAapt2Library(context)"))
        assertTrue(buildService.contains("resolveAapt2Source("))
        assertTrue(buildService.contains("sourceFile.parentFile"))
        assertTrue(buildService.contains("context.applicationInfo.sourceDir"))
        assertTrue(buildService.contains("lib/arm64-v8a/libaapt2.so"))
        assertTrue(buildService.contains("Aapt2Source.ZipEntrySource"))
        assertTrue(buildService.contains("source.fileState()"))
    }

    @Test
    fun aapt2SourceFallsBackToInstalledApkEntry() {
        val root = createTempDirectory("aapt2-source-").toFile()
        val nativeDir = File(root, "native").apply { mkdirs() }
        val installedApk = File(root, "installed.apk")
        val expected = byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 1, 2, 3, 4)
        ZipOutputStream(installedApk.outputStream()).use { output ->
            output.putNextEntry(ZipEntry(Aapt2Source.APK_ENTRY_PATH))
            output.write(expected)
            output.closeEntry()
        }

        val source = requireNotNull(AcsGradleBuildService.resolveAapt2SourceForTest(nativeDir, installedApk))
        val copied = File(root, "copied-aapt2")
        source.copyTo(copied)

        assertTrue(source is Aapt2Source.ZipEntrySource)
        assertArrayEquals(expected, copied.readBytes())
        assertEquals(expected.size.toLong(), source.fileState().length)
    }

    @Test
    fun aapt2SourceSearchesAbiSplitWhenBaseApkHasNoEntry() {
        val root = createTempDirectory("aapt2-split-").toFile()
        val nativeDir = File(root, "native").apply { mkdirs() }
        val baseApk = File(root, "base.apk").also { apk ->
            ZipOutputStream(apk.outputStream()).use { }
        }
        val splitApk = File(root, "split_config.arm64_v8a.apk")
        val expected = byteArrayOf(9, 8, 7, 6)
        ZipOutputStream(splitApk.outputStream()).use { output ->
            output.putNextEntry(ZipEntry(Aapt2Source.APK_ENTRY_PATH))
            output.write(expected)
            output.closeEntry()
        }

        val source = requireNotNull(
            AcsGradleBuildService.resolveAapt2SourceForTest(nativeDir, listOf(baseApk, splitApk))
        )
        val copied = File(root, "copied-split-aapt2")
        source.copyTo(copied)

        assertTrue(source is Aapt2Source.ZipEntrySource)
        assertArrayEquals(expected, copied.readBytes())
    }
}
