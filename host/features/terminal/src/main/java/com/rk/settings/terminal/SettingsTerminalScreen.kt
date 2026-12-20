package com.rk.settings.terminal

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.navigation.NavController
import com.rk.DocumentProvider
import com.rk.activities.settings.SettingsRoutes
import com.rk.components.NextScreenCard
import com.rk.components.PreferenceList
import com.rk.components.RoundedValueSlider
import com.rk.components.SettingsItem
import com.rk.components.SteppedValueSlider
import com.rk.components.VdsTerminalLoadingOverlay
import com.zfsn.visiodroidstudio.ui.settings.PreferenceGroup
import com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout
import com.rk.animations.NavigationAnimationTransitions
import com.rk.feature.FeatureRegistry
import com.rk.file.child
import com.rk.file.createFileIfNot
import com.rk.file.localBinDir
import com.rk.file.localDir
import com.rk.file.localLibDir
import com.rk.file.sandboxDir
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.resources.withSimplifiedChineseResources
import com.rk.settings.Settings
import com.rk.settings.editor.TerminalFontScreen
import com.rk.terminal.terminalView
import com.rk.terminal.TerminalBackEnd
import com.rk.utils.dpToPx
import com.rk.utils.getTempDir
import com.rk.utils.toast
import com.termux.terminal.TerminalEmulator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.lang.Runtime.getRuntime

enum class TerminalCursorStyle(val value: String, val stringRes: Int) {
    BLOCK("block", strings.block),
    BAR("bar", strings.bar),
    UNDERLINE("underline", strings.underline);

