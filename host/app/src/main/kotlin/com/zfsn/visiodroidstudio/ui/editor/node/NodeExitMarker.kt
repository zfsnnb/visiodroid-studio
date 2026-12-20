package com.zfsn.visiodroidstudio.ui.editor.node

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException
import java.io.IOException
import java.util.UUID

internal fun writeNodeExitMarkerIfAbsent(file: File, exitCode: Int): Boolean {
    synchronized(exitMarkerWriteLock) {
        file.parentFile?.mkdirs()
        if (file.exists()) return false
        val pending = File(file.parentFile, "${file.name}.pending-${UUID.randomUUID()}")
        RandomAccessFile(pending, "rw").use { marker ->
            marker.write(exitCode.toString().toByteArray(Charsets.US_ASCII))
            marker.fd.sync()
        }
        return try {
            Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (error: AtomicMoveNotSupportedException) {
            throw IOException("Node exit marker atomic move unsupported: ${error.message}", error)
        } finally {
            if (pending.exists()) pending.delete()
        }
    }
}

internal fun readNodeExitMarker(file: File): Int? = runCatching {
    file.takeIf(File::isFile)?.readText()?.trim()?.toIntOrNull()
}.getOrNull()

private val exitMarkerWriteLock = Any()
