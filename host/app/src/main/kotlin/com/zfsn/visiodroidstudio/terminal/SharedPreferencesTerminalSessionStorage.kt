package com.zfsn.visiodroidstudio.terminal

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull

class TerminalSessionStorageCorruptionException(
    message: String,
    cause: Throwable,
) : IllegalStateException(message, cause)

class TerminalSessionStorageWriteException(message: String) : IllegalStateException(message)

class SharedPreferencesTerminalSessionStorage(
    context: Context,
) : TerminalSessionStorage {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        TerminalPaths.SETTINGS_NAMESPACE,
        Context.MODE_PRIVATE,
    )

    override fun load(): List<TerminalSessionRecord> {
        val serialized = preferences.getString(KEY_RECORDS, null) ?: return emptyList()
        return TerminalSessionRecordJsonCodec.decode(serialized)
    }

    override fun save(records: List<TerminalSessionRecord>) {
        val committed = preferences.edit()
            .putString(KEY_RECORDS, TerminalSessionRecordJsonCodec.encode(records))
            .commit()
        if (!committed) {
            throw TerminalSessionStorageWriteException("Unable to commit terminal sessions")
        }
    }

    private companion object {
        const val KEY_RECORDS = "terminal_session_records"
    }
}

internal object TerminalSessionRecordJsonCodec {
    private const val FORMAT_VERSION = 1
    private val json = Json { explicitNulls = true }

    fun encode(records: List<TerminalSessionRecord>): String = JsonObject(
        mapOf(
            "version" to JsonPrimitive(FORMAT_VERSION),
            "records" to JsonArray(records.map(::encodeRecord)),
        ),
    ).toString()

    fun decode(serialized: String): List<TerminalSessionRecord> = try {
        val root = json.parseToJsonElement(serialized).jsonObject
        val version = root.requiredValue("version")
        require(!version.isString && version.intOrNull == FORMAT_VERSION) {
            "Unsupported terminal session storage version"
        }
        root.getValue("records").jsonArray.map { decodeRecord(it.jsonObject) }
    } catch (error: Exception) {
        if (error is TerminalSessionStorageCorruptionException) throw error
        throw TerminalSessionStorageCorruptionException("Terminal session storage is corrupt", error)
    }

    private fun encodeRecord(record: TerminalSessionRecord): JsonObject = JsonObject(
        mapOf(
            "id" to JsonPrimitive(record.id),
            "name" to JsonPrimitive(record.name),
            "workingDirectory" to JsonPrimitive(record.workingDirectory),
            "createdAt" to JsonPrimitive(record.createdAt),
            "selected" to JsonPrimitive(record.selected),
            "pendingCommand" to (record.pendingCommand?.let(::JsonPrimitive) ?: JsonNull),
            "guestWorkingDirectory" to (record.guestWorkingDirectory?.let(::JsonPrimitive) ?: JsonNull),
            "projectPath" to (record.projectPath?.let(::JsonPrimitive) ?: JsonNull),
        ),
    )

    private fun decodeRecord(record: JsonObject): TerminalSessionRecord = TerminalSessionRecord(
        id = record.requiredString("id"),
        name = record.requiredString("name"),
        workingDirectory = record.requiredString("workingDirectory"),
        createdAt = record.requiredLong("createdAt"),
        selected = record.requiredBoolean("selected"),
        pendingCommand = when (val command = record.getValue("pendingCommand")) {
            JsonNull -> null
            is JsonPrimitive -> command.content.takeIf { command.isString }
                ?: error("pendingCommand must be a string or null")
            else -> error("pendingCommand must be a string or null")
        },
        guestWorkingDirectory = record.optionalString("guestWorkingDirectory"),
        projectPath = record.optionalString("projectPath"),
    )

    private fun JsonObject.requiredValue(name: String): JsonPrimitive =
        getValue(name).jsonPrimitive

    private fun JsonObject.requiredString(name: String): String =
        requiredValue(name).let { value ->
            require(value.isString) { "$name must be a string" }
            value.content
        }

    private fun JsonObject.requiredLong(name: String): Long =
        requiredValue(name).let { value ->
            require(!value.isString) { "$name must be an integer" }
            value.longOrNull ?: error("$name must be an integer")
        }

    private fun JsonObject.requiredBoolean(name: String): Boolean =
        requiredValue(name).let { value ->
            require(!value.isString) { "$name must be a boolean" }
            value.booleanOrNull ?: error("$name must be a boolean")
        }

    private fun JsonObject.optionalString(name: String): String? = when (val value = get(name)) {
        null, JsonNull -> null
        is JsonPrimitive -> value.content.takeIf { value.isString }
            ?: error("$name must be a string or null")
        else -> error("$name must be a string or null")
    }
}
