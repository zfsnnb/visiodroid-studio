package com.zfsn.visiodroidstudio

import android.content.Context
import com.zfsn.visiodroidstudio.utils.Logger
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * ZipAligner — ZIP 文件 4 字节对齐工具
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 为什么需要 ZIP 对齐？
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * Android 系统在安装 APK 时，对 STORED（未压缩）的 entry 使用内存映射
 * (mmap) 直接访问，要求 entry 数据在 ZIP 文件中的绝对偏移量是 4 的倍数。
 * 若不满足此对齐要求：
 *   - Android 11+ (API 30+)：PackageManager 报 -124
 *     (INSTALL_FAILED_INVALID_APK) 拒绝安装
 *   - Android 7-10：部分设备出现 resources.arsc 读取失败
 *   - V2/V3 签名：签名块校验可能失败
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 算法说明（与官方 zipalign 工具相同）
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * ZIP 本地文件头（Local File Header）结构：
 *   [4]  signature  = 0x04034b50
 *   [2]  version needed
 *   [2]  flags
 *   [2]  compression method
 *   [2]  last mod time
 *   [2]  last mod date
 *   [4]  crc-32
 *   [4]  compressed size
 *   [4]  uncompressed size
 *   [2]  file name length (n)
 *   [2]  extra field length (m)
 *   [n]  file name
 *   [m]  extra field         ← 通过调整此字段长度实现数据对齐
 *   [?]  file data           ← 此处必须对齐到 alignment 字节边界
 *
 * 对齐策略：
 *   1. 计算当前 entry 数据区的起始偏移（header 起始位置 + 30 + n + m）
 *   2. 若不对齐，增大 extra 字段长度直到数据区对齐
 *   3. extra 字段填充 0 字节（合法的 ZIP extra 数据）
 *   4. 同步更新中央目录中的 extra field length 字段
 *
 * 只对 STORED 的 entry 做对齐；DEFLATED entry 不需要对齐。
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 使用方式
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *   ZipAligner.align(context, inputApk, outputApk, alignment = 4)
 *
 * 注意：此操作必须在签名之前执行。签名之后的 APK 不能再做 ZIP 对齐，
 * 否则会破坏 V2/V3 签名块。
 */
object ZipAligner {
    private const val MAX_TOOL_OUTPUT_CHARS = 64 * 1024

    /**
     * 对 ZIP 文件执行字节对齐，将结果写入 outputFile。
     *
     * @param inputFile  未对齐的 ZIP/APK 文件
     * @param outputFile 对齐后的输出文件（可与 inputFile 不同路径）
     * @param alignment  对齐字节数，APK 规范要求 4（默认值）
     */
    fun align(context: Context, inputFile: File, outputFile: File, alignment: Int = 4) {
        val externalZipalign = findExternalZipalign(context)
        if (externalZipalign != null && runExternalZipalign(context, externalZipalign, inputFile, outputFile, alignment)) {
            return
        }

        alignStreaming(inputFile, outputFile, alignment)
    }

    fun align(inputFile: File, outputFile: File, alignment: Int = 4) {
        alignStreaming(inputFile, outputFile, alignment)
    }

    private fun alignStreaming(inputFile: File, outputFile: File, alignment: Int = 4) {
        val temporaryOutput = File(outputFile.parentFile, ".${outputFile.name}.${System.nanoTime()}.streaming")
        try {
            StreamingZipAligner.align(inputFile, temporaryOutput, alignment)
            requireStreamingAlignment(temporaryOutput, alignment)
            moveAlignedOutput(temporaryOutput, outputFile)
            Logger.i(
                "ZipAligner: 对齐完成，" +
                    "输入=${inputFile.length()} 字节，输出=${outputFile.length()} 字节"
            )
        } finally {
            if (temporaryOutput.exists()) temporaryOutput.delete()
        }
    }

