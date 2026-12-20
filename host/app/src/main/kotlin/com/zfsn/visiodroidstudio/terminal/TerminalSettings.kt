package com.zfsn.visiodroidstudio.terminal

import com.termux.terminal.TerminalEmulator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

sealed interface TerminalFont {
    data object BuiltInMonospace : TerminalFont

    data class Imported(
        val relativePath: String,
        val byteSize: Long = 0,
    ) : TerminalFont {
        fun samePath(other: Imported): Boolean = relativePath == other.relativePath
    }
}

enum class TerminalCursorStyle(val terminalValue: Int) {
    Block(TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK),
    Bar(TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR),
    Underline(TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE),
}

data class TerminalSettings(
    val fontSizeSp: Int = DEFAULT_FONT_SIZE_SP,
    val font: TerminalFont = TerminalFont.BuiltInMonospace,
    val cursorStyle: TerminalCursorStyle = TerminalCursorStyle.Block,
    val scrollbackRows: Int = DEFAULT_SCROLLBACK_ROWS,
    val clipboardKeybindings: Boolean = true,
    val terminateSessionsOnExit: Boolean = false,
    val extraKeysJson: String = TerminalExtraKeysConfig.DEFAULT_JSON,
) {
    fun normalized(): TerminalSettings = copy(
        fontSizeSp = fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        font = font.takeIf(::isSafeFont) ?: TerminalFont.BuiltInMonospace,
        scrollbackRows = scrollbackRows.coerceIn(MIN_SCROLLBACK_ROWS, MAX_SCROLLBACK_ROWS),
        extraKeysJson = extraKeysJson.takeIf { runCatching { TerminalExtraKeysConfig.parse(it) }.isSuccess }
            ?: TerminalExtraKeysConfig.DEFAULT_JSON,
    )

    fun withExtraKeysJson(candidate: String): TerminalSettings =
        if (runCatching { TerminalExtraKeysConfig.parse(candidate) }.isSuccess) copy(extraKeysJson = candidate) else this

    fun resetExtraKeys(): TerminalSettings = copy(extraKeysJson = TerminalExtraKeysConfig.DEFAULT_JSON)

    private fun isSafeFont(font: TerminalFont): Boolean = when (font) {
        TerminalFont.BuiltInMonospace -> true
        is TerminalFont.Imported -> SAFE_FONT_NAME.matches(font.relativePath)
    }

    companion object {
        const val MIN_FONT_SIZE_SP = 10
        const val MAX_FONT_SIZE_SP = 30
        const val DEFAULT_FONT_SIZE_SP = 14
        const val MIN_SCROLLBACK_ROWS = 100
        const val MAX_SCROLLBACK_ROWS = 50_000
        const val DEFAULT_SCROLLBACK_ROWS = 2_000
        private val SAFE_FONT_NAME = Regex("[A-Za-z0-9._-]+\\.(?i:ttf|otf)")
    }
}

sealed interface TerminalExtraKeyAction {
    data object Control : TerminalExtraKeyAction
    data object Alt : TerminalExtraKeyAction
    data class Key(val key: TerminalExtraKey) : TerminalExtraKeyAction
}

object TerminalExtraKeysConfig {
    const val DEFAULT_JSON =
        "[[\"ESC\",\"CTRL\",\"ALT\",\"TAB\",\"PGUP\",\"PGDN\"],[\"LEFT\",\"UP\",\"DOWN\",\"RIGHT\",\"HOME\",\"END\",\"/\",\"-\",\"|\"]]"
    private const val MAX_ROWS = 6
    private const val MAX_COLUMNS = 12
    private const val MAX_KEYS = 36
    private const val MAX_LITERAL_LENGTH = 8
    private val json = Json { isLenient = false }

    fun parse(serialized: String): List<List<TerminalExtraKeyAction>> {
        require(serialized.length <= 1_024) { "Extra keys JSON is too long" }
        val rows = runCatching { json.parseToJsonElement(serialized).jsonArray }
            .getOrElse { throw IllegalArgumentException("Extra keys must be a JSON array", it) }
        require(rows.isNotEmpty() && rows.size <= MAX_ROWS) { "Extra keys row count is invalid" }
        var total = 0
        return rows.map { rowElement ->
            val row = runCatching { rowElement.jsonArray }
                .getOrElse { throw IllegalArgumentException("Each extra keys row must be an array", it) }
            require(row.isNotEmpty() && row.size <= MAX_COLUMNS) { "Extra keys column count is invalid" }
            total += row.size
            require(total <= MAX_KEYS) { "Extra keys total count is invalid" }
            row.map { element ->
                val primitive = runCatching { element.jsonPrimitive }
                    .getOrElse { throw IllegalArgumentException("Extra key must be a string", it) }
                require(primitive.isString) { "Extra key must be a string" }
                parseLiteral(primitive.content)
            }
        }
    }

    private fun parseLiteral(literal: String): TerminalExtraKeyAction {
        require(literal.isNotEmpty() && literal.length <= MAX_LITERAL_LENGTH) { "Extra key literal is invalid" }
        val key = when (literal) {
            "CTRL" -> return TerminalExtraKeyAction.Control
            "ALT" -> return TerminalExtraKeyAction.Alt
            "ESC" -> TerminalExtraKey.Escape
            "TAB" -> TerminalExtraKey.Tab
            "UP" -> TerminalExtraKey.Up
            "DOWN" -> TerminalExtraKey.Down
            "LEFT" -> TerminalExtraKey.Left
            "RIGHT" -> TerminalExtraKey.Right
            "HOME" -> TerminalExtraKey.Home
            "END" -> TerminalExtraKey.End
            "PGUP" -> TerminalExtraKey.PageUp
            "PGDN" -> TerminalExtraKey.PageDown
            else -> literal.singleOrNull()?.let(TerminalExtraKey::Character)
                ?: throw IllegalArgumentException("Unknown extra key: $literal")
        }
        return TerminalExtraKeyAction.Key(key)
    }
}

interface TerminalSettingsStorage {
    fun load(): TerminalSettings?
    fun save(settings: TerminalSettings): Boolean
}

class TerminalSettingsWriteException(message: String) : IllegalStateException(message)

class TerminalSettingsRepository(private val storage: TerminalSettingsStorage) {
    private val lock = Any()
    var current: TerminalSettings = TerminalSettings()
        get() = synchronized(lock) { field }
        private set(value) = synchronized(lock) { field = value }

    init {
        val loaded = storage.load() ?: TerminalSettings()
        val normalized = loaded.normalized()
        current = normalized
        if (normalized != loaded && !storage.save(normalized)) {
            throw TerminalSettingsWriteException("Unable to persist normalized terminal settings")
        }
    }

    fun save(settings: TerminalSettings): TerminalSettings {
        val normalized = settings.normalized()
        if (!storage.save(normalized)) throw TerminalSettingsWriteException("Unable to commit terminal settings")
        current = normalized
        return normalized
    }
}
