package com.zfsn.visiodroidstudio.terminal

import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient

class TermuxTerminalRuntimeFactory(
    private val commandProvider: TerminalLaunchCommandProvider,
    private val sessionFactory: TermuxTerminalSessionFactory,
    private val client: TerminalSessionClient,
    private val settingsProvider: () -> TerminalSettings = { TerminalSettings() },
) {
    fun create(record: TerminalSessionRecord): TerminalSession = commandProvider.create(
        record = record,
        scrollbackRows = settingsProvider().scrollbackRows,
    ) { command, finalValidator ->
        sessionFactory.createLocked(command, client, finalValidator)
    }
}
