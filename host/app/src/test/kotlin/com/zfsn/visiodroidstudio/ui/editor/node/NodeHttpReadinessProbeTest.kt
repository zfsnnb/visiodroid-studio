package com.zfsn.visiodroidstudio.ui.editor.node

import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeHttpReadinessProbeTest {
    @Test
    fun healthResponseBindsLogicalProjectSnapshotAndRuntimeGeneration() {
        val identity = NodePreviewIdentity("project-a", 43210, "/cache/snapshot", 7L)

        val expected = NodeHttpReadinessProbe.expectedBody(identity, 11L)

        assertFalse(expected == NodeHttpReadinessProbe.expectedBody(identity.copy(snapshotGeneration = 8L), 11L))
        assertFalse(expected == NodeHttpReadinessProbe.expectedBody(identity, 12L))
        assertFalse(expected == NodeHttpReadinessProbe.expectedBody(identity.copy(canonicalProjectPath = "project-b"), 11L))
    }

    @Test
    fun acceptsOnlyExpectedTargetHealthResponse() {
        val identity = NodePreviewIdentity("project-a", 43210)
        val expectedBody = NodeHttpReadinessProbe.expectedBody(identity, 7)
        ServerSocket(0).use { server ->
            val worker = thread {
                server.accept().use { socket ->
                    socket.getInputStream().bufferedReader().readLine()
                    val body = expectedBody
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
                    socket.getOutputStream().flush()
                }
            }

            assertTrue(NodeHttpReadinessProbe.isReady("127.0.0.1", server.localPort, expectedBody, 1_000))
            worker.join(1_000)
        }
    }

    @Test
    fun rejectsTcpListenerWithoutHttpResponse() {
        ServerSocket(0).use { server ->
            val worker = thread {
                server.accept().use { Thread.sleep(300) }
            }

            assertFalse(NodeHttpReadinessProbe.isReady("127.0.0.1", server.localPort, "expected", 100))
            worker.join(1_000)
        }
    }

    @Test
    fun rejectsUnrelatedSuccessfulApplicationResponse() {
        ServerSocket(0).use { server ->
            val worker = thread {
                server.accept().use { socket ->
                    socket.getInputStream().bufferedReader().readLine()
                    val body = "application-home"
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            assertFalse(NodeHttpReadinessProbe.isReady("127.0.0.1", server.localPort, "vds-node:project-a:7", 1_000))
            worker.join(1_000)
        }
    }
}
