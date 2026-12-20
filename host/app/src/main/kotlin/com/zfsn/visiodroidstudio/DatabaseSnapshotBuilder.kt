package com.zfsn.visiodroidstudio

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class DatabaseSnapshotResult(val archive: File, val sha256: String, val size: Long)
class DatabaseSnapshotCancelledException : IOException("数据库快照已取消")

object DatabaseSnapshotBuilder {
    private val excludedDirectories = setOf("logs", "run", "tmp")
    private val excludedFiles = setOf("database.config.php", "my.cnf")

    fun create(
        projectDir: File,
        output: File,
        maxSourceBytes: Long = MAX_SOURCE_BYTES,
        shouldContinue: () -> Boolean = { true },
    ): DatabaseSnapshotResult {
        val databaseDir = File(projectDir, ".vds/database")
        require(databaseDir.isDirectory) { "项目数据库目录不存在" }
        require(maxSourceBytes > 0L) { "数据库快照大小上限必须大于 0" }
        output.parentFile?.mkdirs()
        val staging = File(output.parentFile, ".${output.name}.staging-${System.nanoTime()}")
        var sourceBytes = 0L
        try {
            ZipOutputStream(staging.outputStream().buffered()).use { zip ->
                databaseDir.walkTopDown().onEnter { shouldContinueOrThrow(shouldContinue) }.filter { it.isFile }.forEach { source ->
                    shouldContinueOrThrow(shouldContinue)
                    val relative = source.relativeTo(databaseDir).path.replace(File.separatorChar, '/')
                    val first = relative.substringBefore('/')
                    if (first in excludedDirectories || source.name in excludedFiles ||
                        source.name.endsWith(".pid") || source.name.endsWith(".sock")) return@forEach
                    sourceBytes += source.length()
                    require(sourceBytes <= maxSourceBytes) { "数据库快照源数据超过 ${maxSourceBytes} 字节上限" }
                    zip.putNextEntry(ZipEntry(relative))
                    source.inputStream().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            shouldContinueOrThrow(shouldContinue)
                            val count = input.read(buffer)
                            if (count < 0) break
                            zip.write(buffer, 0, count)
                        }
                    }
                    zip.closeEntry()
                }
            }
            shouldContinueOrThrow(shouldContinue)
            val stagedResult = DatabaseSnapshotResult(staging, sha256(staging), staging.length())
            verify(stagedResult.archive, stagedResult.sha256, stagedResult.size, shouldContinue)
            shouldContinueOrThrow(shouldContinue)
            check(staging.renameTo(output)) { "数据库快照发布失败" }
            val result = DatabaseSnapshotResult(output, stagedResult.sha256, stagedResult.size)
            verify(result.archive, result.sha256, result.size)
            return result
        } finally {
            if (staging.exists()) staging.delete()
        }
    }

    @Throws(IOException::class)
    fun verify(archive: File, expectedSha256: String, expectedSize: Long, shouldContinue: () -> Boolean = { true }) {
        require(archive.isFile && archive.length() == expectedSize) { "数据库快照大小校验失败" }
        require(sha256(archive).equals(expectedSha256, ignoreCase = true)) { "数据库快照 SHA-256 校验失败" }
        try {
            ZipFile(archive).use { zip ->
                val names = mutableSetOf<String>()
                zip.entries().asSequence().forEach { entry ->
                    shouldContinueOrThrow(shouldContinue)
                    val normalized = entry.name.replace('\\', '/')
                    require(normalized.isNotBlank() && !normalized.startsWith('/') && normalized.split('/').none { it == ".." }) {
                        "数据库快照条目路径非法: ${entry.name}"
                    }
                    require(names.add(normalized)) { "数据库快照包含重复条目: $normalized" }
                    if (!entry.isDirectory) zip.getInputStream(entry).use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            shouldContinueOrThrow(shouldContinue)
                            if (input.read(buffer) < 0) break
                        }
                    }
                }
            }
        } catch (error: ZipException) {
            throw IOException("数据库快照 ZIP 无法读取", error)
        }
    }

    private fun shouldContinueOrThrow(shouldContinue: () -> Boolean): Boolean {
        if (!shouldContinue()) throw DatabaseSnapshotCancelledException()
        return true
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256").let { digest ->
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    const val MAX_SOURCE_BYTES = 512L * 1024L * 1024L
}
