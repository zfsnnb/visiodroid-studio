package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NativePackagingLayoutTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun verifiesEverySelectedAbiAndElfMachineIncludingX86() {
        val apk = temp.newFile("native-valid.apk")
        writeApk(apk, "arm64-v8a" to 183, "armeabi-v7a" to 40, "x86" to 3, "x86_64" to 62)

        val report = NativePackagingLayout.verifyApk(
            apk,
            listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"),
            nativeEnabled = true
        )

        assertTrue(report.contains("ELF=verified"))
    }

    @Test
    fun rejectsUnselectedNativeAbi() {
        val apk = temp.newFile("native-stale.apk")
        writeApk(apk, "arm64-v8a" to 183, "x86_64" to 62)

        val error = runCatching {
            NativePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), nativeEnabled = true)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("ABI 不精确"))
    }

    @Test
    fun rejectsWrongElfMachineWithClearChineseError() {
        val apk = temp.newFile("native-wrong-machine.apk")
        writeApk(apk, "arm64-v8a" to 40)

        val error = runCatching {
            NativePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), nativeEnabled = true)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("ELF 架构不匹配"))
    }

    @Test
    fun rejectsTwentyByteElfPrefixAsTruncatedHeader() {
        val apk = temp.newFile("native-truncated.apk")
        writeRawApk(apk, "arm64-v8a", elfHeader("arm64-v8a", 183).copyOf(20))

        val error = runCatching {
            NativePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), nativeEnabled = true)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("ELF 头不完整"))
    }

    @Test
    fun acceptsMinimalCompleteElf32AndElf64Headers() {
        val apk = temp.newFile("native-minimal.apk")
        writeApk(apk, "armeabi-v7a" to 40, "arm64-v8a" to 183)

        val report = NativePackagingLayout.verifyApk(
            apk,
            listOf("armeabi-v7a", "arm64-v8a"),
            nativeEnabled = true
        )

        assertTrue(report.contains("ELF=verified"))
    }

    @Test
    fun rejectsWrongElfTypeAndIdentificationVersion() {
        val wrongType = elfHeader("arm64-v8a", 183).apply { this[16] = 2 }
        val wrongVersion = elfHeader("arm64-v8a", 183).apply { this[6] = 0 }
        val typeApk = temp.newFile("native-wrong-type.apk")
        val versionApk = temp.newFile("native-wrong-version.apk")
        writeRawApk(typeApk, "arm64-v8a", wrongType)
        writeRawApk(versionApk, "arm64-v8a", wrongVersion)

        val typeError = runCatching {
            NativePackagingLayout.verifyApk(typeApk, listOf("arm64-v8a"), nativeEnabled = true)
        }.exceptionOrNull()
        val versionError = runCatching {
            NativePackagingLayout.verifyApk(versionApk, listOf("arm64-v8a"), nativeEnabled = true)
        }.exceptionOrNull()

        assertTrue(typeError?.message.orEmpty().contains("ET_DYN"))
        assertTrue(versionError?.message.orEmpty().contains("EI_VERSION"))
    }

    private fun writeApk(apk: File, vararg libraries: Pair<String, Int>) {
        ZipOutputStream(apk.outputStream()).use { zip ->
            libraries.forEach { (abi, machine) ->
                zip.putNextEntry(ZipEntry("lib/$abi/libvdsuser.so"))
                zip.write(elfHeader(abi, machine))
                zip.closeEntry()
            }
        }
    }

    private fun writeRawApk(apk: File, abi: String, bytes: ByteArray) {
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("lib/$abi/libvdsuser.so"))
            zip.write(bytes)
            zip.closeEntry()
        }
    }

    private fun elfHeader(abi: String, machine: Int): ByteArray {
        val elf64 = abi == "arm64-v8a" || abi == "x86_64"
        return ByteArray(if (elf64) 64 else 52).apply {
        this[0] = 0x7f
        this[1] = 69
        this[2] = 76
        this[3] = 70
        this[4] = (if (elf64) 2 else 1).toByte()
        this[5] = 1
        this[6] = 1
        this[16] = 3
        this[18] = (machine and 0xff).toByte()
        this[19] = ((machine shr 8) and 0xff).toByte()
        this[20] = 1
        val headerSizeOffset = if (elf64) 52 else 40
        val headerSize = size
        this[headerSizeOffset] = (headerSize and 0xff).toByte()
        this[headerSizeOffset + 1] = ((headerSize shr 8) and 0xff).toByte()
        }
    }
}