    companion object {
        fun fromString(value: String): TerminalCursorStyle {
            return entries.firstOrNull { it.value == value } ?: BLOCK
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

@Composable
fun SettingsTerminalScreen(
    overrideNavController: NavController? = null,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val chineseContext = remember(context) { context.withSimplifiedChineseResources() }
    val activity = context.findComponentActivity()
    val content: @Composable () -> Unit = {
        SettingsTerminalScreenContent(overrideNavController, onBack)
    }
    if (activity != null) {
        CompositionLocalProvider(
            LocalContext provides chineseContext,
            LocalConfiguration provides chineseContext.resources.configuration,
            LocalResources provides chineseContext.resources,
            // Plain ComposeView callers do not automatically provide the activity
            // result owner. Re-provide the real owner so file pickers keep working.
            LocalActivityResultRegistryOwner provides activity,
            content = content,
        )
    } else {
        CompositionLocalProvider(
            LocalContext provides chineseContext,
            LocalConfiguration provides chineseContext.resources.configuration,
            LocalResources provides chineseContext.resources,
            content = content,
        )
    }
}

@Composable
private fun SettingsTerminalScreenContent(
    overrideNavController: NavController? = null,
    onBack: (() -> Unit)? = null,
) {
    var localRoute by remember { mutableStateOf<SettingsRoutes?>(null) }
    val context = LocalContext.current
    val componentActivity = context.findComponentActivity()
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var showExposeHomeDialog by remember { mutableStateOf(false) }
    var showUninstallDialog by remember { mutableStateOf(false) }
    var exposeHomeDirState by remember { mutableStateOf(Settings.expose_home_dir) }

    BackHandler(enabled = localRoute != null) { localRoute = null }
    AnimatedContent(
        targetState = localRoute,
        transitionSpec = { NavigationAnimationTransitions.contentTransform },
        label = "terminalSettingsSubpage",
    ) { route ->
        if (route != null) {
            when (route) {
                SettingsRoutes.TerminalCheck -> TerminalCheckScreen()
                SettingsRoutes.TerminalFontScreen -> TerminalFontScreen()
                SettingsRoutes.TerminalExtraKeys -> TerminalExtraKeys()
                else -> Unit
            }
        } else Box(Modifier.fillMaxSize()) {
        PreferenceLayout(
            label = stringResource(id = strings.terminal),
            onBack = {
                when {
                    onBack != null -> onBack.invoke()
                    overrideNavController?.popBackStack() == true -> Unit
                    else -> componentActivity?.onBackPressedDispatcher?.onBackPressed()
                }
            },
        ) {

        PreferenceGroup(heading = stringResource(strings.advanced)) {
            if (FeatureRegistry.isEnabled("debug_mode")) {
                SettingsItem(
                    label = stringResource(strings.failsafe_mode),
                    description = stringResource(strings.failsafe_mode_desc),
                    default = !Settings.sandbox,
                    sideEffect = { Settings.sandbox = !it },
                )
            }

            PreferenceList(
                label = "SECCOMP",
                description = stringResource(strings.seccomp_desc),
                items =
                    listOf(
                        "unspecified" to stringResource(strings.seccomp_unspecified),
                        "no" to stringResource(strings.seccomp_no_seccomp),
                        "yes" to stringResource(strings.seccomp_seccomp),
                    ),
                selectedItem = Settings.seccomp_mode,
                onItemSelected = { Settings.seccomp_mode = it },
            )

            NextScreenCard(
                label = stringResource(strings.terminal_health),
                description = stringResource(strings.terminal_health_desc),
                onClick = { localRoute = SettingsRoutes.TerminalCheck },
            )
        }

        PreferenceGroup(heading = stringResource(strings.appearance)) {
            SteppedValueSlider(
                label = stringResource(strings.text_size),
                min = 10,
                max = 20,
                default = Settings.terminal_font_size,
                valueLabel = { "$it" },
                onValueChanged = {
                    Settings.terminal_font_size = it
                    val textSizePx = dpToPx(it.toFloat(), context)
                    terminalView.get()?.setTextSize(textSizePx)
                    TerminalBackEnd.syncCurrentTextSize(textSizePx, context.resources.displayMetrics.density)
                },
            )

            NextScreenCard(
                label = stringResource(strings.manage_terminal_font),
                description = stringResource(strings.manage_terminal_font),
                onClick = { localRoute = SettingsRoutes.TerminalFontScreen },
            )

            PreferenceList(
                label = stringResource(strings.cursor_style),
                description = stringResource(strings.cursor_style_desc),
                items = TerminalCursorStyle.entries.map { it to stringResource(it.stringRes) },
                selectedItem = TerminalCursorStyle.fromString(Settings.terminal_cursor_style),
                onItemSelected = { Settings.terminal_cursor_style = it.value },
            )
        }

        PreferenceGroup(heading = stringResource(strings.user_data)) {
            val activityResultOwner = LocalActivityResultRegistryOwner.current
            val backup = if (activityResultOwner != null) {
                rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gzip")) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    isLoading = true
                    val targetFile = getTempDir().child("terminal-backup.tar.gz")
                    runCatching {
                        withContext(Dispatchers.IO) {
                            ProcessBuilder(
                                "tar", "-czf", targetFile.absolutePath, ".",
                                "--exclude=dev", "--exclude=sys", "--exclude=proc", "--exclude=system",
                                "--exclude=apex", "--exclude=vendor", "--exclude=data", "--exclude=home",
                                "--exclude=root", "--exclude=var/cache", "--exclude=var/tmp", "--exclude=lost+found",
                                "--exclude=storage", "--exclude=system_ext", "--exclude=tmp", "--exclude=sdcard",
                            ).directory(sandboxDir()).redirectErrorStream(true).start().waitFor()
                            requireNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
                                targetFile.inputStream().use { input -> input.copyTo(output) }
                            }
                        }
                    }.onFailure { toast("错误：${it.message}") }
                    isLoading = false
                }
                }
            } else null
            val restore = if (activityResultOwner != null) {
                rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                    if (uri == null) {
                        return@rememberLauncherForActivityResult
                    }

                    scope.launch {
                        isLoading = true
                        val tempFile = getTempDir().child("terminal-backup.tar.gz")

                        try {
                            val result = withContext(Dispatchers.IO) {
                                requireNotNull(context.contentResolver.openInputStream(uri)).use { inputStream ->
                                    FileOutputStream(tempFile).use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                                }
                                sandboxDir().deleteRecursively()
                                sandboxDir().mkdirs()

                                getRuntime().exec("tar -xf ${tempFile.absolutePath} -C ${sandboxDir()}").waitFor()
                            }
                            if (result == 0) toast(strings.success) else toast(strings.failed)

                            localDir().child(".terminal_setup_ok_DO_NOT_REMOVE").createFileIfNot()
                        } catch (e: Exception) {
                            toast("错误：${e.message}")
                        } finally {
                            isLoading = false
                        }
                    }
                }
            } else null

            SettingsItem(
                label = stringResource(strings.backup),
                description = stringResource(strings.terminal_backup),
                showSwitch = false,
                default = false,
                sideEffect = { backup?.launch("terminal-backup.tar.gz") ?: toast("当前页面不支持文件选择") },
            )

            SettingsItem(
                label = stringResource(strings.restore),
                description = stringResource(strings.restore_terminal),
                showSwitch = false,
                default = false,
                sideEffect = { restore?.launch("application/gzip") ?: toast("当前页面不支持文件选择") },
            )

            SettingsItem(
                label = stringResource(strings.uninstall),
                default = false,
                description = stringResource(strings.uninstall_terminal),
                showSwitch = false,
                sideEffect = { showUninstallDialog = true },
            )
        }

        PreferenceGroup(heading = stringResource(strings.other)) {
            NextScreenCard(
                label = stringResource(strings.change_extra_keys),
                description = stringResource(strings.change_extra_keys_desc),
                onClick = { localRoute = SettingsRoutes.TerminalExtraKeys },
            )

            SettingsItem(
                label = stringResource(strings.clipboard_keybindings),
                description = stringResource(strings.clipboard_keybindings_desc),
                default = Settings.terminal_clipboard_keybindings,
                sideEffect = { Settings.terminal_clipboard_keybindings = it },
            )

            RoundedValueSlider(
                label = stringResource(strings.scrollback_buffer),
                description = stringResource(strings.scrollback_buffer_desc),
                min = 5_000,
                max = TerminalEmulator.TERMINAL_TRANSCRIPT_ROWS_MAX,
                default = Settings.terminal_scrollback_buffer,
                stepSize = 5_000,
                valueLabel = { "$it" },
            ) {
                Settings.terminal_scrollback_buffer = it
                toast(strings.restart_required)
            }

            SettingsItem(
                label = stringResource(strings.terminate_all_sessions),
                description = stringResource(strings.terminate_all_sessions_desc),
                default = Settings.terminate_sessions_on_exit,
                sideEffect = { Settings.terminate_sessions_on_exit = it },
            )

            SettingsItem(
                label = stringResource(strings.project_as_wk),
                description = stringResource(strings.project_as_wk_desc),
                default = Settings.project_as_pwd,
                sideEffect = { Settings.project_as_pwd = it },
            )

            key(exposeHomeDirState, showExposeHomeDialog) {
                SettingsItem(
                    label = stringResource(strings.expose_saf),
                    description = stringResource(strings.expose_saf_desc),
                    default = exposeHomeDirState,
                    sideEffect = {
                        if (it) showExposeHomeDialog = true else {
                            Settings.expose_home_dir = false
                            exposeHomeDirState = false
                            DocumentProvider.setDocumentProviderEnabled(context, false)
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        }

        if (showUninstallDialog) {
            AlertDialog(
                onDismissRequest = { showUninstallDialog = false },
                title = { Text(strings.attention.getString()) },
                text = { Text(strings.uninstall_terminal_warning.getString()) },
                confirmButton = {
                    TextButton(onClick = {
                        showUninstallDialog = false
                        scope.launch {
                            isLoading = true
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    localBinDir().deleteRecursively()
                                    localLibDir().deleteRecursively()
                                    sandboxDir().deleteRecursively()
                                    localDir().child(".terminal_setup_ok_DO_NOT_REMOVE").delete()
                                }
                            }
                            isLoading = false
                        }
                    }) {
                        Text(strings.delete.getString(), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showUninstallDialog = false }) {
                        Text(strings.cancel.getString())
                    }
                },
            )
        }

        if (showExposeHomeDialog) {
            AlertDialog(
                onDismissRequest = { showExposeHomeDialog = false },
                title = { Text(strings.attention.getString()) },
                text = { Text(strings.saf_expose_warning.getString()) },
                confirmButton = {
                    TextButton(onClick = {
                        Settings.expose_home_dir = true
                        DocumentProvider.setDocumentProviderEnabled(context, true)
                        exposeHomeDirState = true
                        showExposeHomeDialog = false
                    }) { Text(strings.continue_action.getString()) }
                },
                dismissButton = {
                    TextButton(onClick = { showExposeHomeDialog = false }) {
                        Text(strings.cancel.getString())
                    }
                },
            )
        }
        VdsTerminalLoadingOverlay(isLoading)
        }
    }
}
