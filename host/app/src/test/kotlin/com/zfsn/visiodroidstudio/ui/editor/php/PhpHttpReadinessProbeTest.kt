package com.zfsn.visiodroidstudio.ui.editor.php

import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpHttpReadinessProbeTest {
    private val healthFileName = PhpHealthProtocol.ENDPOINT_PATH.removePrefix("/")
    private val healthResponse = PhpHealthProtocol.responseFor("/project/a", 5510)

    @Test
    fun acceptsExpectedHealthFileResponse() {
        val body = healthResponse
        withHttpServer("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body") { port, requestLine ->
            assertTrue(PhpHttpReadinessProbe.isReady("127.0.0.1", port, healthResponse, 1_000))
            assertEquals("GET /$healthFileName HTTP/1.1", requestLine())
        }
    }

    @Test
    fun rejectsErrorHttpStatus() {
        withHttpServer("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\n\r\n") { port, _ ->
            assertFalse(PhpHttpReadinessProbe.isReady("127.0.0.1", port, healthResponse, 1_000))
        }
    }

    @Test
    fun rootRoute404DoesNotAffectHealthReadiness() {
        ServerSocket(0).use { server ->
            val worker = thread {
                repeat(2) {
                    server.accept().use { socket ->
                        val requestLine = socket.getInputStream().bufferedReader().readLine().orEmpty()
                        val response = if (requestLine.startsWith("GET /$healthFileName ")) {
                            val body = healthResponse
                            "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body"
                        } else {
                            "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n"
                        }
                        socket.getOutputStream().write(response.toByteArray())
                        socket.getOutputStream().flush()
                    }
                }
            }

            val root = URL("http://127.0.0.1:${server.localPort}/").openConnection() as HttpURLConnection
            assertEquals(404, root.responseCode)
            root.disconnect()
            assertTrue(PhpHttpReadinessProbe.isReady("127.0.0.1", server.localPort, healthResponse, 1_000))
            worker.join(1_000)
        }
    }

    @Test
    fun rejectsSuccessfulStatusWithUnexpectedHealthBody() {
        withHttpServer("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nwrong") { port, _ ->
            assertFalse(PhpHttpReadinessProbe.isReady("127.0.0.1", port, healthResponse, 1_000))
        }
    }

    @Test
    fun healthResponseBindsCanonicalProjectAndPort() {
        val expected = PhpHealthProtocol.responseFor("/project/a", 5510)

        assertEquals(expected, PhpHealthProtocol.responseFor("/project/a/../a", 5510))
        assertFalse(expected == PhpHealthProtocol.responseFor("/project/b", 5510))
        assertFalse(expected == PhpHealthProtocol.responseFor("/project/a", 5511))
        assertFalse(expected == PhpHealthProtocol.responseFor("/project/a", 5510, snapshotGeneration = 2L))
        assertFalse(expected == PhpHealthProtocol.responseFor("/project/a", 5510, runtimeGeneration = 2L))
    }

    @Test
    fun rejectsHealthyPhpServerOwnedByAnotherProjectOnSamePort() {
        ServerSocket(0).use { server ->
            val projectAResponse = PhpHealthProtocol.responseFor("/project/a", server.localPort)
            val worker = thread {
                server.accept().use { socket ->
                    socket.getInputStream().bufferedReader().readLine()
                    val response = "HTTP/1.1 200 OK\r\nContent-Length: ${projectAResponse.length}\r\n\r\n$projectAResponse"
                    socket.getOutputStream().write(response.toByteArray())
                    socket.getOutputStream().flush()
                }
            }

            val projectBResponse = PhpHealthProtocol.responseFor("/project/b", server.localPort)
            assertFalse(PhpHttpReadinessProbe.isReady("127.0.0.1", server.localPort, projectBResponse, 1_000))
            worker.join(1_000)
        }
    }

    @Test
    fun responseMatcherReadsAtMostConfiguredLimitPlusOneByte() {
        var bytesRead = 0
        val oversized = object : FilterInputStream(ByteArrayInputStream(ByteArray(4_096) { 'x'.code.toByte() })) {
            override fun read(): Int = super.read().also { if (it >= 0) bytesRead++ }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, length).also { if (it > 0) bytesRead += it }
        }

        assertFalse(PhpHttpReadinessProbe.matchesExpectedBody(oversized, healthResponse))
        assertTrue(bytesRead <= PhpHealthProtocol.MAX_RESPONSE_BYTES + 1)
    }

    @Test
    fun rejectsTcpListenerWithoutHttpResponse() {
        ServerSocket(0).use { server ->
            val accepted = CountDownLatch(1)
            val worker = thread {
                server.accept().use {
                    accepted.countDown()
                    Thread.sleep(300)
                }
            }
            assertFalse(PhpHttpReadinessProbe.isReady("127.0.0.1", server.localPort, healthResponse, 100))
            assertTrue(accepted.await(1, TimeUnit.SECONDS))
            worker.join(1_000)
        }
    }

    private fun withHttpServer(response: String, assertion: (Int, () -> String?) -> Unit) {
        ServerSocket(0).use { server ->
            val requestLine = AtomicReference<String?>()
            val worker = thread {
                server.accept().use { socket ->
                    requestLine.set(socket.getInputStream().bufferedReader().readLine())
                    socket.getOutputStream().write(response.toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            assertion(server.localPort, requestLine::get)
            worker.join(1_000)
        }
    }
}
