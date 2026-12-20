package com.rk.settings.editor

import android.content.Context
import android.provider.OpenableColumns
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rk.components.compose.preferences.base.PreferenceGroup
import com.rk.components.compose.preferences.base.PreferenceTemplate
import com.rk.settings.Settings
import com.rk.settings.TerminalFontRevision
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import java.io.File
import java.io.FileOutputStream

const val DEFAULT_TERMINAL_FONT_PATH = "fonts/SourceCodePro-Medium.ttf"

object FontRegistry {
    data class Font(val name: String, val isAsset: Boolean, val pathOrAsset: String)
}

private val terminalFonts = listOf(
    FontRegistry.Font("Fira Code", true, "fonts/FiraCode-Regular.ttf"),
    FontRegistry.Font("JetBrains Mono", true, "fonts/JetBrainsMono-Regular.ttf"),
    FontRegistry.Font("Source Code Pro", true, "fonts/SourceCodePro-Medium.ttf"),
)
private val fontExtensions = setOf("ttf", "otf")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontScreen(modifier: Modifier = Modifier, selectedFontPath: String, defaultFontPath: String,
    warningMessage: String? = null, onSelectFont: (FontRegistry.Font) -> Unit) {
    val context = LocalContext.current
    val userFontDir = remember { File(context.filesDir, "user_fonts").also { it.mkdirs() } }
    var selectedPath by remember(selectedFontPath) { mutableStateOf(selectedFontPath.ifBlank { defaultFontPath }) }
    var userFonts by remember { mutableStateOf(emptyList<File>()) }
    var pendingFontDelete by remember { mutableStateOf<File?>(null) }

    fun refreshUserFonts() {
        userFonts = userFontDir.listFiles { file -> file.extension.lowercase() in fontExtensions }
            ?.sortedBy { it.nameWithoutExtension }
            .orEmpty()
    }

    fun isFontInUse(file: File): Boolean {
        val prefs = context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
        return file.absolutePath in setOf(
            prefs.getString("pref_global_font", SettingsDefaults.GLOBAL_FONT_KEY),
            prefs.getString("pref_editor_font", SettingsDefaults.EDITOR_FONT_KEY),
            Settings.terminal_font_path,
        )
    }

    LaunchedEffect(Unit) { refreshUserFonts() }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
        } ?: "terminal-font-${System.currentTimeMillis()}.ttf"
        if (displayName.substringAfterLast('.', "").lowercase() !in fontExtensions) return@rememberLauncherForActivityResult
        val safeDisplayName = File(displayName).name
        val target = File(userFontDir, safeDisplayName)
        runCatching {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                FileOutputStream(target).use(input::copyTo)
            }
            check(target.length() > 0L)
        }.onSuccess {
            refreshUserFonts()
            selectedPath = target.absolutePath
            onSelectFont(FontRegistry.Font(target.nameWithoutExtension, false, target.absolutePath))
            TerminalFontRevision.bump()
        }.onFailure {
            target.takeIf(File::exists)?.delete()
        }
    }

    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("终端字体") },
                navigationIcon = {
                    IconButton(onClick = { backDispatcher?.onBackPressed() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { paddingValues ->
        Column(Modifier.fillMaxSize().padding(paddingValues).verticalScroll(rememberScrollState())) {
            PreferenceGroup(heading = "代码字体") {
                warningMessage?.let {
                    PreferenceTemplate(title = { Text("终端沙盒中的 etc/font.ttf 会覆盖当前选择，请删除该文件后应用自定义字体。") })
                }
                terminalFonts.forEach { font ->
                    PreferenceTemplate(
                        title = { Text(font.name) },
                        description = { if (font.pathOrAsset == defaultFontPath) Text("默认") },
                        startWidget = { RadioButton(selectedPath == font.pathOrAsset, null) },
                        modifier = modifier.clickable {
                            selectedPath = font.pathOrAsset
                            onSelectFont(font)
                            TerminalFontRevision.bump()
                        },
                    )
                }
            }
            PreferenceGroup(heading = "导入字体") {
                userFonts.forEach { file ->
                    val inUse = selectedPath == file.absolutePath || isFontInUse(file)
                    PreferenceTemplate(
                        title = { Text(file.nameWithoutExtension) },
                        description = { if (inUse) Text("正在使用") },
                        startWidget = { RadioButton(selectedPath == file.absolutePath, null) },
                        endWidget = {
                            IconButton(onClick = { pendingFontDelete = file }, enabled = !inUse) {
                                Icon(Icons.Outlined.Delete, contentDescription = "删除字体")
                            }
                        },
                        modifier = modifier.clickable {
                            selectedPath = file.absolutePath
                            onSelectFont(FontRegistry.Font(file.nameWithoutExtension, false, file.absolutePath))
                            TerminalFontRevision.bump()
                        },
                    )
                }
                PreferenceTemplate(
                    title = { Text("导入字体") },
                    description = { Text("添加 TTF 或 OTF 字体文件") },
                    startWidget = { Icon(Icons.Outlined.FontDownload, contentDescription = null) },
                    modifier = modifier.clickable {
                        fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream"))
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    pendingFontDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingFontDelete = null },
            title = { Text("删除字体？") },
            text = { Text(file.nameWithoutExtension) },
            confirmButton = {
                TextButton(onClick = {
                    if (!isFontInUse(file)) file.delete()
                    pendingFontDelete = null
                    refreshUserFonts()
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingFontDelete = null }) { Text("取消") }
            },
        )
    }
}
