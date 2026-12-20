package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ProjectIdentityTest {
    @Test
    fun existingProjectJsonIdWinsAndIsReusedForBothFiles() {
        val existing = UUID.randomUUID().toString()

        val resolved = ProjectIdentity.resolve(existing, UUID.randomUUID().toString()) { UUID.randomUUID().toString() }

        assertEquals(existing, resolved)
    }

    @Test
    fun detailedConfigIdIsReusedWhenProjectJsonHasNoId() {
        val existing = UUID.randomUUID().toString()

        assertEquals(existing, ProjectIdentity.resolve("", existing) { UUID.randomUUID().toString() })
    }

    @Test
    fun missingIdsCreateAStableUuidValue() {
        val generated = UUID.randomUUID().toString()

        val resolved = ProjectIdentity.resolve("", "", { generated })

        assertEquals(generated, resolved)
        assertTrue(ProjectIdentity.isValid(resolved))
        assertNotEquals("", resolved)
    }

    @Test
    fun existingStableNonUuidIdIsReused() {
        assertEquals("project_2026-07", ProjectIdentity.resolve("project_2026-07", "") { UUID.randomUUID().toString() })
    }
}
