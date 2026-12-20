package com.zfsn.visiodroidstudio.terminal

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class SharedPreferencesTerminalSettingsStorage(context: Context) : TerminalSettingsStorage {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        TerminalPaths.SETTINGS_NAMESPACE,
        Context.MODE_PRIVATE,
    )

    override fun load(): TerminalSettings? {
        val serialized = runCatching { preferences.getString(KEY_SETTINGS, null) }.getOrNull() ?: return null
        val decoded = runCatching { TerminalSettingsJsonCodec.decode(serialized) }.getOrNull()
        if (decoded != null) return decoded
        val defaults = TerminalSettings()
        if (!save(defaults)) throw TerminalSettingsWriteException("Unable to replace corrupt terminal settings")
        return defaults
    }

    override fun save(settings: TerminalSettings): Boolean = preferences.edit()
        .putString(KEY_SETTINGS, TerminalSettingsJsonCodec.encode(settings))
        .commit()

    private companion object {
        const val KEY_SETTINGS = "terminal_settings"
    }
}

internal object TerminalSettingsJsonCodec {
    private const val VERSION = 1
    private val json = Json { ignoreUnknownKeys = false }

    fun encode(settings: TerminalSettings): String {
        val font = settings.font
        return JsonObject(
            mapOf(
                "version" to JsonPrimitive(VERSION),
                "fontSizeSp" to JsonPrimitive(settings.fontSizeSp),
                "fontType" to JsonPrimitive(if (font is TerminalFont.Imported) "imported" else "monospace"),
                "fontPath" to JsonPrimitive((font as? TerminalFont.Imported)?.relativePath.orEmpty()),
                "fontBytes" to JsonPrimitive((font as? TerminalFont.Imported)?.byteSize ?: 0L),
                "cursorStyle" to JsonPrimitive(settings.cursorStyle.name),
                "scrollbackRows" to JsonPrimitive(settings.scrollbackRows),
                "clipboardKeybindings" to JsonPrimitive(settings.clipboardKeybindings),
                "terminateSessionsOnExit" to JsonPrimitive(settings.terminateSessionsOnExit),
                "extraKeysJson" to JsonPrimitive(settings.extraKeysJson),
            ),
        ).toString()
    }

    fun decode(serialized: String): TerminalSettings {
        val root = json.parseToJsonElement(serialized).jsonObject
        require(root.int("version") == VERSION) { "Unsupported terminal settings version" }
        val font = when (root.string("fontType")) {
            "monospace" -> TerminalFont.BuiltInMonospace
            "imported" -> TerminalFont.Imported(root.string("fontPath"), root.long("fontBytes"))
            else -> error("Unknown terminal font type")
        }
        return TerminalSettings(
            fontSizeSp = root.int("fontSizeSp"),
            font = font,
            cursorStyle = TerminalCursorStyle.valueOf(root.string("cursorStyle")),
            scrollbackRows = root.int("scrollbackRows"),
            clipboardKeybindings = root.boolean("clipboardKeybindings"),
            terminateSessionsOnExit = root.boolean("terminateSessionsOnExit"),
            extraKeysJson = root.string("extraKeysJson"),
        )
    }

    private fun JsonObject.value(name: String): JsonPrimitive = getValue(name).jsonPrimitive
    private fun JsonObject.string(name: String): String = value(name).also { require(it.isString) }.content
    private fun JsonObject.int(name: String): Int = value(name).also { require(!it.isString) }.intOrNull
        ?: error("$name must be an integer")
    private fun JsonObject.long(name: String): Long = value(name).also { require(!it.isString) }.longOrNull
        ?: error("$name must be an integer")
    private fun JsonObject.boolean(name: String): Boolean = value(name).also { require(!it.isString) }.booleanOrNull
        ?: error("$name must be a boolean")
}
