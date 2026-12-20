package com.zfsn.visiodroidstudio.terminal

data class TerminalSessionRecord(
    val id: String,
    val name: String,
    val workingDirectory: String,
    val createdAt: Long,
    val selected: Boolean,
    val pendingCommand: String?,
    val guestWorkingDirectory: String? = null,
    val projectPath: String? = null,
)
