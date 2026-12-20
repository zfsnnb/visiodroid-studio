package com.zfsn.visiodroidstudio.terminal

class TerminalSettingsApplyException(
    message: String,
    cause: Throwable,
    val rollbackHealthy: Boolean,
) : IllegalStateException(message, cause)

class TerminalLifecycleChangedException(message: String) : IllegalStateException(message)

class TerminalSettingsApplyCoordinator<S>(
    private val currentSettings: suspend () -> TerminalSettings,
    private val validate: suspend (TerminalSettings) -> Unit,
    private val ensureTransactionValid: suspend () -> Unit = {},
    private val save: suspend (TerminalSettings) -> Unit,
    private val snapshotAttachments: suspend () -> Map<String, S>,
    private val detach: suspend (String, S) -> Unit,
    private val attach: suspend (String, S, TerminalSettings) -> Unit,
    private val restoreAttach: suspend (String, S, TerminalSettings) -> Unit = attach,
) {
    suspend fun apply(requested: TerminalSettings): TerminalSettings {
        val oldSettings = currentSettings()
        val newSettings = requested.normalized()
        validate(newSettings)
        val attachments = snapshotAttachments().toMap()
        val newlyAttached = linkedMapOf<String, S>()
        try {
            ensureTransactionValid()
            detachAll(attachments)
            attachAll(attachments, newSettings, newlyAttached)
            ensureTransactionValid()
            save(newSettings)
            return newSettings
        } catch (primary: Throwable) {
            val rollbackFailures = if (primary is TerminalLifecycleChangedException) {
                runAll(newlyAttached, detach)
            } else {
                rollback(attachments, oldSettings)
            }
            val failure = TerminalSettingsApplyException(
                "Unable to apply terminal settings",
                primary,
                rollbackHealthy = rollbackFailures.isEmpty(),
            )
            rollbackFailures.forEach(failure::addSuppressed)
            throw failure
        }
    }

    private suspend fun rollback(
        attachments: Map<String, S>,
        oldSettings: TerminalSettings,
    ): List<Throwable> = runAll(attachments) { id, surface -> detach(id, surface) } +
        runAll(attachments) { id, surface -> restoreAttach(id, surface, oldSettings) }

    private suspend fun detachAll(attachments: Map<String, S>) {
        val failures = runAll(attachments, detach)
        failures.firstOrNull()?.let { primary ->
            failures.drop(1).forEach(primary::addSuppressed)
            throw primary
        }
    }

    private suspend fun attachAll(
        attachments: Map<String, S>,
        settings: TerminalSettings,
        newlyAttached: MutableMap<String, S>,
    ) {
        attachments.forEach { (id, surface) ->
            ensureTransactionValid()
            attach(id, surface, settings)
            newlyAttached[id] = surface
            ensureTransactionValid()
        }
    }

    private suspend fun runAll(
        attachments: Map<String, S>,
        operation: suspend (String, S) -> Unit,
    ): List<Throwable> {
        val failures = mutableListOf<Throwable>()
        attachments.forEach { (id, surface) ->
            try {
                operation(id, surface)
            } catch (failure: Throwable) {
                failures += failure
            }
        }
        return failures
    }
}

data class TerminalInitializationState(
    val active: Boolean,
    val error: Throwable?,
)

object TerminalInitializationGuard {
    fun run(createSettings: () -> Unit, initializeSessions: () -> Unit): TerminalInitializationState = try {
        createSettings()
        initializeSessions()
        TerminalInitializationState(active = true, error = null)
    } catch (failure: Throwable) {
        TerminalInitializationState(active = false, error = failure)
    }
}
