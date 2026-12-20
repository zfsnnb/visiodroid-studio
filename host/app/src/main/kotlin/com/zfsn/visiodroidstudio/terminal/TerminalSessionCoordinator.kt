package com.zfsn.visiodroidstudio.terminal

class TerminalSessionCoordinationException(
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

interface TerminalRuntimeHandle {
    val id: String
    val running: Boolean

    fun write(bytes: ByteArray)
}

class TerminalSessionCoordinator<Runtime>(
    private val repository: TerminalSessionRepository,
    private val runtimeFactory: (TerminalSessionRecord) -> Runtime,
    private val runtimeFinisher: (Runtime) -> Unit,
    private val runtimeRunning: (Runtime) -> Boolean,
    private val runtimeWriter: (Runtime, ByteArray) -> Unit,
) {
    private val lock = Any()
    private val runtimes = linkedMapOf<String, Runtime>()

    val activeRuntimeIds: Set<String>
        get() = synchronized(lock) { runtimes.keys.toSet() }

    fun restore() = synchronized(lock) {
        check(runtimes.isEmpty()) { "Terminal sessions have already been restored" }
        try {
            repository.sessions.forEach { record -> runtimes[record.id] = runtimeFactory(record) }
        } catch (failure: Exception) {
            runtimes.toMap().forEach { (id, runtime) ->
                try {
                    runtimeFinisher(runtime)
                    runtimes.remove(id)
                } catch (cleanupFailure: Exception) {
                    failure.addSuppressed(cleanupFailure)
                }
            }
            throw TerminalSessionCoordinationException("Unable to restore terminal sessions", failure)
        }
    }

    fun create(
        name: String,
        workingDirectory: String? = null,
        pendingCommand: String? = null,
        guestWorkingDirectory: String? = null,
        projectPath: String? = null,
    ): TerminalSessionRecord = synchronized(lock) {
        val record = if (workingDirectory == null) {
            repository.create(
                name = name,
                pendingCommand = pendingCommand,
                guestWorkingDirectory = guestWorkingDirectory,
                projectPath = projectPath,
            )
        } else {
            repository.create(name, workingDirectory, pendingCommand, guestWorkingDirectory, projectPath)
        }
        try {
            runtimes[record.id] = runtimeFactory(record)
            record
        } catch (failure: Exception) {
            val coordinationFailure = TerminalSessionCoordinationException(
                "Unable to create terminal runtime",
                failure,
            )
            try {
                check(repository.close(record.id)) { "Created terminal record disappeared during compensation" }
            } catch (compensationFailure: Exception) {
                coordinationFailure.addSuppressed(compensationFailure.cause ?: compensationFailure)
            }
            throw coordinationFailure
        }
    }

    fun select(id: String): Boolean = synchronized(lock) { repository.select(id) }

    fun rename(id: String, name: String): Boolean = synchronized(lock) { repository.rename(id, name) }

    fun close(id: String): Boolean = synchronized(lock) {
        val runtime = runtimes[id] ?: return@synchronized false
        try {
            runtimeFinisher(runtime)
            runtimes.remove(id)
        } catch (failure: Exception) {
            throw TerminalSessionCoordinationException("Unable to finish terminal runtime", failure)
        }

        try {
            check(repository.close(id)) { "Terminal record disappeared while closing runtime" }
            true
        } catch (failure: Exception) {
            val coordinationFailure = TerminalSessionCoordinationException(
                "Unable to persist closed terminal session",
                failure,
            )
            try {
                runtimes[id] = runtimeFactory(repository.sessions.single { it.id == id })
            } catch (compensationFailure: Exception) {
                coordinationFailure.addSuppressed(compensationFailure)
            }
            throw coordinationFailure
        }
    }

    fun list(): List<TerminalSessionRecord> = synchronized(lock) { repository.sessions.toList() }

    fun current(): TerminalSessionRecord? = synchronized(lock) {
        repository.sessions.firstOrNull(TerminalSessionRecord::selected)
    }

    fun runtimeHandle(id: String): TerminalRuntimeHandle? = synchronized(lock) {
        if (repository.sessions.none { it.id == id }) return@synchronized null
        CoordinatorRuntimeHandle(id)
    }

    fun attachRuntime(id: String, attachment: (Runtime) -> Unit): Boolean = synchronized(lock) {
        val runtime = runtimes[id] ?: return@synchronized false
        attachment(runtime)
        true
    }

    fun shutdown() = synchronized(lock) {
        val failures = mutableListOf<Throwable>()
        runtimes.toMap().forEach { (id, runtime) ->
            try {
                runtimeFinisher(runtime)
                runtimes.remove(id)
            } catch (failure: Exception) {
                failures += failure
            }
        }
        if (failures.isNotEmpty()) {
            val failure = TerminalSessionCoordinationException(
                "Unable to finish all terminal runtimes",
                failures.first(),
            )
            failures.drop(1).forEach(failure::addSuppressed)
            throw failure
        }
    }

    private inner class CoordinatorRuntimeHandle(
        override val id: String,
    ) : TerminalRuntimeHandle {
        override val running: Boolean
            get() = synchronized(lock) { runtimes[id]?.let(runtimeRunning) == true }

        override fun write(bytes: ByteArray) = synchronized(lock) {
            val runtime = runtimes[id] ?: throw TerminalSessionCoordinationException(
                "Terminal runtime is unavailable: $id",
                IllegalStateException("Runtime is unavailable"),
            )
            runtimeWriter(runtime, bytes.copyOf())
        }
    }
}
