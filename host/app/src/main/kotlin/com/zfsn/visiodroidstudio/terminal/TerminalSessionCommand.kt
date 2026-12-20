package com.zfsn.visiodroidstudio.terminal

import java.io.File

data class TerminalSessionCommand(
    val executable: String,
    val arguments: List<String>,
    val environment: List<String>,
    val hostWorkingDirectory: String,
    val guestWorkingDirectory: String,
    val sessionDirectory: String,
    val scrollbackRows: Int,
) {
    fun argumentArray(): Array<String> = arguments.toTypedArray()

    fun environmentArray(): Array<String> = environment.toTypedArray()
}

class TerminalSessionCommandBuilder(private val paths: TerminalPaths) {
    fun build(
        sessionId: String,
        executable: String,
        arguments: List<String>,
        environment: List<String>,
        guestWorkingDirectory: String = paths.home.path,
        scrollbackRows: Int = TermuxTerminalSessionFactory.DEFAULT_SCROLLBACK_ROWS,
    ): TerminalSessionCommand {
        require(isSafeTerminalSessionId(sessionId)) { "sessionId must be a safe path segment" }
        require(executable.isNotBlank()) { "executable must not be blank" }
        require(scrollbackRows > 0) { "scrollbackRows must be positive" }

        val sessionsRoot = paths.sessions.absoluteFile.toPath().normalize().toFile()
        val sessionDirectory = File(sessionsRoot, sessionId).absoluteFile.toPath().normalize().toFile()
        require(sessionDirectory.parentFile == sessionsRoot) {
            "sessionDirectory must stay under TerminalPaths.sessions"
        }
        val sessionEnvironment = linkedMapOf<String, String>()
        environment.forEach { variable ->
            val separator = variable.indexOf('=')
            require(separator > 0) { "Environment variables must use NAME=value" }
            val name = variable.substring(0, separator)
            require(ENVIRONMENT_NAME.matches(name)) { "Invalid environment variable name: $name" }
            sessionEnvironment[name] = variable.substring(separator + 1)
        }
        sessionEnvironment["HOME"] = paths.home.path
        sessionEnvironment["PATH"] = "${paths.bin.path}:$DEFAULT_SYSTEM_PATH"

        return TerminalSessionCommand(
            executable = executable,
            arguments = arguments.toList(),
            environment = sessionEnvironment.map { (name, value) -> "$name=$value" },
            hostWorkingDirectory = sessionDirectory.path,
            guestWorkingDirectory = guestWorkingDirectory,
            sessionDirectory = sessionDirectory.path,
            scrollbackRows = scrollbackRows,
        )
    }

    companion object {
        const val DEFAULT_SYSTEM_PATH = "/system/bin:/system/xbin"

        private val ENVIRONMENT_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")
    }
}
