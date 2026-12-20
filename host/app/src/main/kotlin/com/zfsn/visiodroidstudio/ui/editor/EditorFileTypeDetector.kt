package com.zfsn.visiodroidstudio.ui.editor

import java.util.Locale

internal enum class EditorFileViewType { TEXT, IMAGE, MEDIA, UNSUPPORTED_BINARY }

private val explicitImageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

private val explicitMediaExtensions = setOf(
    // 音频
    "mp3", "wav", "ogg", "oga", "aac", "flac", "opus", "m4a", "weba",
    "aiff", "aif", "mid", "midi", "amr", "3gp",
    // 视频
    "mp4", "m4v", "webm", "ogv", "avi", "mov", "qt", "mkv", "flv",
    "wmv", "3gpp", "3g2", "ts", "m2ts", "mts"
)

internal fun classifyEditorFileViewType(
    extension: String,
    sample: ByteArray,
    exists: Boolean
): EditorFileViewType {
    if (!exists) return EditorFileViewType.UNSUPPORTED_BINARY
    val ext = extension.lowercase(Locale.ROOT)
    if (ext in explicitImageExtensions) return EditorFileViewType.IMAGE
    if (ext in explicitMediaExtensions) return EditorFileViewType.MEDIA
    if (sample.isEmpty()) return EditorFileViewType.TEXT
    if (sample.looksLikeImageHeader()) return EditorFileViewType.IMAGE
    if (sample.any { it == 0.toByte() }) return EditorFileViewType.UNSUPPORTED_BINARY
    val controlRatio = sample.count { it.isControlByte() }.toFloat() / sample.size
    return if (controlRatio >= 0.10f) EditorFileViewType.UNSUPPORTED_BINARY else EditorFileViewType.TEXT
}

private fun ByteArray.looksLikeImageHeader(): Boolean {
    val png = size >= 8 &&
        this[0] == 0x89.toByte() && this[1] == 0x50.toByte() &&
        this[2] == 0x4E.toByte() && this[3] == 0x47.toByte() &&
        this[4] == 0x0D.toByte() && this[5] == 0x0A.toByte() &&
        this[6] == 0x1A.toByte() && this[7] == 0x0A.toByte()
    val jpeg = size >= 3 &&
        this[0] == 0xFF.toByte() && this[1] == 0xD8.toByte() && this[2] == 0xFF.toByte()
    val gif = size >= 6 &&
        this[0] == 0x47.toByte() && this[1] == 0x49.toByte() &&
        this[2] == 0x46.toByte() && this[3] == 0x38.toByte() &&
        (this[4] == 0x37.toByte() || this[4] == 0x39.toByte()) && this[5] == 0x61.toByte()
    val bmp = size >= 2 && this[0] == 0x42.toByte() && this[1] == 0x4D.toByte()
    val webp = size >= 12 &&
        this[0] == 0x52.toByte() && this[1] == 0x49.toByte() &&
        this[2] == 0x46.toByte() && this[3] == 0x46.toByte() &&
        this[8] == 0x57.toByte() && this[9] == 0x45.toByte() &&
        this[10] == 0x42.toByte() && this[11] == 0x50.toByte()
    return png || jpeg || gif || bmp || webp
}

private fun Byte.isControlByte(): Boolean {
    val value = toInt() and 0xFF
    return value in 0x00..0x08 || value == 0x0B || value == 0x0C || value in 0x0E..0x1F || value == 0x7F
}
