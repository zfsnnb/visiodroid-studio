package com.zfsn.visiodroidstudio.terminal

import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient

class TermuxTerminalSessionFactory(
    private val directoryPreparer: TerminalSessionDirectoryPreparer,
    private val sessionCreator: (
        executable: String,
        workingDirectory: String,
        arguments: Array<String>,
        environment: Array<String>,
        scrollbackRows: Int,
        client: TerminalSessionClient,
    ) -> TerminalSession = ::createTermuxSession,
    private val sessionInitializer: (TerminalSession) -> Unit = {},
) {
    fun createLocked(
        command: TerminalSessionCommand,
        client: TerminalSessionClient,
        finalValidator: () -> Unit,
    ): TerminalSession = synchronized(sessionCreationLock) {
        directoryPreparer.prepare(command)
        val hostWorkingDirectory = directoryPreparer.validatePrepared(command)
        finalValidator()
        var created: TerminalSession? = null
        try {
            created = sessionCreator(
                command.executable,
                hostWorkingDirectory.path,
                command.argumentArray(),
                command.environmentArray(),
                command.scrollbackRows,
                client,
            )
            sessionInitializer(created)
            created
        } catch (failure: Exception) {
            try {
                created?.finishIfRunning()
            } catch (cleanupFailure: Exception) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    companion object {
        const val DEFAULT_SCROLLBACK_ROWS = 2_000

        private val sessionCreationLock = Any()

        private fun createTermuxSession(
            executable: String,
            workingDirectory: String,
            arguments: Array<String>,
            environment: Array<String>,
            scrollbackRows: Int,
            client: TerminalSessionClient,
        ): TerminalSession = TerminalSession(
            executable,
            workingDirectory,
            arguments,
            environment,
            scrollbackRows,
            client,
        )
    }
}
