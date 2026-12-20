package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Test

class PhpOwnershipStateTest {
    @Test
    fun phpIdentityAndOwnerAreValueTypes() {
        val a = PhpIdentity("/project/a", 5510)
        val b = PhpIdentity("/project/a", 5510)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun phpOwnerPersistentDefaultsToFalse() {
        assertFalse(PhpOwner("preview").persistent)
        assertTrue(PhpOwner("database-session", persistent = true).persistent)
    }

    @Test
    fun phpLeaseCarriesIdentityAndOwner() {
        val owner = PhpOwner("preview")
        val identity = PhpIdentity("/project/a", 5510)
        val lease = PhpLease(1L, identity, owner)
        assertEquals(identity, lease.identity)
        assertEquals(owner, lease.owner)
        assertEquals(1L, lease.token)
    }

    @Test
    fun phpAcquireRequestDefaultsToNotCancelled() {
        val request = PhpAcquireRequest(PhpIdentity("/project/a", 5510), PhpOwner("preview"))
        assertFalse(request.cancelled)
        request.cancelled = true
        assertTrue(request.cancelled)
    }

    @Test
    fun cancelledAcquireDoesNotRunCurrentGenerationCheck() {
        val request = PhpAcquireRequest(PhpIdentity("/project/a", 5510), PhpOwner("preview"))
        val checked = AtomicBoolean(false)
        request.cancelled = true

        assertFalse(PhpAcquireCompletion.isSuccessful(request, ready = true) { checked.set(true) })
        assertFalse(checked.get())
    }
}
