package com.zfsn.visiodroidstudio.ui.editor

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Css
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Web
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.rk.file.FileTypeManager
import com.rk.icons.Icon as XedResourceIcon
import java.io.File

fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.2f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}

fun validateFileName(name: String): String? {
    val trimmedName = name.trim()
    return when {
        trimmedName.isEmpty() -> "名称不能为空"
        trimmedName == "." || trimmedName == ".." -> "名称不能为 . 或 .."
        '/' in trimmedName || '\\' in trimmedName -> "名称不能包含路径分隔符"
        else -> null
    }
}

fun getFileIcon(file: File): Pair<ImageVector, Color> {
    if (file.isDirectory) return Icons.Default.Folder to Color(0xFFFFCA28)
    return when (file.extension.lowercase()) {
        "html", "htm" -> Icons.Default.Html to Color(0xFFE44D26)
        "css" -> Icons.Default.Css to Color(0xFF264DE4)
        "scss", "sass", "less" -> Icons.Default.Css to Color(0xFFC6538C)
        "js", "jsx", "mjs", "cjs" -> Icons.Default.Javascript to Color(0xFFF7DF1E)
        "ts", "tsx" -> Icons.Default.Javascript to Color(0xFF3178C6)
        "vue", "svelte" -> Icons.Default.Web to Color(0xFF42B883)
        "json" -> Icons.Default.DataObject to Color(0xFFFBC02D)
        "yaml", "yml", "toml" -> Icons.Default.Settings to Color(0xFF546E7A)
        "ini", "cfg", "conf", "properties", "env" -> Icons.Default.Tune to Color(0xFF78909C)
        "xml" -> Icons.Default.Code to Color(0xFF00897B)
        "sql" -> Icons.Default.Storage to Color(0xFFF29111)
        "java" -> Icons.Default.Source to Color(0xFFE76F00)
        "kt", "kts" -> Icons.Default.Source to Color(0xFF7F52FF)
        "c", "cpp", "h", "hpp", "hh", "hxx" -> Icons.Default.Memory to Color(0xFF29B6F6)
        "cs" -> Icons.Default.Source to Color(0xFF8E24AA)
        "go" -> Icons.Default.Api to Color(0xFF00ADD8)
        "rs" -> Icons.Default.Build to Color(0xFFE85B3A)
        "py" -> Icons.Default.Code to Color(0xFF3776AB)
        "rb" -> Icons.Default.Code to Color(0xFFCC342D)
        "lua" -> Icons.Default.Code to Color(0xFF3B48B7)
        "swift" -> Icons.Default.Code to Color(0xFFF05138)
        "dart" -> Icons.Default.Code to Color(0xFF0175C2)
        "php" -> Icons.Default.Language to Color(0xFF777BB4)
        "sh", "bash", "zsh" -> Icons.Default.Terminal to Color(0xFF43A047)
        "bat", "cmd", "ps1" -> Icons.Default.Terminal to Color(0xFF0277BD)
        "md" -> Icons.Default.Article to Color(0xFF78909C)
        "txt" -> Icons.Default.Description to Color(0xFF78909C)
        "log" -> Icons.Default.Subject to Color(0xFF9E9E9E)
        "pdf" -> Icons.Default.PictureAsPdf to Color(0xFFD32F2F)
        "png", "jpg", "jpeg", "webp", "gif", "ico" -> Icons.Default.Image to Color(0xFF43A047)
        "svg" -> Icons.Default.Image to Color(0xFFFFB300)
        "mp3", "wav", "ogg", "flac" -> Icons.Default.Audiotrack to Color(0xFFF06292)
        "mp4", "avi", "mov", "mkv", "webm" -> Icons.Default.Movie to Color(0xFFEF5350)
        "gradle" -> Icons.Default.BuildCircle to Color(0xFF02A4CD)
        "zip", "jar", "aar", "7z", "tar", "gz", "rar" -> Icons.Default.FolderZip to Color(0xFFFF7043)
        "apk" -> Icons.Default.Android to Color(0xFF43A047)
        else -> Icons.Default.InsertDriveFile to Color(0xFF9E9E9E)
    }
}

/**
 * Resolve the same per-language resources used by the LSP/file-type registry.
 * The editor file tree previously reduced most languages to generic Material
 * icons, so Lua, SQL, YAML and several other extensions only differed by tint.
 */
fun getResolvedFileIcon(file: File): Pair<XedResourceIcon, Color> {
    if (file.isDirectory) {
        return XedResourceIcon.VectorIcon(Icons.Default.Folder) to Color(0xFFFFCA28)
    }

    val extension = file.extension.lowercase()
    val fileType = FileTypeManager.fromFileName(file.name)
    val icon = fileType.iconOverride?.get(extension) ?: fileType.getResolvedIcon()
    // Built-in vector resources are monochrome by design. Keep their shapes,
    // but apply the conventional language color so they remain visible in
    // both light and dark file trees.
    val color = when (extension) {
        "js", "jsx", "mjs", "cjs" -> Color(0xFFF0C808)
        "ts", "tsx", "mts", "cts" -> Color(0xFF3178C6)
        "html", "htm", "xhtml" -> Color(0xFFE44D26)
        "css" -> Color(0xFF2965F1)
        "scss", "sass" -> Color(0xFFCD6799)
        "less" -> Color(0xFF1D365D)
        "json", "jsonc", "jsonl" -> Color(0xFFB8860B)
        "yaml", "yml", "eyaml", "eyml" -> Color(0xFFCB171E)
        "lua", "luau" -> Color(0xFF4C6EF5)
        "sql", "dsql", "sqllite" -> Color(0xFFF29111)
        "py", "pyi" -> Color(0xFF3776AB)
        "rs" -> Color(0xFFCE422B)
        "go" -> Color(0xFF00ADD8)
        "java" -> Color(0xFFE76F00)
        "kt", "kts" -> Color(0xFF7F52FF)
        "md", "markdown" -> Color(0xFF6B7280)
        else -> Color(0xFF607D8B)
    }
    return icon to color
}

/**
 * 重命名版本：避免和 ui/editor/EditorFileTree.kt 中的同名函数产生冲突
 */
fun collectAllDirPathsSet(root: File): Set<String> {
    val result = mutableSetOf<String>()
    fun traverse(file: File) {
        if (file.isDirectory) {
            result.add(file.absolutePath)
            file.listFiles()?.forEach { traverse(it) }
        }
    }
    traverse(root)
    return result
}
