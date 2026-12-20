package com.example.mycompose.shell

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.io.File
import java.io.InterruptedIOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PHPProcess : Service() {
    @Volatile private var started = false
    @Volatile private var phpProcess: Process? = null
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true
        stopping = false

        val port = intent?.getIntExtra(EXTRA_PORT, DEFAULT_PORT) ?: DEFAULT_PORT
        val projectPath = intent?.getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
        val projectDir = File(projectPath)
        val php = File(applicationInfo.nativeLibraryDir, PHP_LIBRARY_NAME)
        val lib = File(filesDir, "php/lib")
        val errorFile = File(filesDir, PHP_ERROR_FILE)
        val logFile = File(filesDir, PHP_LOG_FILE)
        val phpIni = File(filesDir, "php/$PHP_INI_FILE")
        val router = intent?.getStringExtra(EXTRA_ROUTER_FILE)?.let(::File)

        runCatching { errorFile.writeText("") }
        runCatching { errorFile.delete() }
        runCatching { logFile.writeText("") }

        Thread({
            try {
                logFile.appendPhpLog("PHP service starting")
                logFile.appendPhpLog("Project directory=${projectDir.absolutePath}, exists=${projectDir.exists()}, isDirectory=${projectDir.isDirectory}")
                logFile.appendPhpLog("PHP executable=${php.absolutePath}, exists=${php.exists()}, canExecute=${php.canExecute()}, length=${php.length()}")
                logFile.appendPhpLog("PHP ini=${phpIni.absolutePath}, exists=${phpIni.exists()}, length=${phpIni.length()}")
                logFile.appendPhpLog("Runtime lib dir=${lib.absolutePath}, exists=${lib.exists()}, files=${lib.listFiles()?.size ?: 0}")

                if (!projectDir.isDirectory) {
                    writeFailure(errorFile, logFile, "Project directory does not exist: ${projectDir.absolutePath}")
                    stopSelf()
                    return@Thread
                }
                if (!php.isFile) {
                    writeFailure(errorFile, logFile, "PHP runtime not found: ${php.absolutePath}")
                    stopSelf()
                    return@Thread
                }
                if (!lib.isDirectory || !File(lib, "libandroid-support.so").isFile) {
                    writeFailure(errorFile, logFile, "PHP runtime libraries are missing. Expected ${File(lib, "libandroid-support.so").absolutePath}")
                    stopSelf()
                    return@Thread
                }

                val command = buildList {
                    addAll(listOf(php.absolutePath, "-S", "127.0.0.1:$port", "-t", projectDir.absolutePath, "-c", phpIni.absolutePath))
                    router?.takeIf { it.isFile }?.let { add(it.absolutePath) }
                }
                logFile.appendPhpLog("Command=${command.joinToString(" ")}")
                val process = ProcessBuilder(command)
                    .directory(projectDir)
                    .redirectErrorStream(true)
                    .apply { environment()["LD_LIBRARY_PATH"] = lib.absolutePath }
                    .start()
                phpProcess = process
                logFile.appendPhpLog("PHP process started")

                val outputBuffer = StringBuilder()
                val readerThread = Thread({
                    try {
                        process.inputStream.bufferedReader().useLines { lines ->
                            lines.forEach { line ->
                                outputBuffer.appendLine(line)
                                logFile.appendPhpLog("php: $line")
                            }
                        }
                    } catch (e: InterruptedIOException) {
                        if (!stopping) logFile.appendPhpLog("PHP output reader interrupted: ${e.message}")
                    } catch (e: Exception) {
                        if (!stopping) logFile.appendPhpLog("PHP output reader failed: ${e.stackTraceToString()}")
                    }
                }, "Shell-PHPOutput")
                readerThread.start()

                val exitCode = process.waitFor()
                readerThread.join(500L)
                logFile.appendPhpLog("PHP process exited with code=$exitCode, stopping=$stopping")
                if (!stopping && exitCode != 0) {
                    val output = outputBuffer.toString().ifBlank { "PHP process exited with code=$exitCode and produced no output." }
                    writeFailure(errorFile, logFile, output)
                }
            } catch (e: Exception) {
                if (!stopping) writeFailure(errorFile, logFile, e.stackTraceToString()) else logFile.appendPhpLog("PHP service stopped: ${e.message}")
            } finally {
                started = false
                if (!stopping) stopSelf()
            }
        }, "Shell-PHPProcess").start()

        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        started = false
        runCatching { phpProcess?.destroy() }
        phpProcess = null
        super.onDestroy()
    }

    private fun writeFailure(errorFile: File, logFile: File, message: String) {
        logFile.appendPhpLog("ERROR: $message")
        errorFile.writeText(buildString {
            appendLine(message)
            appendLine()
            appendLine("---- Full PHP Runtime Log ----")
            append(runCatching { logFile.readText() }.getOrDefault("Unable to read PHP log."))
        })
    }

    private fun File.appendPhpLog(message: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        appendText("[$time] $message\n")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_PORT = "port"
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_ROUTER_FILE = "routerFile"
        const val DEFAULT_PORT = 5511
        const val PHP_LIBRARY_NAME = "libphp-8.2.8.so"
        const val PHP_INI_FILE = "php.ini"
        const val PHP_ERROR_FILE = "php_error"
        const val PHP_LOG_FILE = "php_runtime.log"
    }
}
