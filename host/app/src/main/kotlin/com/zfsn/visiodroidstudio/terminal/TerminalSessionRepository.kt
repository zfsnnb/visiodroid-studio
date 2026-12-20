package com.zfsn.visiodroidstudio.terminal

import java.util.Collections
import java.util.UUID
import java.util.concurrent.CancellationException

interface TerminalSessionStorage {
    fun load(): List<TerminalSessionRecord>

    fun save(records: List<TerminalSessionRecord>)
}

class TerminalSessionPersistenceException(
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

fun isSafeTerminalSessionId(id: String): Boolean =
    id.isNotBlank() &&
        id == id.trim() &&
        id != "." &&
        id != ".." &&
        '/' !in id &&
        '\\' !in id &&
        id.none(Char::isISOControl)

class TerminalSessionRepository(
    private val storage: TerminalSessionStorage,
    private val defaultWorkingDirectory: String,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val restoration = restore()
    private var records: List<TerminalSessionRecord> = restoration.records

    val initialRestoreError: TerminalSessionPersistenceException? = restoration.error

    val sessions: List<TerminalSessionRecord>
        get() = records

    fun create(
        name: String,
        workingDirectory: String = defaultWorkingDirectory,
        pendingCommand: String? = null,
        guestWorkingDirectory: String? = null,
        projectPath: String? = null,
    ): TerminalSessionRecord {
        val normalizedName = validName(name)
        require(records.none { it.name.equals(normalizedName, ignoreCase = true) }) {
            "Session name already exists"
        }
        val record = TerminalSessionRecord(
            id = nextUniqueId(records.mapTo(mutableSetOf()) { it.id }),
            name = normalizedName,
            workingDirectory = workingDirectory,
            createdAt = clock(),
            selected = records.isEmpty(),
            pendingCommand = pendingCommand,
            guestWorkingDirectory = guestWorkingDirectory,
            projectPath = projectPath,
        )
        update(records + record)
        return record
    }

    fun select(id: String): Boolean {
        if (records.none { it.id == id }) return false
        update(records.map { it.copy(selected = it.id == id) })
        return true
    }

    fun rename(id: String, name: String): Boolean {
        val index = records.indexOfFirst { it.id == id }
        if (index < 0) return false
        val normalizedName = validName(name)
        require(records.none { it.id != id && it.name.equals(normalizedName, ignoreCase = true) }) {
            "Session name already exists"
        }
        update(records.map { if (it.id == id) it.copy(name = normalizedName) else it })
        return true
    }

    fun close(id: String): Boolean {
        val index = records.indexOfFirst { it.id == id }
        if (index < 0) return false
        val wasSelected = records[index].selected
        val remaining = records.toMutableList().also { it.removeAt(index) }
        if (wasSelected && remaining.isNotEmpty()) {
            val adjacentIndex = index.coerceAtMost(remaining.lastIndex)
            remaining.replaceAll { it.copy(selected = false) }
            remaining[adjacentIndex] = remaining[adjacentIndex].copy(selected = true)
        }
        update(remaining)
        return true
    }

    private fun restore(): Restoration {
        val loaded = try {
            immutableSnapshot(storage.load())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw TerminalSessionPersistenceException("Unable to load terminal sessions", error)
        }
        if (loaded.isEmpty()) return Restoration(immutableSnapshot(emptyList()), null)

        val usedIds = mutableSetOf<String>()
        val usedNames = mutableSetOf<String>()
        var selectedFound = false
        val normalized = loaded.mapIndexed { index, record ->
            val id = record.id.takeIf { isSafeTerminalSessionId(it) && usedIds.add(it) }
                ?: nextUniqueId(usedIds)
            usedIds += id
            val baseName = record.name.trim().ifEmpty { "Session ${index + 1}" }
            val name = uniqueName(baseName, usedNames)
            usedNames += name.lowercase()
            val selected = record.selected && !selectedFound
            selectedFound = selectedFound || selected
            record.copy(id = id, name = name, selected = selected)
        }.toMutableList()
        if (!selectedFound) normalized[0] = normalized[0].copy(selected = true)
        val snapshot = immutableSnapshot(normalized)
        if (snapshot == loaded) return Restoration(snapshot, null)
        val error = try {
            storage.save(ArrayList(snapshot))
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            TerminalSessionPersistenceException("Unable to normalize terminal sessions", error)
        }
        return Restoration(snapshot, error)
    }

    private fun validName(name: String): String = name.trim().also {
        require(it.isNotEmpty()) { "Session name must not be blank" }
    }

    private fun uniqueName(baseName: String, usedNames: Set<String>): String {
        if (baseName.lowercase() !in usedNames) return baseName
        var suffix = 2
        while ("$baseName ($suffix)".lowercase() in usedNames) suffix++
        return "$baseName ($suffix)"
    }

    private fun nextUniqueId(usedIds: Set<String>): String {
        repeat(MAX_ID_ATTEMPTS) {
            val id = idFactory()
            if (isSafeTerminalSessionId(id) && id !in usedIds) return id
        }
        error("Unable to generate a unique session id")
    }

    private fun update(updated: List<TerminalSessionRecord>) {
        val candidate = immutableSnapshot(updated)
        try {
            storage.save(ArrayList(candidate))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw TerminalSessionPersistenceException("Unable to save terminal sessions", error)
        }
        records = candidate
    }

    private fun immutableSnapshot(source: Collection<TerminalSessionRecord>): List<TerminalSessionRecord> =
        Collections.unmodifiableList(ArrayList(source))

    private data class Restoration(
        val records: List<TerminalSessionRecord>,
        val error: TerminalSessionPersistenceException?,
    )

    private companion object {
        const val MAX_ID_ATTEMPTS = 100
    }
}
