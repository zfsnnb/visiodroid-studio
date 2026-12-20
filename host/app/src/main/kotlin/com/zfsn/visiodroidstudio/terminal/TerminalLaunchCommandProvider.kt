package com.zfsn.visiodroidstudio.terminal

interface TerminalLaunchCommandProvider {
    fun <T> create(
        record: TerminalSessionRecord,
        scrollbackRows: Int,
        factory: (TerminalSessionCommand, finalValidator: () -> Unit) -> T,
    ): T
}

class TerminalEnvironmentUnavailableException(message: String) : IllegalStateException(message)

class DefaultTerminalLaunchCommandProvider : TerminalLaunchCommandProvider {
    override fun <T> create(
        record: TerminalSessionRecord,
        scrollbackRows: Int,
        factory: (TerminalSessionCommand, () -> Unit) -> T,
    ): T = throw TerminalEnvironmentUnavailableException("Ubuntu terminal environment is not installed")
}

class UbuntuTerminalLaunchCommandProvider(
    private val paths: TerminalPaths,
    private val nativeLibraryDir: java.io.File,
    private val authorizedProjectsRoot: java.io.File,
) : TerminalLaunchCommandProvider {
    override fun <T> create(
        record: TerminalSessionRecord,
        scrollbackRows: Int,
        factory: (TerminalSessionCommand, () -> Unit) -> T,
    ): T {
        val builder = UbuntuProotCommandBuilder(paths, nativeLibraryDir, authorizedProjectsRoot)
        val project = record.projectPath?.let { java.io.File(it) }
        val guestWorkingDirectory = record.guestWorkingDirectory ?: if (project == null) "/home" else {
            safeProjectGuestPath(project.name)
        }
        return builder.withValidatedCommand(
            sessionId = record.id,
            guestWorkingDirectory = guestWorkingDirectory,
            projectPath = project,
            scrollbackRows = scrollbackRows,
            factory = factory,
        )
    }
}
