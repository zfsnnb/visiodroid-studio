package com.example.mycompose.shell

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.ParcelFileDescriptor
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NodeProcess : Service() {
    @Volatile private var started = false
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true
        stopping = false

        val port = intent?.getIntExtra(EXTRA_PORT, DEFAULT_PORT) ?: DEFAULT_PORT
        val projectPath = intent?.getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
        val entryFile = intent?.getStringExtra(EXTRA_ENTRY_FILE).orEmpty().ifBlank { "server.js" }
        val projectDir = File(projectPath)
        val libnode = File(applicationInfo.nativeLibraryDir, "libnode.so")
        val libcxx = File(applicationInfo.nativeLibraryDir, "libc++_shared.so")
        val errorFile = File(filesDir, NODE_ERROR_FILE)
        val logFile = File(filesDir, NODE_LOG_FILE)
        val stdoutFile = File(filesDir, NODE_STDOUT_FILE)
        val stderrFile = File(filesDir, NODE_STDERR_FILE)

        runCatching { errorFile.writeText("") }
        runCatching { errorFile.delete() }
        runCatching { logFile.writeText("") }
        runCatching { stdoutFile.writeText("") }
        runCatching { stderrFile.writeText("") }

        Thread({
            try {
                logFile.appendNodeLog("Node service starting")
                logFile.appendNodeLog("Project directory=${projectDir.absolutePath}, exists=${projectDir.exists()}, isDirectory=${projectDir.isDirectory}")
                logFile.appendNodeLog("Native libnode=${libnode.absolutePath}, exists=${libnode.exists()}, length=${libnode.length()}")
                if (!projectDir.isDirectory) return@Thread fail(errorFile, logFile, "Project directory does not exist: ${projectDir.absolutePath}")
                if (!libnode.isFile || libnode.length() <= 1024L * 1024L) return@Thread fail(errorFile, logFile, "nodejs-mobile runtime not found: ${libnode.absolutePath}")
                if (!libcxx.isFile) return@Thread fail(errorFile, logFile, "Node C++ runtime not found: ${libcxx.absolutePath}")
                val entry = resolveEntryFile(projectDir, entryFile)
                if (!entry.isFile) return@Thread fail(errorFile, logFile, "Node.js entry file does not exist: ${entry.absolutePath}")
                val workDir = entry.parentFile?.takeIf { it.isDirectory } ?: projectDir
                logFile.appendNodeLog("Working directory=${workDir.absolutePath}")
                System.load(libcxx.absolutePath)
                runEmbeddedNode(libnode, entry, workDir, port, errorFile, logFile, stdoutFile, stderrFile)
            } catch (e: Throwable) {
                if (!stopping) fail(errorFile, logFile, e.stackTraceToString())
            } finally {
                started = false
                if (!stopping) stopSelf()
            }
        }, "Shell-NodeProcess").start()
        return START_STICKY
    }

    private fun runEmbeddedNode(libnode: File, entry: File, workDir: File, port: Int, errorFile: File, logFile: File, stdoutFile: File, stderrFile: File) {
        logFile.appendNodeLog("Starting embedded nodejs-mobile runtime")
        val stdoutFd = ParcelFileDescriptor.open(stdoutFile, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND).detachFd()
        val stderrFd = ParcelFileDescriptor.open(stderrFile, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND).detachFd()
        val exit = EmbeddedNodeRuntime.start(libnode.absolutePath, entry.absolutePath, workDir.absolutePath, port, "127.0.0.1", stdoutFd, stderrFd)
        if (!stopping && exit != 0) {
            val nativeError = EmbeddedNodeRuntime.lastError().ifBlank { "No native dlerror detail." }
            fail(errorFile, logFile, "Embedded Node runtime exited with code=$exit\nNative error: $nativeError")
        }
    }

    override fun onDestroy() {
        stopping = true
        started = false
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    private fun fail(errorFile: File, logFile: File, message: String) {
        writeFailure(errorFile, logFile, message)
        stopSelf()
    }

    private fun writeFailure(errorFile: File, logFile: File, message: String) {
        logFile.appendNodeLog("ERROR: $message")
        errorFile.writeText(buildString {
            appendLine(message)
            appendLine()
            appendLine("---- Full Node Runtime Log ----")
            append(runCatching { logFile.readText() }.getOrDefault("Unable to read Node log."))
        })
    }

    private fun resolveEntryFile(projectDir: File, entryFile: String): File {
        val root = projectDir.canonicalFile
        val rootPrefix = root.absolutePath + File.separator
        val normalized = entryFile.trim().trimStart('/').replace('\\', '/')
        val direct = File(root, normalized).canonicalFile
        require(direct.absolutePath.startsWith(rootPrefix)) { "Node.js entry path escapes project root" }
        if (direct.isFile || '/' !in normalized) return direct
        val fallback = File(root, normalized.substringAfter('/')).canonicalFile
        require(fallback.absolutePath.startsWith(rootPrefix)) { "Node.js fallback entry path escapes project root" }
        return if (fallback.isFile) fallback else direct
    }

    private fun File.appendNodeLog(message: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        appendText("[$time] $message\n")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_PORT = "port"
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_ENTRY_FILE = "entryFile"
        const val EXTRA_ABI = "abi"
        const val DEFAULT_PORT = 5520
        const val NODE_ERROR_FILE = "node_error"
        const val NODE_LOG_FILE = "node_runtime.log"
        const val NODE_STDOUT_FILE = "node_stdout.log"
        const val NODE_STDERR_FILE = "node_stderr.log"
    }
}
