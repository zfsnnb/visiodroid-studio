package com.rk.file

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.rk.utils.application
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun File.child(name: String): File = File(this, name)
fun File.createFileIfNot(): File = apply { parentFile?.mkdirs(); if (!exists()) createNewFile() }
fun File.createDirIfNot(): File = apply { mkdirs() }
fun getPrivateDir(context: Context = application!!): File = context.filesDir.parentFile!!
fun localDir(context: Context = application!!): File = File(getPrivateDir(context), "local").createDirIfNot()
fun localBinDir(context: Context = application!!): File = localDir(context).child("bin").createDirIfNot()
fun localLibDir(context: Context = application!!): File = localDir(context).child("lib").createDirIfNot()
fun sandboxDir(context: Context = application!!): File = localDir(context).child("sandbox").createDirIfNot()
fun sandboxHomeDir(context: Context = application!!): File = localDir(context).child("home").createDirIfNot()

/**
 * 文件抽象。
 *
 * 保留 Xed-Editor `core/main/.../file/FileObject.kt` 中 LSP 层依赖的成员：
 * 路径/名称/扩展名、父目录、输入输出流，以及 [toUri]（LSP 的
 * `TextDocumentIdentifier` 与 `WorkspaceEdit.changes` 键都用文档 URI）。
 * [canRead] / [canWrite] / [exists] 供命令系统判定保存与刷新的可用性。
 */
interface FileObject {
    fun getAbsolutePath(): String
    fun getName(): String
    fun getExtension(): String = getName().substringAfterLast('.', "")
    fun isDirectory(): Boolean
    fun isFile(): Boolean = !isDirectory()
    fun canRead(): Boolean
    fun canWrite(): Boolean
    suspend fun exists(): Boolean
    suspend fun getParentFile(): FileObject?

    /**
     * 列出子项。非目录返回空列表。
     *
     * 与上游 `FileObject.listFiles()` 同名同语义，代码搜索递归遍历用它。
     */
    suspend fun listFiles(): List<FileObject>

    suspend fun getInputStream(): InputStream
    suspend fun getOutputStream(append: Boolean): OutputStream

    /**
     * 打开输入流执行 [block]，结束后确保关闭。
     *
     * 与上游 `FileObject.useInputStream` 同名同语义，代码搜索用它做二进制探测。
     */
    suspend fun <R> useInputStream(block: suspend (InputStream) -> R): R {
        val stream = getInputStream()
        try {
            return block(stream)
        } finally {
            runCatching { stream.close() }
        }
    }

    suspend fun toUri(): Uri
    suspend fun length(): Long
}

class FileWrapper(val file: File) : FileObject {
    override fun getAbsolutePath(): String = file.absolutePath
    override fun getName(): String = file.name
    override fun isDirectory(): Boolean = file.isDirectory
    override fun canRead(): Boolean = file.canRead()
    override fun canWrite(): Boolean = file.canWrite()
    override suspend fun exists(): Boolean = withContext(Dispatchers.IO) { file.exists() }
    override suspend fun getParentFile(): FileObject? = file.parentFile?.let(::FileWrapper)

    override suspend fun listFiles(): List<FileObject> = withContext(Dispatchers.IO) {
        file.listFiles()?.map(::FileWrapper).orEmpty()
    }

    override suspend fun getInputStream(): InputStream = file.inputStream()
    override suspend fun getOutputStream(append: Boolean): OutputStream =
        if (append) file.outputStream().buffered() else file.outputStream().buffered()

    override suspend fun toUri(): Uri = withContext(Dispatchers.IO) { file.toUri() }

    override suspend fun length(): Long = withContext(Dispatchers.IO) { file.length() }

    override fun equals(other: Any?): Boolean = this === other || (other is FileWrapper && file == other.file)

    override fun hashCode(): Int = file.hashCode()

    override fun toString(): String = file.absolutePath
}

fun Uri.toFileObject(expectedIsFile: Boolean = true): FileObject = FileWrapper(File(requireNotNull(path)))

fun File.toFileWrapper(): FileWrapper = FileWrapper(this)

fun FileObject.toFile(): File? = (this as? FileWrapper)?.file
