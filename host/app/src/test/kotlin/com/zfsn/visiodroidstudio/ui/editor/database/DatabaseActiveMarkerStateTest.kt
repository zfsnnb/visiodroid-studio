package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseActiveMarkerStateTest {
    @Test
    fun markerRequiresMatchingProjectAndActiveLifecycleTarget() {
        val marker = DatabaseActiveMarker("/project/a", "mariadb:/project/a:55306")

        assertTrue(DatabaseActiveMarkerState.isValid(marker, "/project/a", "mariadb:/project/a:55306"))
        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/b", "mariadb:/project/a:55306"))
        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/a", "target-b"))
        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/a", null))
    }

    @Test
    fun unrelatedTcpListenerCannotValidateStaleMarker() {
        val marker = DatabaseActiveMarker("/project/a", "mariadb:/project/a:55306")

        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/a", null))
    }
}
