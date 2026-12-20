package com.example.mycompose.shell

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class DatabaseProcess : Service() {
    @Volatile private var process: Process? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (process?.isAlive == true) return START_STICKY
        Thread({
            val root = File(filesDir, "database")
            val runtime = File(filesDir, "database-runtime")
            val port = DEFAULT_PORT
            val requestedCharset = intent?.getStringExtra(EXTRA_CHARSET)
            val requestedCollation = intent?.getStringExtra(EXTRA_COLLATION)
            val (charset, collation) = normalizeCharset(requestedCharset, requestedCollation)
            try {
                ensureBootstrap(root, runtime)
                val executable = File(runtime, "libmariadbd-10.11.4.so")
                require(executable.isFile && executable.setExecutable(true, true)) { "MariaDB runtime is unavailable" }
                val config = File(root, "my.cnf").apply {
                    writeText("""[mysqld]
                        # Shell database runtime stays in app-private storage for Unix socket support.
                        bind-address=127.0.0.1
                        port=$port
                        socket=${File(root, "run/mariadb.sock").absolutePath}
                        datadir=${File(root, "data").absolutePath}
                        tmpdir=${File(root, "tmp").absolutePath}
                        pid-file=${File(root, "run/mariadb.pid").absolutePath}
                        log-error=${File(root, "logs/mariadb.log").absolutePath}
                        character-sets-dir=${File(root, "charsets").absolutePath}
                        character-set-server=$charset
                        collation-server=$collation
                        skip-name-resolve=1
                    """.trimIndent() + "\n")
                }
                process = ProcessBuilder(executable.absolutePath, "--defaults-file=${config.absolutePath}", "--skip-grant-tables")
                    .directory(root)
                    .redirectErrorStream(true)
                    .apply { environment()["LD_LIBRARY_PATH"] = File(filesDir, "php/lib").absolutePath }
                    .start()
                process?.inputStream?.bufferedReader()?.useLines { lines ->
                    lines.forEach { File(root, "logs/mariadb.log").appendText(it + "\n") }
                }
                process?.waitFor()
            } catch (error: Exception) {
                File(root, "logs/mariadb.log").apply { parentFile?.mkdirs(); appendText("Startup failed: ${error.message}\n") }
            } finally {
                process = null
                stopSelf(startId)
            }
        }, "Shell-MariaDB").start()
        return START_STICKY
    }

    override fun onDestroy() {
        process?.destroy()
        process?.let { if (!it.waitFor(1500, TimeUnit.MILLISECONDS)) it.destroyForcibly() }
        process = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureBootstrap(root: File, runtime: File) {
        listOf("data", "tmp", "run", "logs").forEach { File(root, it).mkdirs() }
        if (!File(root, "data/mysql/global_priv.frm").isFile) {
            unzip(File(runtime, "mysql_res.zip"), root)
        }
        if (!File(root, "charsets/Index.xml").isFile) {
            unzip(File(runtime, "mysql_charsets.zip"), root)
        }
    }

    private fun unzip(archive: File, root: File) {
        require(archive.isFile) { "Missing MariaDB bootstrap archive: ${archive.name}" }
        val canonicalRoot = root.canonicalFile
        val prefix = canonicalRoot.absolutePath + File.separator
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val output = File(canonicalRoot, entry.name).canonicalFile
                require(output.absolutePath == canonicalRoot.absolutePath || output.absolutePath.startsWith(prefix))
                if (entry.isDirectory) output.mkdirs() else {
                    output.parentFile?.mkdirs()
                    output.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }

    companion object {
        const val DEFAULT_PORT = 55306
        const val EXTRA_CHARSET = "database_charset"
        const val EXTRA_COLLATION = "database_collation"

        private fun normalizeCharset(charset: String?, collation: String?): Pair<String, String> = when (charset to collation) {
            "utf8mb3" to "utf8mb3_general_ci" -> "utf8mb3" to "utf8mb3_general_ci"
            "latin1" to "latin1_swedish_ci" -> "latin1" to "latin1_swedish_ci"
            else -> "utf8mb4" to "utf8mb4_unicode_ci"
        }

        fun isReady(): Boolean = runCatching {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", DEFAULT_PORT), 250) }
            true
        }.getOrDefault(false)
    }
}
