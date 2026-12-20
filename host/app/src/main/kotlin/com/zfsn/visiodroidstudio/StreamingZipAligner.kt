package com.zfsn.visiodroidstudio

import org.apache.commons.compress.archivers.zip.Zip64Mode
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File

object StreamingZipAligner {
    fun align(inputFile: File, outputFile: File, alignment: Int = 4) {
        require(alignment > 0 && alignment and (alignment - 1) == 0) {
            "alignment 必须是 2 的幂次方，当前值：$alignment"
        }
        outputFile.parentFile?.mkdirs()
        ZipFile(inputFile).use { input ->
            ZipArchiveOutputStream(outputFile).use { output ->
                output.setUseZip64(Zip64Mode.AsNeeded)
                val entries = input.entriesInPhysicalOrder
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    require(input.canReadEntryData(entry)) { "无法读取 ZIP 条目：${entry.name}" }
                    val alignedEntry = ZipArchiveEntry(entry).apply {
                        if (method == ZipArchiveEntry.STORED) {
                            setAlignment(if (name.endsWith(".so")) 16 * 1024 else alignment)
                        }
                    }
                    output.putArchiveEntry(alignedEntry)
                    input.getInputStream(entry).use { contents ->
                        contents.copyTo(output)
                    }
                    output.closeArchiveEntry()
                }
            }
        }
    }
}
