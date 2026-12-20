package com.zfsn.visiodroidstudio.terminal

import java.util.IdentityHashMap

class TerminalSurfaceOwnershipRegistry<Surface : Any> {
    private val surfacesBySession = mutableMapOf<String, Surface>()
    private val sessionsBySurface = IdentityHashMap<Surface, String>()

    fun attach(sessionId: String, surface: Surface): String? {
        val previousSessionId = sessionsBySurface[surface]
        previousSessionId?.let(surfacesBySession::remove)
        surfacesBySession.remove(sessionId)?.let(sessionsBySurface::remove)
        surfacesBySession[sessionId] = surface
        sessionsBySurface[surface] = sessionId
        return previousSessionId
    }

    fun detach(sessionId: String, surface: Surface): Surface? {
        if (sessionsBySurface[surface] != sessionId || surfacesBySession[sessionId] !== surface) return null
        sessionsBySurface.remove(surface)
        return surfacesBySession.remove(sessionId)
    }

    fun detach(sessionId: String): Surface? {
        val surface = surfacesBySession.remove(sessionId) ?: return null
        sessionsBySurface.remove(surface)
        return surface
    }

    fun surfaceFor(sessionId: String): Surface? = surfacesBySession[sessionId]

    fun sessionFor(surface: Surface): String? = sessionsBySurface[surface]
}
