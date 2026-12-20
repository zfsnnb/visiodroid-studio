package com.zfsn.visiodroidstudio.node

import android.content.Context
import com.zfsn.visiodroidstudio.AcsEnvironmentManager
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object NodeNativeLibraryStripper {
    private val strippedLibraryNames = setOf("libnode.so", "libc++_shared.so")

    @Synchronized
    fun strippedLibrary(context: Context, source: File, abi: String): File {
        if (source.name !in strippedLibraryNames) return source
        require(source.isFile) { "Node native 库不存在：${source.absolutePath}" }

        val sourceHash = sha256(source)
        val cacheDir = File(context.filesDir, "runtimes/node-stripped/$abi").apply { mkdirs() }
        val target = File(cacheDir, source.name)
        val marker = File(cacheDir, "${source.name}.source.sha256")
        val markerValues = marker.readMarker()
        if (
            target.isFile && target.length() > 1024L &&
            markerValues["source"] == sourceHash &&
            markerValues["target"] == sha256(target)
        ) {
            return target
        }

        val strip = resolveStripTool(context)
        val temporary = Files.createTempFile(cacheDir.toPath(), "${source.name}.", ".tmp").toFile()
        val processOutput = Files.createTempFile(cacheDir.toPath(), "${source.name}.", ".strip.log").toFile()
        try {
            source.copyTo(temporary, overwrite = true)
            val processBuilder = ProcessBuilder(strip.absolutePath, "--strip-unneeded", temporary.absolutePath)
                .redirectErrorStream(true)
                .redirectOutput(processOutput)
            AcsEnvironmentManager.applyEnvironment(context, processBuilder.environment())
            val process = processBuilder.start()
            val completed = process.waitFor(60, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                process.waitFor(5, TimeUnit.SECONDS)
                error("精简 ${source.name} 超时")
            }
            val output = processOutput.readTextOrEmpty()
            if (process.exitValue() != 0 || !temporary.isFile || temporary.length() <= 1024L) {
                error("精简 ${source.name} 失败：${output.ifBlank { "llvm-strip exit=${process.exitValue()}" }}")
            }

            val targetHash = sha256(temporary)
            atomicReplace(temporary, target)
            val markerTemporary = Files.createTempFile(cacheDir.toPath(), "${source.name}.", ".sha256.tmp").toFile()
            try {
                markerTemporary.writeText("source=$sourceHash\ntarget=$targetHash\n")
                atomicReplace(markerTemporary, marker)
            } finally {
                markerTemporary.delete()
            }
            return target
        } finally {
            temporary.delete()
            processOutput.delete()
        }
    }

    private fun resolveStripTool(context: Context): File {
        val prebuiltRoot = File(AcsEnvironmentManager.androidNdkDir(context), "toolchains/llvm/prebuilt")
        return prebuiltRoot.listFiles().orEmpty()
            .asSequence()
            .map { File(it, "bin/llvm-strip") }
            .firstOrNull { it.isFile && it.canExecute() }
            ?: error("Node 普通套壳精简需要完整 Android NDK，请先安装或修复编译环境")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun atomicReplace(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun File.readMarker(): Map<String, String> = readTextOrEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val key = line.substringBefore('=', "").trim()
            val value = line.substringAfter('=', "").trim()
            if (key.isEmpty() || value.isEmpty()) null else key to value
        }
        .toMap()

    private fun File.readTextOrEmpty(): String = runCatching { readText().trim() }.getOrDefault("")
}
