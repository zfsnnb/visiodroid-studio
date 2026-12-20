package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.atomic.AtomicLong

internal object PhpGeneration {
    private val value = AtomicLong()

    fun next(): Long = value.incrementAndGet()
}

internal object PhpLeaseToken {
    private val value = AtomicLong()

    fun next(): Long = value.incrementAndGet()
}

internal data class PhpReleaseResult(
    val released: Boolean,
    val shouldStop: Boolean,
)

internal class PhpSessionState {
    private val requests = linkedMapOf<Long, PhpAcquireRequest>()
    private var activeIdentity: PhpIdentity? = null
    private var serviceGeneration: Long? = null
    private val leases = linkedMapOf<Long, PhpLease>()

    @Synchronized
    fun begin(identity: PhpIdentity, owner: PhpOwner): PhpAcquireRequest {
        if (activeIdentity != identity) {
            requests.values.forEach { it.cancelled = true }
            requests.clear()
            leases.clear()
            activeIdentity = identity
            serviceGeneration = PhpGeneration.next()
        }
        return PhpAcquireRequest(
            identity = identity,
            owner = owner,
            generation = requireNotNull(serviceGeneration),
            token = PhpLeaseToken.next(),
        ).also { requests[it.token] = it }
    }

    @Synchronized
    fun isCurrent(request: PhpAcquireRequest): Boolean =
        activeIdentity == request.identity && requests[request.token] === request && !request.cancelled

    @Synchronized
    fun publish(request: PhpAcquireRequest): PhpLease? {
        if (!isCurrent(request)) return null
        requests.remove(request.token)
        return PhpLease(request.token, request.identity, request.owner, request.serviceGeneration)
            .also { leases[it.token] = it }
    }

    @Synchronized
    fun cancel(request: PhpAcquireRequest) {
        request.cancelled = true
        requests.remove(request.token)
    }

    @Synchronized
    fun release(candidate: PhpLease): PhpReleaseResult {
        if (candidate.identity != activeIdentity || leases[candidate.token] != candidate) {
            return PhpReleaseResult(released = false, shouldStop = false)
        }
        leases.remove(candidate.token)
        val shouldStop = leases.isEmpty() && requests.isEmpty() && !candidate.owner.persistent
        if (shouldStop) {
            activeIdentity = null
            serviceGeneration = null
        }
        return PhpReleaseResult(released = true, shouldStop = shouldStop)
    }

    @Synchronized
    fun activeLease(): PhpLease? = leases.values.lastOrNull()

    @Synchronized
    fun clear() {
        requests.values.forEach { it.cancelled = true }
        requests.clear()
        activeIdentity = null
        serviceGeneration = null
        leases.clear()
    }
}
