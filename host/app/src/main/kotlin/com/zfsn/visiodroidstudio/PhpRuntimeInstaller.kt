package com.zfsn.visiodroidstudio

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object PhpRuntimeInstaller {
    private val installGate = Any()
    data class Identity(
        val assetStamp: Long,
        val runtimeSha: String,
        val archiveLength: Long,
        val appVersion: Long
    )

    fun install(archive: File, target: File, identity: Identity, shouldContinue: () -> Boolean = { true }) = synchronized(installGate) {
        checkContinue(shouldContinue)
        require(archive.isFile && archive.length() == identity.archiveLength) { "PHP Runtime archive is invalid" }
        require(sha256(archive, shouldContinue).equals(identity.runtimeSha, ignoreCase = true)) { "PHP Runtime digest mismatch" }
        val marker = File(target, "runtime.json")
        if (target.isDirectory && markerMatches(marker, identity) && File(target, "lib/libandroid-support.so").isFile) return@synchronized

        val staging = File(target.parentFile ?: error("PHP Runtime parent is missing"), ".${target.name}.staging")
        val previous = File(target.parentFile, ".${target.name}.previous")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            val root = staging.canonicalFile
            val prefix = root.absolutePath + File.separator
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    checkContinue(shouldContinue)
                    val entry = zip.nextEntry ?: break
                    val output = File(root, entry.name).canonicalFile
                    require(output.absolutePath == root.absolutePath || output.absolutePath.startsWith(prefix)) { "PHP Runtime ZIP entry escapes root" }
                    if (entry.isDirectory) output.mkdirs() else {
                        output.parentFile?.mkdirs()
                        output.outputStream().use { destination ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                checkContinue(shouldContinue)
                                val count = zip.read(buffer)
                                if (count < 0) break
                                destination.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            require(File(staging, "lib/libandroid-support.so").isFile) { "PHP Runtime library is missing" }
            File(staging, "runtime.json").writeText(
                "{\"assetStamp\":${identity.assetStamp},\"runtimeSha\":\"${identity.runtimeSha}\",\"archiveLength\":${identity.archiveLength},\"appVersion\":${identity.appVersion}}"
            )
            checkContinue(shouldContinue)
            previous.deleteRecursively()
            if (target.isDirectory) check(target.renameTo(previous)) { "PHP Runtime backup failed" }
            check(staging.renameTo(target)) { "PHP Runtime publish failed" }
            previous.deleteRecursively()
        } catch (error: Exception) {
            staging.deleteRecursively()
            if (!target.isDirectory && previous.isDirectory) previous.renameTo(target)
            throw error
        }
    }

    private fun markerMatches(file: File, identity: Identity): Boolean = runCatching {
        val text = file.readText()
        markerLong(text, "assetStamp") == identity.assetStamp &&
            markerString(text, "runtimeSha") == identity.runtimeSha &&
            markerLong(text, "archiveLength") == identity.archiveLength &&
            markerLong(text, "appVersion") == identity.appVersion
    }.getOrDefault(false)

    private fun markerLong(text: String, key: String): Long = Regex("\\\"$key\\\":(-?\\d+)").find(text)?.groupValues?.get(1)?.toLong()
        ?: Long.MIN_VALUE

    private fun markerString(text: String, key: String): String = Regex("\\\"$key\\\":\\\"([^\\\"]+)\\\"").find(text)?.groupValues?.get(1).orEmpty()

    private fun sha256(file: File, shouldContinue: () -> Boolean): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                checkContinue(shouldContinue)
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun checkContinue(shouldContinue: () -> Boolean) {
        if (!shouldContinue()) throw InterruptedException("PHP Runtime installation cancelled")
    }
}
