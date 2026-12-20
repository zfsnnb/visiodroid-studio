package com.zfsn.visiodroidstudio.mcp

class McpSessionGeneration(private val sessionId: String) {
    fun isCurrent(candidateSessionId: String): Boolean = sessionId == candidateSessionId
}
