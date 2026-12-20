package com.zfsn.visiodroidstudio.utils

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * 文件辅助工具类
 */
object FileHelper {

    /**
     * 从URI复制文件到目标目录
     * @param context 上下文
     * @param uri 源文件URI
     * @param targetFile 目标文件
     * @return 是否成功
     */
    fun copyFileFromUri(context: Context, uri: Uri, targetFile: File): Boolean {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val outputStream = FileOutputStream(targetFile)
            
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 复制文件
     * @param sourceFile 源文件
     * @param targetFile 目标文件
     * @return 是否成功
     */
    fun copyFile(sourceFile: File, targetFile: File): Boolean {
        return try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 读取文件内容
     * @param file 文件
     * @return 文件内容
     */
    fun readFile(file: File): String {
        return try {
            file.readText()
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }

    /**
     * 写入文件内容
     * @param file 文件
     * @param content 内容
     * @return 是否成功
     */
    fun writeFile(file: File, content: String): Boolean {
        return try {
            file.writeText(content)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 创建目录（包括所有父目录）
     * @param directory 目录
     * @return 是否成功
     */
    fun createDirectory(directory: File): Boolean {
        return try {
            if (!directory.exists()) {
                directory.mkdirs()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 删除文件或目录
     * @param file 文件或目录
     * @return 是否成功
     */
    fun deleteFile(file: File): Boolean {
        return try {
            if (file.isDirectory) {
                file.deleteRecursively()
            } else {
                file.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 获取文件扩展名
     * @param fileName 文件名
     * @return 扩展名
     */
    fun getFileExtension(fileName: String): String {
        val lastDotIndex = fileName.lastIndexOf('.')
        return if (lastDotIndex != -1 && lastDotIndex < fileName.length - 1) {
            fileName.substring(lastDotIndex + 1).lowercase()
        } else {
            ""
        }
    }

    /**
     * 获取文件大小（格式化）
     * @param file 文件
     * @return 格式化后的文件大小
     */
    fun getFormattedFileSize(file: File): String {
        val bytes = file.length()
        return formatFileSize(bytes)
    }

    /**
     * 格式化文件大小
     * @param bytes 字节数
     * @return 格式化后的文件大小
     */
    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024) {
            return "$bytes B"
        } else if (bytes < 1024 * 1024) {
            return "${bytes / 1024} KB"
        } else if (bytes < 1024 * 1024 * 1024) {
            return "${bytes / (1024 * 1024)} MB"
        } else {
            return "${bytes / (1024 * 1024 * 1024)} GB"
        }
    }

    /**
     * 检查文件是否为图片
     * @param fileName 文件名
     * @return 是否为图片
     */
    fun isImageFile(fileName: String): Boolean {
        val extension = getFileExtension(fileName)
        return extension in listOf("jpg", "jpeg", "png", "gif", "bmp", "webp")
    }

    /**
     * 检查文件是否为文本文件
     * @param fileName 文件名
     * @return 是否为文本文件
     */
    fun isTextFile(fileName: String): Boolean {
        val extension = getFileExtension(fileName)
        return extension in listOf("txt", "html", "css", "js", "json", "xml", "md")
    }
}
