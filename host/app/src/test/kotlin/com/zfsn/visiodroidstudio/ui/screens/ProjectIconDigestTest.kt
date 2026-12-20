package com.zfsn.visiodroidstudio.ui.screens

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectIconDigestTest {
    @Test
    fun stableIconCacheKeyUsesProjectAndPersistentIconPaths() {
        assertEquals(
            "project-icon:/projects/demo:/projects/demo/assets/branding/app_icon.png:0:0",
            projectIconStableCacheKey(
                "/projects/demo",
                File("/projects/demo/assets/branding/app_icon.png")
            )
        )
    }

    @Test
    fun sameLengthDifferentContentProducesDifferentCacheDigest() {
        val first = projectIconContentDigest(ByteArrayInputStream("icon-A".toByteArray()))
        val second = projectIconContentDigest(ByteArrayInputStream("icon-B".toByteArray()))

        assertNotEquals(first, second)
    }

    @Test(expected = IOException::class)
    fun consecutiveZeroByteReadsFailWithinABoundedNumberOfAttempts() {
        var attempts = 0
        val input = object : InputStream() {
            override fun read(): Int = 0
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                attempts++
                if (attempts > 16) throw AssertionError("摘要读取未在有限次数内失败")
                return 0
            }
        }

        projectIconContentDigest(input)
    }

    @Test(expected = CancellationException::class)
    fun interruptedDigestReadIsCancelledBeforeReadingInput() {
        Thread.currentThread().interrupt()
        try {
            projectIconContentDigest(object : InputStream() {
                override fun read(): Int = throw AssertionError("取消后不应继续读取")
            })
        } finally {
            Thread.interrupted()
        }
    }

    @Test(expected = CancellationException::class)
    fun digestSupportsExplicitCancellationCallback() {
        projectIconContentDigest(ByteArrayInputStream(ByteArray(0)), isCancelled = { true })
    }
}
