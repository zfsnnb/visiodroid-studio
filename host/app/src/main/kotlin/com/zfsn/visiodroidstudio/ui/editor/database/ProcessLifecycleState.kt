package com.zfsn.visiodroidstudio.ui.editor.database

internal object ProcessLifecycleState {
    fun terminationComplete(process: Process): Boolean = !process.isAlive

    fun liveOrNull(process: Process?): Process? = process?.takeIf(Process::isAlive)

    fun pruneDead(processes: MutableSet<Process>) {
        processes.removeAll { !it.isAlive }
    }
}
