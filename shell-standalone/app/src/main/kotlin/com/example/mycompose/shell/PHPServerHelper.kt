package com.example.mycompose.shell

import android.content.Context
import android.content.Intent
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

class PHPServerHelper(
    private val context: Context,
    private val projectDir: File,
    private val preferredPort: Int = PHPProcess.DEFAULT_PORT,
    private val databaseEnabled: Boolean = false,
    private val databaseCharset: String = "utf8mb4",
    private val databaseCollation: String = "utf8mb4_unicode_ci",
    private val pseudoStaticEnabled: Boolean = true,
    private val routerEntryFile: String = "index.php",
) {
    var port: Int = preferredPort.coerceIn(1024, 65535)
        private set
    val baseUrl: String
        get() = "http://127.0.0.1:$port/"

    fun ensureServerReady(): Boolean {
        if (isReachable()) return true
        if (databaseEnabled && !ensureDatabaseReady()) return false
        prepareRuntimeLibraries()
        preparePhpIni()
        preparePingFile()
        val router = prepareRouterFile()
        if (isReachable()) return true
        stopServer()
        clearPreviousError()
        port = findAvailablePort()
        context.startService(Intent(context, PHPProcess::class.java).apply {
            putExtra(PHPProcess.EXTRA_PORT, port)
            putExtra(PHPProcess.EXTRA_PROJECT_PATH, projectDir.absolutePath)
            putExtra(PHPProcess.EXTRA_ROUTER_FILE, router.absolutePath)
        })
        return waitUntilReady()
    }

    fun stopServer() {
        runCatching { context.stopService(Intent(context, PHPProcess::class.java)) }
        if (databaseEnabled) runCatching { context.stopService(Intent(context, DatabaseProcess::class.java)) }
    }

    private fun ensureDatabaseReady(): Boolean {
        if (DatabaseProcess.isReady()) return true
        context.startService(Intent(context, DatabaseProcess::class.java).apply {
            putExtra(DatabaseProcess.EXTRA_CHARSET, databaseCharset)
            putExtra(DatabaseProcess.EXTRA_COLLATION, databaseCollation)
        })
        val deadline = System.currentTimeMillis() + 10_000L
        while (System.currentTimeMillis() < deadline) {
            if (DatabaseProcess.isReady()) return true
            Thread.sleep(200L)
        }
        File(context.filesDir, PHPProcess.PHP_ERROR_FILE).writeText("MariaDB 未能在 ${DatabaseProcess.DEFAULT_PORT} 启动")
        return false
    }

    fun startupErrorText(): String = buildString {
        append(errorText().orEmpty().ifBlank { "PHP server did not become ready on $baseUrl." })
        val log = runtimeLogText()
        if (log.isNotBlank()) {
            appendLine()
            appendLine()
            appendLine("---- Runtime Log ----")
            append(log)
        }
    }

    private fun waitUntilReady(timeoutMs: Long = 6_000L, intervalMs: Long = 200L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (isReachable()) return true
            if (errorText() != null) return false
            Thread.sleep(intervalMs)
        }
        return isReachable()
    }

    private fun isReachable(): Boolean {
        return runCatching {
            Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", port), 250) }
            true
        }.getOrDefault(false)
    }

    private fun errorText(): String? {
        val errorFile = File(context.filesDir, PHPProcess.PHP_ERROR_FILE)
        return runCatching { errorFile.takeIf { it.isFile && it.length() > 0L }?.readText() }.getOrNull()
    }

    private fun clearPreviousError() {
        runCatching { File(context.filesDir, PHPProcess.PHP_ERROR_FILE).delete() }
        runCatching { File(context.filesDir, PHPProcess.PHP_LOG_FILE).writeText("") }
    }

    private fun findAvailablePort(): Int {
        for (candidate in preferredPort.coerceIn(1024, 65535)..(preferredPort.coerceIn(1024, 65535) + 49).coerceAtMost(65535)) {
            if (canBind(candidate)) return candidate
        }
        return preferredPort.coerceIn(1024, 65535)
    }

    private fun canBind(candidate: Int): Boolean {
        return runCatching {
            ServerSocket(candidate).use { socket ->
                socket.reuseAddress = true
                true
            }
        }.getOrDefault(false)
    }

    private fun runtimeLogText(): String {
        val logFile = File(context.filesDir, PHPProcess.PHP_LOG_FILE)
        return runCatching { logFile.takeIf { it.isFile }?.readText().orEmpty() }.getOrDefault("")
    }

    private fun prepareRuntimeLibraries() {
        val libDir = File(context.filesDir, "php")
        val markerFile = File(libDir, "runtime.json")
        val assetStamp = runCatching {
            ZipFile(context.packageCodePath).use { zip -> zip.getEntry("assets/php/$PHP_LIB_ZIP")?.crc ?: -1L }
        }.getOrDefault(-1L)
        val marker = runCatching { markerFile.readText() }.getOrDefault("")
        val exactMarker = marker.contains("\"assetStamp\":$assetStamp") &&
            marker.contains("\"runtimeSha\":\"${PhpRuntimeVersion.SHA256}\"") &&
            marker.contains("\"archiveLength\":") && marker.contains("\"appVersion\":")
        if (markerFile.isFile && exactMarker && File(libDir, "lib/libandroid-support.so").isFile) return

        val staging = File(context.filesDir, "php.staging")
        if (staging.exists()) staging.deleteRecursively()
        staging.mkdirs()
        try {
            val stagingRoot = staging.canonicalFile
            val rootPrefix = stagingRoot.absolutePath + File.separator
            context.assets.open("php/$PHP_LIB_ZIP").use { input ->
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val outFile = File(stagingRoot, entry.name).canonicalFile
                        require(outFile.absolutePath == stagingRoot.absolutePath || outFile.absolutePath.startsWith(rootPrefix)) { "PHP runtime ZIP 条目越界" }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { output -> zip.copyTo(output) }
                            outFile.setExecutable(true, false)
                            outFile.setReadable(true, false)
                        }
                        zip.closeEntry()
                    }
                }
            }
            require(File(staging, "lib/libandroid-support.so").isFile) { "PHP runtime 缺少 libandroid-support.so" }
            File(staging, "runtime.json").writeText("{\"assetStamp\":$assetStamp,\"runtimeSha\":\"${PhpRuntimeVersion.SHA256}\",\"archiveLength\":0,\"appVersion\":0}")
            val previous = File(context.filesDir, "php.previous")
            if (libDir.exists()) check(libDir.renameTo(previous)) { "PHP runtime 旧目录备份失败" }
            if (!staging.renameTo(libDir)) {
                if (previous.exists()) previous.renameTo(libDir)
                error("PHP runtime 目录发布失败")
            }
            previous.deleteRecursively()
        } catch (error: Exception) {
            if (staging.exists()) staging.deleteRecursively()
            throw error
        }
    }

    private fun preparePhpIni() {
        val phpIni = File(context.filesDir, "php/${PHPProcess.PHP_INI_FILE}")
        if (phpIni.isFile && phpIni.length() > 0L) {
            File(context.filesDir, "php/tmp").mkdirs()
            return
        }
        val rawText = runCatching {
            context.assets.open("php/${PHPProcess.PHP_INI_FILE}").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault(DEFAULT_PHP_INI)
        phpIni.writeText(rawText
            .replace("\$MEMORY\$", "128")
            .replace("\$PRIVATE_FILES_PATH\$", context.filesDir.absolutePath)
        )
        File(context.filesDir, "php/tmp").mkdirs()
    }

    private fun preparePingFile() {
        runCatching { File(projectDir, "__vds_ping__.txt").writeText("ok") }
    }

    private fun prepareRouterFile(): File {
        val router = File(context.filesDir, "php/router.php")
        val root = projectDir.canonicalPath.replace("\\", "\\\\").replace("'", "\\'")
        val entry = File(projectDir, routerEntryFile.trim().trimStart('/')).canonicalFile
            .takeIf { it.path.startsWith(projectDir.canonicalPath + File.separator) || it.path == projectDir.canonicalPath }
            ?: error("伪静态入口必须位于项目目录内")
        val entryPath = entry.absolutePath.replace("\\", "\\\\").replace("'", "\\'")
        router.parentFile?.mkdirs()
        router.writeText(buildString {
            appendLine("<?php")
            appendLine("if ($pseudoStaticEnabled && !is_file('$root' . parse_url(\$_SERVER['REQUEST_URI'], PHP_URL_PATH)) && is_file('$entryPath')) {")
            appendLine("    \$_SERVER['SCRIPT_FILENAME'] = '$entryPath';")
            appendLine("    \$_SERVER['SCRIPT_NAME'] = '/' . basename('$entryPath');")
            appendLine("    \$_SERVER['PATH_INFO'] = parse_url(\$_SERVER['REQUEST_URI'], PHP_URL_PATH);")
            appendLine("    require '$entryPath';")
            appendLine("    return true;")
            appendLine("}")
            appendLine("return false;")
        })
        return router
    }

    companion object {
        private const val PHP_LIB_ZIP = "lib.zip"
        private const val DEFAULT_PHP_INI = """
memory_limit = 128M;
post_max_size = 64M;
max_execution_time = 0;
max_input_time = 0;
session.save_path = "${'$'}PRIVATE_FILES_PATH${'$'}/php/tmp";
"""
    }
}

private object PhpRuntimeVersion {
    const val SHA256 = "b6265a72317fca42abde53e05bed7c598c22bb855981ea19455ce0567d7d1391"
}
