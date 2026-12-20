package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorFileTypeDetectorTest {
    @Test
    fun textExtensionWithNulBytesIsBinary() {
        assertEquals(
            EditorFileViewType.UNSUPPORTED_BINARY,
            classifyEditorFileViewType("kt", byteArrayOf('v'.code.toByte(), 0, 'd'.code.toByte()), exists = true)
        )
    }

    @Test
    fun textExtensionWithImageHeaderIsImage() {
        assertEquals(
            EditorFileViewType.IMAGE,
            classifyEditorFileViewType(
                "txt",
                byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(), 0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte()),
                exists = true
            )
        )
    }

    @Test
    fun explicitImageExtensionRemainsImageWithoutSample() {
        assertEquals(
            EditorFileViewType.IMAGE,
            classifyEditorFileViewType("png", ByteArray(0), exists = true)
        )
    }

    @Test
    fun ordinaryTextSampleRemainsText() {
        assertEquals(
            EditorFileViewType.TEXT,
            classifyEditorFileViewType("json", "{\"ready\":true}".toByteArray(), exists = true)
        )
    }

    @Test
    fun audioExtensionDetectedAsMediaEvenWithNulBytes() {
        assertEquals(
            EditorFileViewType.MEDIA,
            classifyEditorFileViewType("mp3", byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), 3.toByte(), 0, 0, 0), exists = true)
        )
    }

    @Test
    fun videoExtensionDetectedAsMediaWithoutSample() {
        assertEquals(
            EditorFileViewType.MEDIA,
            classifyEditorFileViewType("mp4", ByteArray(0), exists = true)
        )
    }

    @Test
    fun mkvExtensionDetectedAsMedia() {
        assertEquals(
            EditorFileViewType.MEDIA,
            classifyEditorFileViewType("mkv", byteArrayOf(0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte(), 0, 0, 0, 0), exists = true)
        )
    }
}
