package com.zfsn.visiodroidstudio.ui.editor.php

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.zfsn.visiodroidstudio.ui.editor.database.PhpIdentity
import com.zfsn.visiodroidstudio.ui.editor.database.PhpOwner
import java.io.File
import java.io.InterruptedIOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class PHPProcess : Service() {
    @Volatile
    private var phpProcess: Process? = null
    private val workerProcesses = mutableSetOf<Process>()
    private val workers = mutableSetOf<Thread>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycle.serviceStarted()
        val target = intent?.toTarget() ?: run {
            stopIfIdle(startId)
            return START_NOT_STICKY
        }
        if (intent.action == ACTION_CANCEL_GENERATION || intent.action == ACTION_FAIL_GENERATION) {
            val retired = if (intent.action == ACTION_FAIL_GENERATION) {
                processTargets.fail(target)
            } else {
                processTargets.retire(target)
            }
            if (retired) {
                stopCurrentProcess()
                stopSelfResult(startId)
            } else {
                stopIfIdle(startId)
            }
            return START_NOT_STICKY
        }
        val accepted = if (intent.action == ACTION_RESTORE_GENERATION) {
            val successorGeneration = intent.getLongExtra(EXTRA_SUCCESSOR_GENERATION, 0L)
            processTargets.restore(target, successorGeneration)
        } else {
            processTargets.accept(target)
        }
        if (!accepted) {
            stopIfIdle(startId)
            return START_NOT_STICKY
        }
        stopCurrentProcess()

        val port = target.identity.port
        val projectPath = target.identity.runtimeProjectPath
        val projectDir = File(projectPath)
        val pseudoStaticEnabled = intent?.getBooleanExtra(EXTRA_PSEUDO_STATIC_ENABLED, true) ?: true
        val routerEntryFile = intent?.getStringExtra(EXTRA_ROUTER_ENTRY_FILE).orEmpty().ifBlank { "index.php" }
        val nativeLibraryDir = File(applicationInfo.nativeLibraryDir)
        val php = nativeLibraryDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("libphp") && it.name.endsWith(".so", ignoreCase = true) }
            ?.maxByOrNull(File::length)
        val lib = File(filesDir, "php/lib")
        val errorFile = File(filesDir, PHP_ERROR_FILE)
        val logFile = File(filesDir, PHP_LOG_FILE)
        val pidFile = File(filesDir, PHP_PID_FILE)
        val phpIni = File(filesDir, "php/$PHP_INI_FILE")
        val router = privateRouterFile(projectDir, port, pseudoStaticEnabled, routerEntryFile)

        runCatching { errorFile.writeText("") }
        runCatching { errorFile.delete() }
        runCatching { logFile.writeText("") }
        runCatching { pidFile.writeText(android.os.Process.myPid().toString()) }

        val worker = Thread({
            var processTracked = false
            var workerProcess: Process? = null
            try {
                logFile.appendPhpLog("PHP service starting")
                logFile.appendPhpLog("App nativeLibraryDir=${applicationInfo.nativeLibraryDir}")
                logFile.appendPhpLog("Project directory=${projectDir.absolutePath}, exists=${projectDir.exists()}, isDirectory=${projectDir.isDirectory}")
                logFile.appendPhpLog("PHP executable=${php?.absolutePath ?: "missing"}, exists=${php?.exists() == true}, canExecute=${php?.canExecute() == true}, length=${php?.length() ?: 0L}")
                logFile.appendPhpLog("PHP ini=${phpIni.absolutePath}, exists=${phpIni.exists()}, length=${phpIni.length()}")
                logFile.appendPhpLog("PHP router=${router.absolutePath}, exists=${router.exists()}, length=${router.length()}")
                logFile.appendPhpLog("Runtime lib dir=${lib.absolutePath}, exists=${lib.exists()}, files=${lib.listFiles()?.size ?: 0}")
                logFile.appendPhpLog("LD_LIBRARY_PATH=${lib.absolutePath}")

                if (!projectDir.isDirectory) {
                    writeFailure(errorFile, logFile, "Project directory does not exist: ${projectDir.absolutePath}")
                    return@Thread
                }
                if (php?.isFile != true) {
                    writeFailure(
                        errorFile,
                        logFile,
                        "当前安装包未包含 ARM64 PHP 主程序 libphp*.so。依赖库已安装，但 PHP 预览需要将主程序打包到 app/src/main/jniLibs/arm64-v8a。"
                    )
                    return@Thread
                }
                if (!lib.isDirectory || File(lib, "libandroid-support.so").isFile.not()) {
                    writeFailure(errorFile, logFile, "PHP runtime libraries are missing. Expected ${File(lib, "libandroid-support.so").absolutePath}")
                    return@Thread
                }

                val command = listOf(
                    php.absolutePath,
                    "-S", "127.0.0.1:$port",
                    "-t", projectDir.absolutePath,
                    "-c", phpIni.absolutePath,
                    router.absolutePath,
                )
                if (!processTargets.isCurrent(target)) return@Thread
                logFile.appendPhpLog("Command=${command.joinToString(" ")}")
                val process = ProcessBuilder(command)
                    .directory(projectDir)
                    .redirectErrorStream(true)
                    .apply {
                        environment()["LD_LIBRARY_PATH"] = lib.absolutePath
                    }
                    .start()
                workerProcess = process
                val publish = synchronized(this@PHPProcess) {
                    workerProcesses += process
                    processTargets.isCurrent(target).also { current ->
                        if (current) phpProcess = process
                    }
                }
                if (!publish) {
                    process.destroy()
                    if (!process.waitFor(1500L, TimeUnit.MILLISECONDS)) process.destroyForcibly()
                    return@Thread
                }
                lifecycle.processStarted()
                processTracked = true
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
                        if (processTargets.isCurrent(target)) logFile.appendPhpLog("PHP output reader interrupted: ${e.message}")
                    } catch (e: Exception) {
                        if (processTargets.isCurrent(target)) logFile.appendPhpLog("PHP output reader failed: ${e.stackTraceToString()}")
                    }
                }, "VisioDroid-PHPOutput")
                readerThread.start()

                val exitCode = process.waitFor()
                readerThread.join(500L)
                logFile.appendPhpLog("PHP process exited with code=$exitCode, current=${processTargets.isCurrent(target)}")
                if (processTargets.isCurrent(target) && exitCode != 0) {
                    val output = outputBuffer.toString().ifBlank { "PHP process exited with code=$exitCode and produced no output." }
                    writeFailure(errorFile, logFile, output)
                }
            } catch (e: Exception) {
                if (processTargets.isCurrent(target)) writeFailure(errorFile, logFile, e.stackTraceToString())
            } finally {
                if (processTracked) lifecycle.processStopped()
                runCatching { router.delete() }
                synchronized(this@PHPProcess) {
                    if (phpProcess === workerProcess) phpProcess = null
                    workerProcess?.let(workerProcesses::remove)
                    workers.remove(Thread.currentThread())
                }
                lifecycle.workerStopped()
                if (processTargets.processFailed(target)) stopSelfResult(startId) else stopIfIdle(startId)
            }
        }, "VisioDroid-PHPProcess")
        synchronized(this) { workers += worker }
        lifecycle.workerStarted()
        worker.start()

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        processTargets.invalidate()
        stopCurrentProcess()
        runCatching { File(filesDir, PHP_PID_FILE).delete() }
        lifecycle.serviceStopped()
        super.onDestroy()
    }

    @Synchronized
    private fun stopCurrentProcess() {
        workers.toList().forEach(Thread::interrupt)
        val processes = (workerProcesses + listOfNotNull(phpProcess)).toSet()
        processes.forEach { process ->
            runCatching {
                process.destroy()
                if (!process.waitFor(1500L, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    process.waitFor(1500L, TimeUnit.MILLISECONDS)
                }
            }
        }
        workerProcesses.removeAll(processes)
        if (phpProcess in processes) phpProcess = null
    }

    @Synchronized
    private fun stopIfIdle(startId: Int) {
        if (processTargets.current() == null && workers.isEmpty() && workerProcesses.isEmpty() && phpProcess == null) {
            stopSelfResult(startId)
        }
    }

    private fun Intent.toTarget(): PhpProcessTarget {
        val port = getIntExtra(EXTRA_PORT, DEFAULT_PORT).coerceIn(1024, 65535)
        val projectPath = getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
        val runtimeProjectPath = getStringExtra(EXTRA_RUNTIME_PROJECT_PATH).orEmpty().ifBlank { projectPath }
        return PhpProcessTarget(
            generation = getLongExtra(EXTRA_GENERATION, 0L),
            identity = PhpIdentity(
                File(projectPath).canonicalPath,
                port,
                File(runtimeProjectPath).canonicalPath,
                getLongExtra(EXTRA_SNAPSHOT_GENERATION, 0L),
            ),
            owner = PhpOwner(
                getStringExtra(EXTRA_OWNER_ID).orEmpty(),
                getBooleanExtra(EXTRA_OWNER_PERSISTENT, false),
            ),
        )
    }

    private fun privateRouterFile(projectDir: File, port: Int, pseudoStaticEnabled: Boolean, routerEntryFile: String): File {
        val routerDirectory = File(filesDir, "php/router")
        check(routerDirectory.mkdirs() || routerDirectory.isDirectory)
        val canonicalFiles = filesDir.canonicalFile
        val canonicalRouterDirectory = routerDirectory.canonicalFile
        check(canonicalRouterDirectory.toPath().startsWith(canonicalFiles.toPath()))
        val router = File.createTempFile("vds-$port-", ".php", canonicalRouterDirectory)
        val healthPath = PhpHealthProtocol.ENDPOINT_PATH.replace("'", "\\'")
        val target = checkNotNull(processTargets.current())
        val healthResponse = PhpHealthProtocol.responseFor(
            target.identity.projectPath,
            port,
            target.identity.snapshotGeneration,
            target.generation,
        ).replace("'", "\\'")
        val safeRoot = projectDir.canonicalPath.replace("\\", "\\\\").replace("'", "\\'")
        val safeEntry = routerEntryFile.trim().trimStart('/').replace('\\', '/').replace("'", "\\'")
        val entry = File(projectDir, safeEntry).canonicalFile
        require(entry.path == projectDir.canonicalPath || entry.path.startsWith(projectDir.canonicalPath + File.separator))
        val safeEntryAbsolute = entry.absolutePath.replace("\\", "\\\\").replace("'", "\\'")
        router.writeText(
            "<?php\n" +
                "if (parse_url(\$_SERVER['REQUEST_URI'], PHP_URL_PATH) === '$healthPath') {\n" +
                "    header('Content-Type: text/plain; charset=utf-8');\n" +
                "    echo '$healthResponse';\n" +
                "    return true;\n" +
                "}\n" +
                "if (" + pseudoStaticEnabled + " && !is_file('" + safeRoot + "' . parse_url(\$_SERVER['REQUEST_URI'], PHP_URL_PATH)) && is_file('$safeEntryAbsolute')) {\n" +
                "    \$_SERVER['SCRIPT_FILENAME'] = '$safeEntryAbsolute';\n" +
                "    \$_SERVER['SCRIPT_NAME'] = '/' . basename('$safeEntryAbsolute');\n" +
                "    \$_SERVER['PATH_INFO'] = parse_url(\$_SERVER['REQUEST_URI'], PHP_URL_PATH);\n" +
                "    require '$safeEntryAbsolute';\n" +
                "    return true;\n" +
                "}\n" +
                "return false;\n",
        )
        return router
    }

    private fun writeFailure(errorFile: File, logFile: File, message: String) {
        logFile.appendPhpLog("ERROR: $message")
        val detail = buildString {
            appendLine(message)
            appendLine()
            appendLine("---- Full PHP Runtime Log ----")
            append(runCatching { logFile.readText() }.getOrDefault("Unable to read PHP log."))
        }
        errorFile.writeText(detail)
    }

    private fun File.appendPhpLog(message: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        appendText("[$time] $message\n")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        internal val lifecycle = PhpServiceLifecycleState()
        private val processTargets = PhpProcessTargetState()
        internal fun currentTarget(): PhpProcessTarget? = processTargets.current()
        internal fun reuseTarget(target: PhpProcessTarget): Boolean = processTargets.reuse(target)
        const val EXTRA_PORT = "port"
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_RUNTIME_PROJECT_PATH = "runtimeProjectPath"
        const val EXTRA_SNAPSHOT_GENERATION = "snapshotGeneration"
        const val EXTRA_GENERATION = "generation"
        const val EXTRA_OWNER_ID = "ownerId"
        const val EXTRA_OWNER_PERSISTENT = "ownerPersistent"
        const val EXTRA_PSEUDO_STATIC_ENABLED = "pseudoStaticEnabled"
        const val EXTRA_ROUTER_ENTRY_FILE = "routerEntryFile"
        const val EXTRA_SUCCESSOR_GENERATION = "successorGeneration"
        const val ACTION_CANCEL_GENERATION = "com.zfsn.visiodroidstudio.php.CANCEL_GENERATION"
        const val ACTION_FAIL_GENERATION = "com.zfsn.visiodroidstudio.php.FAIL_GENERATION"
        const val ACTION_RESTORE_GENERATION = "com.zfsn.visiodroidstudio.php.RESTORE_GENERATION"
        const val DEFAULT_PORT = 5510
        const val PHP_LIBRARY_NAME = "libphp-8.2.8.so"
        const val PHP_INI_FILE = "php.ini"
        const val PHP_PID_FILE = "php_pid"
        const val PHP_ERROR_FILE = "php_error"
        const val PHP_LOG_FILE = "php_runtime.log"
    }
}
