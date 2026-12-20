package com.rk.filetree

import android.content.Context
import android.os.Environment
import com.rk.file.FileObject
import com.rk.file.FileTypeManager
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings

data class FileActionContext(val file: FileObject, val context: Context)
data class FileActionType(val file: Boolean, val folder: Boolean, val rootFolder: Boolean)

abstract class FileAction {
    abstract val icon: Icon
    abstract val title: String
    abstract val type: FileActionType
    abstract fun action(context: FileActionContext)
    open fun isSupported(file: FileObject): Boolean = true
}

object FileActionProvider {
    private val actions = mutableListOf<FileAction>()
    fun registerAction(action: FileAction) { if (action !in actions) actions += action }
    fun unregisterAction(action: FileAction) { actions -= action }
}

private val plain_file = drawables.file
private val folder = drawables.folder
private val text = drawables.text
private val gradle = drawables.gradle
private val info = drawables.info

/**
 * 按文件名解析内置图标。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../filetree/FileIcon.kt` 的 `getBuiltInFileIcon`。
 */
private fun getBuiltInFileIcon(fileName: String): Icon =
    when (fileName) {
        "contract.sol",
        "LICENSE",
        "NOTICE" -> Icon.ResourceIcon(text)
        "gradlew",
        "gradlew.bat" -> Icon.ResourceIcon(gradle)
        "README.md" -> Icon.ResourceIcon(info)

        else -> {
            val ext = fileName.substringAfterLast('.', "")
            val type = FileTypeManager.fromExtension(ext)
            type.iconOverride?.get(ext) ?: type.icon ?: Icon.ResourceIcon(plain_file)
        }
    }

/**
 * 供 LSP 补全列表的文件图标提供器（[com.rk.lsp.FileIconProvider]）使用。
 *
 * VDS 未移植图标包功能，因此固定返回内置图标（等价于上游未安装图标包时的行为）。
 */
fun getDrawableFileIcon(fileName: String, isDirectory: Boolean, isExpanded: Boolean = false) =
    (if (isDirectory) Icon.ResourceIcon(folder) else getBuiltInFileIcon(fileName)).toDrawable()

/** 把外部存储根目录显示为「存储」，其余情况显示文件名。原封搬迁自上游 `FileTree.kt`。 */
fun FileObject.getAppropriateName(): String {
    return if (getAbsolutePath() == Environment.getExternalStorageDirectory().absolutePath) {
        strings.storage.getString()
    } else {
        getName()
    }
}
