package com.zfsn.visiodroidstudio

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object AtomicProjectFiles {
    fun writeText(target: File, content: String) {
        writePair(mapOf(target to content))
    }

    internal fun writePair(
        updates: Map<File, String>,
        replace: (File, File) -> Unit = ::atomicReplace
    ) {
        if (updates.isEmpty()) return
        val snapshots = updates.keys.associateWith { target ->
            require(!target.isDirectory) { "项目配置目标是目录：${target.absolutePath}" }
            FileSnapshot(target.exists(), target.takeIf(File::isFile)?.readBytes())
        }
        val temporaryFiles = linkedMapOf<File, File>()
        try {
            updates.forEach { (target, content) ->
                val parent = target.parentFile ?: error("项目配置缺少父目录：${target.absolutePath}")
                require(parent.mkdirs() || parent.isDirectory) { "无法创建项目配置目录：${parent.absolutePath}" }
                val temporary = Files.createTempFile(parent.toPath(), ".${target.name}.", ".tmp").toFile()
                FileOutputStream(temporary).use { output ->
                    output.write(content.toByteArray(Charsets.UTF_8))
                    output.fd.sync()
                }
                temporaryFiles[target] = temporary
            }
            temporaryFiles.forEach { (target, temporary) -> replace(temporary, target) }
        } catch (error: Throwable) {
            snapshots.forEach { (target, snapshot) ->
                runCatching {
                    if (snapshot.existed) {
                        val parent = target.parentFile ?: error("项目配置缺少父目录：${target.absolutePath}")
                        val rollback = Files.createTempFile(parent.toPath(), ".${target.name}.", ".rollback").toFile()
                        try {
                            FileOutputStream(rollback).use { output ->
                                output.write(snapshot.content ?: ByteArray(0))
                                output.fd.sync()
                            }
                            atomicReplace(rollback, target)
                        } finally {
                            rollback.delete()
                        }
                    } else if (target.exists()) {
                        require(target.delete()) { "无法回滚新建配置：${target.absolutePath}" }
                    }
                }.onFailure(error::addSuppressed)
            }
            throw error
        } finally {
            temporaryFiles.values.forEach(File::delete)
        }
    }

    internal fun atomicReplace(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private data class FileSnapshot(val existed: Boolean, val content: ByteArray?)
}
