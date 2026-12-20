package com.example.mycompose.shell

import android.content.res.AssetManager
import java.io.IOException
import java.io.InputStream

object NativeVhtmlBridge {
    external fun init(assetManager: AssetManager): Boolean
    external fun open(path: String): Long
    external fun read(handle: Long, buffer: ByteArray, offset: Int, length: Int): Int
    external fun close(handle: Long): Boolean
    external fun threatDetected(): Boolean
}

class NativeVhtmlInputStream(private var handle: Long) : InputStream() {
    override fun read(): Int {
        val one = ByteArray(1)
        val count = read(one, 0, 1)
        return if (count < 0) -1 else one[0].toInt() and 0xff
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
        if (length == 0) return 0
        val current = handle
        if (current == 0L) return -1
        val requested = length.coerceAtMost(16 * 1024)
        val result = NativeVhtmlBridge.read(current, buffer, offset, requested)
        if (result < -1 || result > requested) throw IOException("VHTML native stream failure")
        return result
    }

    override fun close() {
        val current = handle
        if (current != 0L) {
            handle = 0L
            NativeVhtmlBridge.close(current)
        }
    }
}
