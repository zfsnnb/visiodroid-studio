package com.rk.settings.terminal

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.rk.editor.Editor
import com.rk.file.BuiltinFileType
import com.rk.resources.drawables
import com.rk.resources.strings
import com.rk.settings.Preference
import com.rk.settings.Settings
import com.rk.utils.isSystemInDarkTheme
import com.rk.utils.openUrl
import io.github.rosemoe.sora.event.ContentChangeEvent
import java.lang.ref.WeakReference
import kotlinx.coroutines.launch

const val DEFAULT_TERMINAL_EXTRA_KEYS =
    ("[" +
        "\n  [" +
        "\n    \"ESC\"," +
        "\n    {" +
        "\n      \"key\": \"/\"," +
        "\n      \"popup\": \"\\\\\"" +
        "\n    }," +
        "\n    {" +
        "\n      \"key\": \"-\"," +
        "\n      \"popup\": \"|\"" +
        "\n    }," +
        "\n    \"HOME\"," +
        "\n    \"UP\"," +
        "\n    \"END\"," +
        "\n    \"PGUP\"" +
        "\n  ]," +
        "\n  [" +
        "\n    \"TAB\"," +
        "\n    \"CTRL\"," +
        "\n    \"ALT\"," +
        "\n    \"LEFT\"," +
        "\n    \"DOWN\"," +
        "\n    \"RIGHT\"," +
        "\n    \"PGDN\"" +
        "\n  ]" +
        "\n]")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalExtraKeys() {
    val scope = rememberCoroutineScope()
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var showFormatHelp by remember { mutableStateOf(false) }

    var editorRef = remember { WeakReference<Editor?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
            editorRef.get()?.release()
            editorRef = WeakReference(null)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { backDispatcher?.onBackPressed() }) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = { Text(stringResource(strings.change_extra_keys)) },
                    actions = {
                        IconButton(onClick = { showFormatHelp = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "格式说明",
                            )
                        }
                        IconButton(onClick = { resetFiles(editorRef.get()) }) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = "重置",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    ) { paddingValues ->
        val selectionColors = LocalTextSelectionColors.current
        val isDarkMode = isSystemInDarkTheme(context)
        val colorScheme = MaterialTheme.colorScheme

        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().imePadding(),
                factory = { context ->
                    Editor(context).apply {
                        editorRef = WeakReference(this)

                        setTextSize(10f)
                        setText(Settings.terminal_extra_keys)
                        isWordwrap = false

                        subscribeAlways(ContentChangeEvent::class.java) {
                            Settings.terminal_extra_keys = it.editor.text.toString()
                        }

                        setThemeColors(
                            isDarkMode = isDarkMode,
                            selectionColors = selectionColors,
                            colorScheme = colorScheme,
                        )

                        val jsonScope = checkNotNull(BuiltinFileType.JSON.textmateScope)
                        scope.launch { configureLanguage(jsonScope) }
                    }
                },
                onRelease = { releasedEditor ->
                    releasedEditor.release()
                    if (editorRef.get() === releasedEditor) editorRef = WeakReference(null)
                },
            )
        }
    }

    if (showFormatHelp) {
        AlertDialog(
            onDismissRequest = { showFormatHelp = false },
            title = { Text("格式说明") },
            text = {
                Column {
                    Text("使用 JSON 二维数组定义按键行；字符串表示普通按键，对象可配置 key 与 popup。")
                    TextButton(
                        onClick = {
                            context.openUrl("https://wiki.termux.com/wiki/Touch_Keyboard#Extra_Keys_Row")
                        }
                    ) {
                        Icon(
                            painter = painterResource(drawables.open_in_new),
                            contentDescription = null,
                        )
                        Text(stringResource(strings.open))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFormatHelp = false }) { Text(stringResource(strings.ok)) }
            },
        )
    }
}

/** Reset order of commands and symbols to default */
private fun resetFiles(editor: Editor?) {
    Preference.removeKey("terminal_extra_keys")
    editor?.setText(DEFAULT_TERMINAL_EXTRA_KEYS)
}
