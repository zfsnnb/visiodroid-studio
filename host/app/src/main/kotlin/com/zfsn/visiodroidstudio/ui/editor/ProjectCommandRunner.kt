package com.zfsn.visiodroidstudio.ui.editor

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

object ProjectCommandRunner {
    private const val CONFIG_FILE = "vds_commands.json"

    fun run(projectDir: File, commandId: String, argsJson: String): JSONObject {
        val root = projectDir.canonicalFile
        val config = File(root, CONFIG_FILE)
        if (!config.isFile) return error("缺少 $CONFIG_FILE，无法执行 native 命令")
        val commands = JSONObject(config.readText()).optJSONArray("commands") ?: JSONArray()
        val command = (0 until commands.length()).asSequence()
            .mapNotNull { commands.optJSONObject(it) }
            .firstOrNull { it.optString("id") == commandId }
            ?: return error("命令未在白名单中配置：$commandId")
        val executable = File(root, command.getString("path")).canonicalFile
        if (!isAllowedExecutable(root, executable)) return error("命令路径越界：仅允许项目目录或 /storage/emulated/0 公共目录")
        if (!executable.isFile || !executable.canExecute()) return error("命令不可执行：${command.optString("path")}")
        val baseArgs = command.optJSONArray("args")?.toStringList().orEmpty()
        val runtimeArgs = runCatching { JSONArray(argsJson.ifBlank { "[]" }).toStringList() }.getOrDefault(emptyList())
        val process = ProcessBuilder(listOf(executable.absolutePath) + baseArgs + runtimeArgs)
            .directory(root)
            .redirectErrorStream(false)
            .start()
        return collect(process, command.optLong("timeoutSeconds", 15L).coerceIn(1L, 60L))
    }

    private fun collect(process: Process, timeoutSeconds: Long): JSONObject {
        val executor = Executors.newFixedThreadPool(2)
        val stdout = executor.submit<String> { process.inputStream.bufferedReader().use { it.readText().take(16_000) } }
        val stderr = executor.submit<String> { process.errorStream.bufferedReader().use { it.readText().take(16_000) } }
        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            process.destroy()
            executor.shutdownNow()
            return error("命令执行超时")
        }
        return try { JSONObject().apply {
            put("success", process.exitValue() == 0)
            put("exitCode", process.exitValue())
            put("stdout", stdout.get())
            put("stderr", stderr.get())
        } } finally { executor.shutdownNow() }
    }

    fun runExternal(projectDir: File, path: String, argsJson: String): JSONObject {
        val root = projectDir.canonicalFile
        val executable = File(path).canonicalFile
        if (!isAllowedExecutable(root, executable)) return error("命令路径越界：仅允许项目目录或 /storage/emulated/0 公共目录")
        if (!executable.isFile || !executable.canExecute()) return error("命令不可执行：$path")
        val runtimeArgs = runCatching { JSONArray(argsJson.ifBlank { "[]" }).toStringList() }.getOrDefault(emptyList())
        val process = ProcessBuilder(listOf(executable.absolutePath) + runtimeArgs)
            .directory(root)
            .redirectErrorStream(false)
            .start()
        return collect(process, 15L)
    }

    private fun isAllowedExecutable(root: File, executable: File): Boolean {
        val path = executable.path
        return path.startsWith(root.path) || path.startsWith("/storage/emulated/0/") || path.startsWith("/sdcard/")
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) add(optString(i))
    }

    private fun error(message: String): JSONObject = JSONObject().put("success", false).put("error", message)
}
