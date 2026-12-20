package com.zfsn.visiodroidstudio.node

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class NodePackagingLayoutTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun normalizeSelectedAbisFiltersUnsupportedValuesAndDuplicates() {
        assertEquals(
            listOf("arm64-v8a", "x86_64"),
            NodePackagingLayout.normalizeSelectedAbis(
                listOf("arm64-v8a", "bad-abi", "arm64-v8a", "x86_64"),
                fallbackAbi = "armeabi-v7a"
            )
        )
        assertEquals(
            listOf("armeabi-v7a"),
            NodePackagingLayout.normalizeSelectedAbis(emptyList(), fallbackAbi = "armeabi-v7a")
        )
    }

    @Test
    fun identicalFileVerificationAcceptsMatchingContent() {
        val source = temp.newFile("source.so").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val target = temp.newFile("target.so").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        NodePackagingLayout.requireIdenticalFiles(source, target)
    }

    @Test(expected = IllegalArgumentException::class)
    fun identicalFileVerificationRejectsDifferentContent() {
        val source = temp.newFile("different-source.so").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val target = temp.newFile("different-target.so").apply { writeBytes(byteArrayOf(1, 2, 3, 5)) }

        NodePackagingLayout.requireIdenticalFiles(source, target)
    }

    @Test
    fun resetRuntimeAssetsRemovesTemplateAndHistoricalRuntimeCopies() {
        val runtimeAssets = temp.newFolder("assets", "node-runtime")
        File(runtimeAssets, "arm64-v8a/bin/arm64-v8a/libnode.so").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(9))
        }
        File(runtimeAssets, "x86_64/history.txt").apply {
            parentFile.mkdirs()
            writeText("stale")
        }

        NodePackagingLayout.resetRuntimeAssets(runtimeAssets)

        assertTrue(runtimeAssets.isDirectory)
        assertTrue(runtimeAssets.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun removeAssetNativeLibraryCopiesKeepsTheRestOfSelectedRuntime() {
        val runtimeAssets = temp.newFolder("runtime")
        val libnode = File(runtimeAssets, "arm64-v8a/bin/arm64-v8a/libnode.so").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(9))
        }
        val libcxx = File(runtimeAssets, "arm64-v8a/bin/arm64-v8a/libc++_shared.so").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(9))
        }
        val runtimeFile = File(runtimeAssets, "arm64-v8a/lib/node_modules/npm/package.json").apply {
            parentFile.mkdirs()
            writeText("{}")
        }

        NodePackagingLayout.removeAssetNativeLibraryCopies(runtimeAssets)

        assertFalse(libnode.exists())
        assertFalse(libcxx.exists())
        assertTrue(runtimeFile.isFile)
    }

    @Test
    fun pruneNativeNodeLibrariesPreservesPhpAndBusinessLibraries() {
        val nativeRoot = temp.newFolder("jniLibs")
        val selectedLibnode = nativeFile(nativeRoot, "arm64-v8a", "libnode.so")
        val selectedPhp = nativeFile(nativeRoot, "arm64-v8a", "libphp.so")
        val staleLibnode = nativeFile(nativeRoot, "x86_64", "libnode.so")
        val staleWrapper = nativeFile(nativeRoot, "x86_64", "libvdsnode.so")
        val otherLibcxx = nativeFile(nativeRoot, "x86_64", "libc++_shared.so")
        val business = nativeFile(nativeRoot, "x86_64", "libbusiness.so")

        NodePackagingLayout.pruneNativeNodeLibraries(nativeRoot, listOf("arm64-v8a"), runtimeEnabled = true)

        assertTrue(selectedLibnode.isFile)
        assertTrue(selectedPhp.isFile)
        assertFalse(staleLibnode.exists())
        assertFalse(staleWrapper.exists())
        assertTrue(otherLibcxx.isFile)
        assertTrue(business.isFile)
    }

    @Test
    fun disabledRuntimeRemovesNodeAssetsAndAllNativeNodeLibraries() {
        val runtimeAssets = temp.newFolder("disabled-assets")
        File(runtimeAssets, "arm64-v8a/runtime.txt").apply { parentFile.mkdirs(); writeText("runtime") }
        val nativeRoot = temp.newFolder("disabled-jni")
        val libnode = nativeFile(nativeRoot, "arm64-v8a", "libnode.so")
        val wrapper = nativeFile(nativeRoot, "x86_64", "libvdsnode.so")
        val php = nativeFile(nativeRoot, "x86_64", "libphp.so")

        NodePackagingLayout.cleanDisabledRuntime(runtimeAssets, nativeRoot)

        assertFalse(runtimeAssets.exists())
        assertFalse(libnode.exists())
        assertFalse(wrapper.exists())
        assertTrue(php.isFile)
    }

    @Test(expected = IllegalArgumentException::class)
    fun preparedLayoutRejectsUnselectedRuntimeAbi() {
        val assets = temp.newFolder("prepared-assets-stale-abi")
        File(assets, "arm64-v8a/lib/node_modules/npm/package.json").apply { parentFile.mkdirs(); writeText("{}") }
        File(assets, "x86_64/runtime.txt").apply { parentFile.mkdirs(); writeText("stale") }
        val native = temp.newFolder("prepared-native-stale-abi")
        nativeFile(native, "arm64-v8a", "libnode.so")

        NodePackagingLayout.verifyPreparedLayout(assets, native, listOf("arm64-v8a"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun preparedLayoutRejectsAssetLibnodeAtAnyDepth() {
        val assets = temp.newFolder("prepared-assets-libnode")
        File(assets, "arm64-v8a/lib/node_modules/npm/package.json").apply { parentFile.mkdirs(); writeText("{}") }
        File(assets, "arm64-v8a/bin/arm64-v8a/libnode.so").apply { parentFile.mkdirs(); writeBytes(ByteArray(4)) }
        val native = temp.newFolder("prepared-native-libnode")
        nativeFile(native, "arm64-v8a", "libnode.so")

        NodePackagingLayout.verifyPreparedLayout(assets, native, listOf("arm64-v8a"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun preparedLayoutRejectsAssetLibcxxAtAnyDepth() {
        val assets = temp.newFolder("prepared-assets-libcxx")
        File(assets, "arm64-v8a/lib/node_modules/npm/package.json").apply { parentFile.mkdirs(); writeText("{}") }
        File(assets, "arm64-v8a/bin/arm64-v8a/libc++_shared.so").apply { parentFile.mkdirs(); writeBytes(ByteArray(4)) }
        val native = temp.newFolder("prepared-native-libcxx")
        nativeFile(native, "arm64-v8a", "libnode.so")

        NodePackagingLayout.verifyPreparedLayout(assets, native, listOf("arm64-v8a"))
    }

    @Test
    fun preparedLayoutAcceptsExactlyOneSelectedNativeLibnode() {
        val assets = temp.newFolder("prepared-assets-valid")
        File(assets, "arm64-v8a/lib/node_modules/npm/package.json").apply { parentFile.mkdirs(); writeText("{}") }
        val native = temp.newFolder("prepared-native-valid")
        nativeFile(native, "arm64-v8a", "libnode.so")

        NodePackagingLayout.verifyPreparedLayout(assets, native, listOf("arm64-v8a"))
    }

    @Test
    fun verifiesExactArm64ApkZipLayout() {
        val apk = temp.newFile("valid.apk")
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so",
            "lib/x86_64/libphp.so"
        )
        val expectedNativeRoot = temp.newFolder("valid-expected-native")
        extractNodeNativeLibraries(apk, expectedNativeRoot)

        val report = NodePackagingLayout.verifyApk(
            apk,
            listOf("arm64-v8a"),
            runtimeEnabled = true,
            expectedNativeRoot = expectedNativeRoot
        )

        assertTrue(report.contains("assets/node-runtime ABI=[arm64-v8a]"))
        assertTrue(report.contains("libnode.so=lib/arm64-v8a/libnode.so"))
    }

    @Test
    fun rejectsApkWhoseNodeTripletDiffersFromPreparedLibraries() {
        val apk = temp.newFile("native-content-mismatch.apk")
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so"
        )
        val expectedNativeRoot = temp.newFolder("mismatch-expected-native")
        extractNodeNativeLibraries(apk, expectedNativeRoot)
        File(expectedNativeRoot, "arm64-v8a/libnode.so").appendBytes(byteArrayOf(1))

        val error = runCatching {
            NodePackagingLayout.verifyApk(
                apk,
                listOf("arm64-v8a"),
                runtimeEnabled = true,
                expectedNativeRoot = expectedNativeRoot
            )
        }.exceptionOrNull() ?: throw AssertionError("Expected native content verification failure")

        assertTrue(error.message.orEmpty().contains("内容不一致"))
    }

    @Test
    fun writesVerifiedArm64AcceptanceFixtureApk() {
        val apk = File("build/outputs/fixtures/node-arm64-layout-fixture.apk")
        apk.parentFile.mkdirs()
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so"
        )

        val report = NodePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), runtimeEnabled = true)

        assertTrue(report.contains("assets/node-runtime ABI=[arm64-v8a]"))
        assertTrue(report.contains("libnode.so=lib/arm64-v8a/libnode.so"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsApkContainingAssetLibnodeCopy() {
        val apk = temp.newFile("duplicate.apk")
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/bin/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so"
        )

        NodePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), runtimeEnabled = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsApkContainingAssetLibcxxCopy() {
        val apk = temp.newFile("duplicate-libcxx.apk")
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/bin/arm64-v8a/libc++_shared.so",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so"
        )

        NodePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), runtimeEnabled = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLibnodeOutsideTheSelectedNativeDirectory() {
        val apk = temp.newFile("rogue-libnode.apk")
        writeZip(
            apk,
            "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
            "lib/arm64-v8a/libnode.so",
            "lib/arm64-v8a/libvdsnode.so",
            "lib/arm64-v8a/libc++_shared.so",
            "unknown/libnode.so"
        )

        NodePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), runtimeEnabled = true)
    }

    @Test
    fun rejectsLibnodeForTheWrongElfMachine() {
        val apk = temp.newFile("wrong-machine.apk")
        val libnodePath = "lib/arm64-v8a/libnode.so"
        writeZipWithElf(
            apk,
            listOf(
                "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
                libnodePath,
                "lib/arm64-v8a/libvdsnode.so",
                "lib/arm64-v8a/libc++_shared.so"
            ),
            mapOf(libnodePath to ElfFixture(elfClass = 2, machine = 62, size = LIBNODE_TEST_SIZE))
        )

        assertVerifyFails(apk, "ABI arm64-v8a")
        assertVerifyFails(apk, "e_machine=183")
    }

    @Test
    fun rejectsLibnodeBelowOneMiB() {
        val apk = temp.newFile("small-libnode.apk")
        val libnodePath = "lib/arm64-v8a/libnode.so"
        writeZipWithElf(
            apk,
            listOf(
                "assets/node-runtime/arm64-v8a/lib/node_modules/npm/package.json",
                libnodePath,
                "lib/arm64-v8a/libvdsnode.so",
                "lib/arm64-v8a/libc++_shared.so"
            ),
            mapOf(libnodePath to ElfFixture(elfClass = 2, machine = 183, size = 4 * 1024))
        )

        assertVerifyFails(apk, "至少 1048576 字节")
    }

    private fun nativeFile(root: File, abi: String, name: String): File = File(root, "$abi/$name").apply {
        parentFile.mkdirs()
        writeBytes(ByteArray(4))
    }

    private fun writeZip(target: File, vararg names: String) {
        writeZipWithElf(target, names.toList())
    }

    private fun extractNodeNativeLibraries(apk: File, targetRoot: File) {
        ZipFile(apk).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.startsWith("lib/arm64-v8a/") }
                .forEach { entry ->
                    val target = File(targetRoot, entry.name.removePrefix("lib/"))
                    target.parentFile.mkdirs()
                    zip.getInputStream(entry).use { input -> target.outputStream().use(input::copyTo) }
                }
        }
    }

    private fun writeZipWithElf(target: File, names: List<String>, overrides: Map<String, ElfFixture> = emptyMap()) {
        ZipOutputStream(target.outputStream()).use { zip ->
            names.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                val fixture = overrides[name] ?: defaultElfFixture(name)
                if (fixture == null) {
                    zip.write(byteArrayOf(1))
                } else {
                    writeElf(zip, fixture)
                }
                zip.closeEntry()
            }
        }
    }

    private fun defaultElfFixture(name: String): ElfFixture? {
        val abi = name.split('/').getOrNull(1)
        val identity = when (abi) {
            "arm64-v8a" -> 2 to 183
            "armeabi-v7a" -> 1 to 40
            "x86_64" -> 2 to 62
            else -> return null
        }
        return when (name.substringAfterLast('/')) {
            "libnode.so" -> ElfFixture(identity.first, identity.second, LIBNODE_TEST_SIZE)
            "libvdsnode.so" -> ElfFixture(identity.first, identity.second, WRAPPER_TEST_SIZE)
            else -> null
        }
    }

    private fun writeElf(zip: ZipOutputStream, fixture: ElfFixture) {
        val header = ByteArray(64)
        header[0] = 0x7f
        header[1] = 69
        header[2] = 76
        header[3] = 70
        header[4] = fixture.elfClass.toByte()
        header[5] = 1
        header[18] = (fixture.machine and 0xff).toByte()
        header[19] = ((fixture.machine ushr 8) and 0xff).toByte()
        zip.write(header)
        val block = ByteArray(8 * 1024)
        var remaining = fixture.size - header.size
        while (remaining > 0) {
            val count = minOf(block.size, remaining)
            zip.write(block, 0, count)
            remaining -= count
        }
    }

    private fun assertVerifyFails(apk: File, expectedMessage: String) {
        val error = runCatching {
            NodePackagingLayout.verifyApk(apk, listOf("arm64-v8a"), runtimeEnabled = true)
        }.exceptionOrNull() ?: throw AssertionError("Expected verification failure containing: $expectedMessage")
        assertTrue("Unexpected error: ${error.message}", error.message.orEmpty().contains(expectedMessage))
    }

    private data class ElfFixture(val elfClass: Int, val machine: Int, val size: Int)

    companion object {
        private const val LIBNODE_TEST_SIZE = 1024 * 1024 + 64
        private const val WRAPPER_TEST_SIZE = 2 * 1024
    }
}
