package com.zfsn.visiodroidstudio

import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StreamingZipAlignerTest {
    @Test
    fun alignsStoredLibrariesToPageBoundaryAndPreservesEntries() {
        val input = File.createTempFile("vds-unaligned-", ".apk").apply { deleteOnExit() }
        val output = File.createTempFile("vds-aligned-", ".apk").apply { deleteOnExit() }
        val library = ByteArray(32 * 1024 + 17) { (it % 251).toByte() }
        val resource = "resource-table".toByteArray()
        val compressed = ByteArray(128 * 1024) { (it % 97).toByte() }

        ZipOutputStream(input.outputStream().buffered()).use { zip ->
            zip.putStoredEntry("lib/arm64-v8a/libvdsnode.so", library)
            zip.putStoredEntry("resources.arsc", resource)
            zip.putNextEntry(ZipEntry("assets/app.js"))
            zip.write(compressed)
            zip.closeEntry()
        }

        StreamingZipAligner.align(input, output, 4)

        ZipFile(output).use { zip ->
            val libraryEntry = zip.getEntry("lib/arm64-v8a/libvdsnode.so")
            val resourceEntry = zip.getEntry("resources.arsc")
            assertEquals(0L, libraryEntry.dataOffset % (16 * 1024L))
            assertEquals(0L, resourceEntry.dataOffset % 4L)
            assertArrayEquals(library, zip.getInputStream(libraryEntry).use { it.readBytes() })
            assertArrayEquals(resource, zip.getInputStream(resourceEntry).use { it.readBytes() })
            assertArrayEquals(compressed, zip.getInputStream(zip.getEntry("assets/app.js")).use { it.readBytes() })
        }
    }

    private fun ZipOutputStream.putStoredEntry(name: String, bytes: ByteArray) {
        val crc = CRC32().apply { update(bytes) }
        putNextEntry(ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            this.crc = crc.value
        })
        write(bytes)
        closeEntry()
    }
}
