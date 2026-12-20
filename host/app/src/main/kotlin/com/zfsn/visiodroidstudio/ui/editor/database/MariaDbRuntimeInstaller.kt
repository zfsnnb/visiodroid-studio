package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object MariaDbRuntimeInstaller {
    data class Identity(val version: String, val sha256: String, val archiveLength: Long)

    data class InstalledRuntime(val executable: File, val bootstrapDir: File)

    fun installedOrNull(target: File, identity: Identity): InstalledRuntime? {
        val marker = File(target, MARKER_NAME)
        val executable = File(target, LIBRARY_NAME)
        val systemTables = File(target, SYSTEM_TABLES_NAME)
        val charsets = File(target, CHARSETS_NAME)
        if (!target.isDirectory || !executable.isFile || !executable.canExecute() || !systemTables.isFile || !charsets.isFile) return null
        return InstalledRuntime(executable, target).takeIf { markerMatches(marker, identity) }
    }

    fun install(
        archive: File,
        target: File,
        identity: Identity,
        onExtracting: () -> Unit = {},
        onInstalling: () -> Unit = {},
        publish: (staging: File, target: File) -> Unit = { staging, destination ->
            atomicMove(staging, destination)
        },
    ): InstalledRuntime {
        require(archive.isFile && archive.length() == identity.archiveLength) { "MariaDB runtime ZIP 大小校验失败" }
        require(sha256(archive).equals(identity.sha256, ignoreCase = true)) { "MariaDB runtime SHA-256 校验失败" }
        installedOrNull(target, identity)?.let { return it }

        val parent = target.parentFile ?: error("MariaDB runtime 安装目录无效")
        val staging = File(parent, ".${target.name}.staging-${System.nanoTime()}")
        val previous = File(parent, ".${target.name}.previous-${System.nanoTime()}")
        require(staging.mkdirs()) { "无法创建 MariaDB runtime staging 目录" }
        var backedUp = false
        try {
            onExtracting()
            extractRequiredFiles(archive, staging)
            val executable = File(staging, LIBRARY_NAME)
            require(executable.isFile) { "MariaDB runtime 缺少 $LIBRARY_NAME" }
            require(executable.setExecutable(true, true) && executable.canExecute()) {
                "MariaDB runtime 无法设置 owner 可执行权限"
            }
            require(File(staging, SYSTEM_TABLES_NAME).isFile) { "MariaDB runtime 缺少 $SYSTEM_TABLES_NAME" }
            require(File(staging, CHARSETS_NAME).isFile) { "MariaDB runtime 缺少 $CHARSETS_NAME" }
            File(staging, MARKER_NAME).writeText(
                "{\"schema\":\"$MARKER_SCHEMA\",\"version\":\"${identity.version}\",\"sha256\":\"${identity.sha256}\",\"archiveLength\":${identity.archiveLength}}"
            )

            onInstalling()
            if (target.exists()) {
                atomicMove(target, previous)
                backedUp = true
            }
            publish(staging, target)
            val installed = installedOrNull(target, identity) ?: error("MariaDB runtime marker 校验失败")
            previous.deleteRecursively()
            backedUp = false
            return installed
        } catch (error: Exception) {
            if (backedUp) {
                target.deleteRecursively()
                atomicMove(previous, target)
                backedUp = false
            }
            throw error
        } finally {
            staging.deleteRecursively()
            if (!backedUp) previous.deleteRecursively()
        }
    }

    private fun extractRequiredFiles(archive: File, target: File) {
        val root = target.canonicalFile
        val prefix = root.absolutePath + File.separator
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val normalized = entry.name.replace('\\', '/')
                require(!normalized.startsWith('/') && normalized.split('/').none { it == ".." }) {
                    "MariaDB runtime ZIP 条目越界: ${entry.name}"
                }
                val output = File(root, normalized).canonicalFile
                require(output.absolutePath == root.absolutePath || output.absolutePath.startsWith(prefix)) {
                    "MariaDB runtime ZIP 条目越界: ${entry.name}"
                }
                val targetName = normalized.substringAfterLast('/')
                if (!entry.isDirectory && targetName in REQUIRED_FILES) {
                    File(root, targetName).outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }

    private fun markerMatches(file: File, identity: Identity): Boolean = runCatching {
        val text = file.readText()
        text.contains("\"schema\":\"$MARKER_SCHEMA\"") &&
            text.contains("\"version\":\"${identity.version}\"") &&
            text.contains("\"sha256\":\"${identity.sha256}\"") &&
            text.contains("\"archiveLength\":${identity.archiveLength}")
    }.getOrDefault(false)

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

    private fun atomicMove(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    const val LIBRARY_NAME = "libmariadbd-10.11.4.so"
    const val SYSTEM_TABLES_NAME = "mysql_res.zip"
    const val CHARSETS_NAME = "mysql_charsets.zip"
    private const val MARKER_NAME = "runtime.json"
    private const val MARKER_SCHEMA = "vds.mariadb-runtime"
    private val REQUIRED_FILES = setOf(LIBRARY_NAME, SYSTEM_TABLES_NAME, CHARSETS_NAME)
}
