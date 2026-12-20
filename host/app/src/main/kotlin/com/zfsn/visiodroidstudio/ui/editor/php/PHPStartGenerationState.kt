package com.zfsn.visiodroidstudio.ui.editor.php

internal class PHPStartGenerationState<Identity> {
    var generation = 0L
        private set
    var requestedGeneration: Long? = null
        private set
    var requestedIdentity: Identity? = null
        private set
    var startingGeneration: Long? = null
        private set
    var starting = false
        private set
    val pendingStarts = mutableSetOf<Long>()

    fun request(identity: Identity, runningIdentity: Identity?, runningAlive: Boolean): Long? {
        if (requestedGeneration != null && requestedIdentity == identity) return null
        if (runningAlive && runningIdentity == identity) return null
        generation += 1
        requestedGeneration = generation
        requestedIdentity = identity
        startingGeneration = null
        starting = true
        return generation
    }

    fun accepts(requestGeneration: Long, identity: Identity?): Boolean =
        requestedGeneration == requestGeneration && requestedIdentity == identity

    fun begin(requestGeneration: Long, identity: Identity): Boolean {
        if (!accepts(requestGeneration, identity)) return false
        pendingStarts += requestGeneration
        startingGeneration = requestGeneration
        starting = true
        return true
    }

    fun published(requestGeneration: Long, identity: Identity): Boolean {
        if (!accepts(requestGeneration, identity)) return false
        if (startingGeneration == requestGeneration) startingGeneration = null
        starting = false
        return true
    }

    fun finish(requestGeneration: Long, identity: Identity?) {
        pendingStarts -= requestGeneration
        if (!accepts(requestGeneration, identity)) return
        requestedGeneration = null
        requestedIdentity = null
        if (startingGeneration == requestGeneration) startingGeneration = null
        starting = pendingStarts.isNotEmpty()
    }

    fun invalidate() {
        generation += 1
        requestedGeneration = null
        requestedIdentity = null
        startingGeneration = null
        starting = pendingStarts.isNotEmpty()
    }
}
