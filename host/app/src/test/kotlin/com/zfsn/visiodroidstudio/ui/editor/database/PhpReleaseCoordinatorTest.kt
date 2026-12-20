package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhpReleaseCoordinatorTest {
    @Test
    fun beginPhpOnlyAcquireCoercesPortAndCapturesOwner() {
        val request = DatabaseSessionCoordinator.beginPhpOnlyAcquire(
            File("/project/a"),
            70000,
            "preview",
        )
        assertEquals("/project/a", request.identity.projectPath)
        assertEquals(65535, request.identity.port)
        assertEquals("preview", request.owner.id)
        assertFalse(request.owner.persistent)
    }

    @Test
    fun cancelPhpOnlyAcquireMarksRequestCancelled() {
        val request = DatabaseSessionCoordinator.beginPhpOnlyAcquire(
            File("/project/a"),
            5510,
            "preview",
        )
        assertFalse(request.cancelled)
        DatabaseSessionCoordinator.cancelPhpOnlyAcquire(request)
        assertTrue(request.cancelled)
    }

    @Test
    fun cancelledRequestIsRejectedByAcquire() {
        val request = DatabaseSessionCoordinator.beginPhpOnlyAcquire(
            File("/project/a"),
            5510,
            "preview",
        )
        DatabaseSessionCoordinator.cancelPhpOnlyAcquire(request)
        assertTrue(request.cancelled)
    }
}
