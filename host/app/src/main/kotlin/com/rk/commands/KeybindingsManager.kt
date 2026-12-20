package com.rk.commands

import android.app.Activity
import android.view.KeyEvent
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Preference
import com.rk.settings.keybinds.KeyUtils
import com.rk.utils.application
import io.github.rosemoe.sora.event.KeyBindingEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Serializable
data class KeyCombination(
    val keyCode: Int,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
) {
    fun getDisplayName(): String {
        return buildString {
            if (ctrl) append("${strings.ctrl.getString()}-")
            if (shift) append("${strings.shift.getString()}-")
            if (alt) append("${strings.alt.getString()}-")

            append(KeyUtils.getShortDisplayName(keyCode))
        }
    }

    companion object {
        // Native Android KeyEvent
        fun fromEvent(event: KeyEvent): KeyCombination =
            KeyCombination(
                keyCode = event.keyCode,
                // Some physical keyboards report the modifier in metaState
                // without setting the convenience flags on older Android
                // input stacks. Read both forms so hardware shortcuts remain
                // usable outside the editor's own key event pipeline.
                ctrl = event.isCtrlPressed || event.metaState and KeyEvent.META_CTRL_ON != 0,
                alt = event.isAltPressed || event.metaState and KeyEvent.META_ALT_ON != 0,
                shift = event.isShiftPressed || event.metaState and KeyEvent.META_SHIFT_ON != 0,
            )

        // Compose KeyEvent
        fun fromEvent(event: androidx.compose.ui.input.key.KeyEvent): KeyCombination = fromEvent(event.nativeKeyEvent)

        // sora-editor KeyBindingEvent
        fun fromEvent(event: KeyBindingEvent): KeyCombination =
            KeyCombination(
                keyCode = event.keyCode,
                ctrl = event.isCtrlPressed,
                alt = event.isAltPressed,
                shift = event.isShiftPressed,
            )
    }
}

object KeybindingsManager {
    @Deprecated("This is now saved as a file.") private const val KEY_KEYBINDINGS = "keybindings"
    private val keybindingsFile = application!!.filesDir.resolve("keybindings.json")

    private val json = Json {
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }
    private val serializer = MapSerializer(String.serializer(), KeyCombination.serializer())

    private val customKeybinds = mutableMapOf<String, KeyCombination>()

    private var _keybindMap: MutableMap<KeyCombination, String>? = null
    private val keybindMap: MutableMap<KeyCombination, String>
        get() {
            if (_keybindMap == null) {
                _keybindMap = buildKeybindMap()
            }

            return _keybindMap!!
        }

    fun invalidate() {
        _keybindMap = null
    }

    @Deprecated("This is temporary migration code.")
    fun migrate() {
        runCatching {
            val old = Preference.getString(KEY_KEYBINDINGS, "")
            if (old.isEmpty()) return

            val oldActions =
                json.decodeFromString(
                    ListSerializer(KeyAction.serializer()),
                    old,
                )

            val migrated = oldActions.associate {
                it.commandId to it.keyCombination
            }

            keybindingsFile.writeText(json.encodeToString(serializer, migrated))

            Preference.removeKey(KEY_KEYBINDINGS)
        }
    }

    fun saveKeybindings() {
        keybindingsFile.writeText(json.encodeToString(serializer, customKeybinds))
    }

    fun loadKeybindings() {
        if (!keybindingsFile.exists()) return

        val content = keybindingsFile.readText()
        if (content.isEmpty()) return

        customKeybinds.clear()
        customKeybinds.putAll(json.decodeFromString(serializer, content))
        invalidate()
    }

    fun conflictsWithExisting(keyCombination: KeyCombination, command: Command): Boolean {
        return keybindMap[keyCombination]?.let { it != command.id } ?: false
    }

    fun resetCustomKey(commandId: String) {
        customKeybinds.remove(commandId)
        saveKeybindings()
        invalidate()
    }

    fun resetAllKeys() {
        customKeybinds.clear()
        saveKeybindings()
        invalidate()
    }

    fun editCustomKey(commandId: String, keyCombination: KeyCombination) {
        customKeybinds[commandId] = keyCombination
        saveKeybindings()
        invalidate()
    }

    private fun buildKeybindMap(): MutableMap<KeyCombination, String> {
        val map = mutableMapOf<KeyCombination, String>()

        customKeybinds.forEach { (commandId, keyCombination) ->
            map[keyCombination] = commandId
        }

        for (command in CommandProvider.commandList.value) {
            if (command.id in customKeybinds) continue

            command.defaultKeybinds?.let {
                map[it] = command.id
            }
        }

        return map
    }

    fun getKeyCombinationForCommand(command: Command): KeyCombination? {
        return customKeybinds[command.id] ?: command.defaultKeybinds
    }

    /**
     * 处理全局快捷键。
     *
     * 上游形参类型是 `MainActivity`（其自身即 Activity）；VDS 的 `com.rk.activities.main.MainActivity`
     * 是适配桩而非 Activity，因此这里直接收 [Activity]，语义不变。
     */
    fun handleGlobalEvent(event: KeyEvent, mainActivity: Activity): Boolean {
        return handleActivityEvent(event, mainActivity, includeEditorCommands = false)
    }

    /**
     * Dispatch a physical-keyboard event before Android sends it to the focused
     * Compose/Sora view. This mirrors Xed's Activity-level dispatch and fixes
     * devices where Sora consumes Ctrl combinations before KeyBindingEvent is
     * emitted.
     */
    fun handleActivityEvent(event: KeyEvent, mainActivity: Activity, includeEditorCommands: Boolean = true): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false

        val commandId = keybindMap[KeyCombination.fromEvent(event)] ?: return false
        val command = CommandProvider.getForId(commandId) ?: return false
        if (!command.isSupported() || !command.isEnabled()) return false
        if (!includeEditorCommands && command is EditorCommand) return false

        command.performCommand(ActionContext(mainActivity))
        return true
    }

    fun handleEditorEvent(event: KeyBindingEvent, mainActivity: Activity): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false

        val keyCombination = KeyCombination.fromEvent(event)
        val commandId = keybindMap[keyCombination] ?: return false
        val command = CommandProvider.getForId(commandId) ?: return false
        if (!command.isSupported() || !command.isEnabled()) return false

        // handleGlobalEvent will handle editor events
        if (command !is EditorCommand) return false

        command.performCommand(ActionContext(mainActivity))
        return true
    }
}

@Deprecated("Only used for migration from the old keybindings format.")
@Serializable
private data class KeyAction(
    val commandId: String,
    val keyCombination: KeyCombination,
)
