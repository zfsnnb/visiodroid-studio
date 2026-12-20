package com.zfsn.visiodroidstudio.terminal

sealed interface TerminalExtraKey {
    data object Escape : TerminalExtraKey
    data object Tab : TerminalExtraKey
    data object Up : TerminalExtraKey
    data object Down : TerminalExtraKey
    data object Left : TerminalExtraKey
    data object Right : TerminalExtraKey
    data object Home : TerminalExtraKey
    data object End : TerminalExtraKey
    data object PageUp : TerminalExtraKey
    data object PageDown : TerminalExtraKey
    data class Character(val value: Char) : TerminalExtraKey
}

data class TerminalExtraKeyState(
    val control: Boolean = false,
    val alt: Boolean = false,
) {
    fun toggleControl(): TerminalExtraKeyState = copy(control = !control)

    fun toggleAlt(): TerminalExtraKeyState = copy(alt = !alt)

    fun map(key: TerminalExtraKey): Pair<ByteArray, TerminalExtraKeyState> =
        TerminalExtraKeyMapper.map(key, control, alt) to TerminalExtraKeyState()
}

object TerminalExtraKeyMapper {
    fun map(
        key: TerminalExtraKey,
        control: Boolean = false,
        alt: Boolean = false,
    ): ByteArray {
        val mapped = when (key) {
            TerminalExtraKey.Escape -> byteArrayOf(ESCAPE)
            TerminalExtraKey.Tab -> byteArrayOf('\t'.code.toByte())
            TerminalExtraKey.Up -> sequence("[A")
            TerminalExtraKey.Down -> sequence("[B")
            TerminalExtraKey.Left -> sequence("[D")
            TerminalExtraKey.Right -> sequence("[C")
            TerminalExtraKey.Home -> sequence("[H")
            TerminalExtraKey.End -> sequence("[F")
            TerminalExtraKey.PageUp -> sequence("[5~")
            TerminalExtraKey.PageDown -> sequence("[6~")
            is TerminalExtraKey.Character -> mapCharacter(key.value, control)
        }
        return if (alt) byteArrayOf(ESCAPE) + mapped else mapped
    }

    private fun mapCharacter(value: Char, control: Boolean): ByteArray {
        if (!control) return value.toString().encodeToByteArray()
        val code = when (value) {
            ' ', '2', '@' -> 0
            '3', '[' -> 27
            '4', '\\', '|' -> 28
            '5', ']' -> 29
            '6', '^' -> 30
            '7', '_', '/' -> 31
            '8' -> 127
            else -> value.uppercaseChar().let { upper ->
                if (upper in 'A'..'Z') upper.code and 0x1f else value.code
            }
        }
        return byteArrayOf(code.toByte())
    }

    private fun sequence(suffix: String): ByteArray = "\u001b$suffix".encodeToByteArray()

    private const val ESCAPE: Byte = 0x1b
}