    private fun requireStreamingAlignment(outputFile: File, alignment: Int) {
        ZipFile(outputFile).use { zip ->
            val entries = zip.entries
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                require(zip.canReadEntryData(entry)) { "无法验证 ZIP 条目：${entry.name}" }
                if (entry.method == ZipArchiveEntry.STORED) {
                    val required = if (entry.name.endsWith(".so")) 16 * 1024L else alignment.toLong()
                    require(entry.dataOffset % required == 0L) { "ZIP 条目未对齐：${entry.name}" }
                }
            }
        }
    }

    private fun findExternalZipalign(context: Context): File? {
        val sdk = AcsEnvironmentManager.androidSdkDir(context)
        val buildTools = File(sdk, "build-tools")
        return buildTools.listFiles()
            .orEmpty()
            .filter { it.isDirectory }
            .sortedByDescending { it.name }
            .map { File(it, "zipalign") }
            .firstOrNull { it.canExecute() }
    }

    private fun runExternalZipalign(
        context: Context,
        zipalign: File,
        inputFile: File,
        outputFile: File,
        alignment: Int
    ): Boolean {
        Logger.i("ZipAligner: 使用外部 zipalign：${zipalign.absolutePath}")
        val temporaryOutput = File(outputFile.parentFile, ".${outputFile.name}.${System.nanoTime()}.zipalign")
        val processBuilder = ProcessBuilder(
            zipalign.absolutePath,
            "-P", "16", "-f", "-v", alignment.toString(),
            inputFile.absolutePath,
            temporaryOutput.absolutePath
        ).redirectErrorStream(true)
        AcsEnvironmentManager.applyEnvironment(context, processBuilder.environment())
        return try {
            val process = processBuilder.start()
            val output = StringBuilder()
            val outputReader = thread(name = "zipalign-output") {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> appendToolOutput(output, line) }
                }
            }
            val finished = process.waitFor(120, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                process.waitFor(5, TimeUnit.SECONDS)
                outputReader.join(5_000)
                Logger.w("ZipAligner: 外部 zipalign 超时，改用内置对齐器")
                false
            } else if (process.exitValue() == 0 && temporaryOutput.isFile) {
                outputReader.join(5_000)
                val verifyBuilder = ProcessBuilder(
                    zipalign.absolutePath,
                    "-c", "-P", "16", "-v", alignment.toString(),
                    temporaryOutput.absolutePath
                ).redirectErrorStream(true)
                AcsEnvironmentManager.applyEnvironment(context, verifyBuilder.environment())
                val verify = verifyBuilder.start()
                val verifyOutput = StringBuilder()
                val verifyReader = thread(name = "zipalign-verify-output") {
                    verify.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line -> appendToolOutput(verifyOutput, line) }
                    }
                }
                val verified = verify.waitFor(120, TimeUnit.SECONDS) && verify.exitValue() == 0
                if (!verified && verify.isAlive) {
                    verify.destroyForcibly()
                    verify.waitFor(5, TimeUnit.SECONDS)
                }
                verifyReader.join(5_000)
                if (!verified) {
                    Logger.w("ZipAligner: 外部 zipalign 验证失败：${verifyOutput.toString().trim()}")
                } else {
                    moveAlignedOutput(temporaryOutput, outputFile)
                    Logger.i("ZipAligner: 外部 zipalign 完成并通过验证，输出=${outputFile.length()} 字节")
                }
                verified
            } else {
                outputReader.join(5_000)
                Logger.w("ZipAligner: 外部 zipalign 失败，exit=${process.exitValue()}，输出=${output.toString().trim()}")
                false
            }
        } catch (e: Exception) {
            Logger.w("ZipAligner: 外部 zipalign 执行异常：${e.message}")
            false
        } finally {
            if (temporaryOutput.exists()) temporaryOutput.delete()
        }
    }

    private fun moveAlignedOutput(temporaryOutput: File, outputFile: File) {
        outputFile.parentFile?.mkdirs()
        Files.move(
            temporaryOutput.toPath(),
            outputFile.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        )
    }

    private fun appendToolOutput(output: StringBuilder, line: String) {
        if (output.length >= MAX_TOOL_OUTPUT_CHARS) return
        val remaining = MAX_TOOL_OUTPUT_CHARS - output.length
        output.appendLine(line.take(remaining))
    }
}
