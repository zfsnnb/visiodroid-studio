package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import java.util.zip.ZipFile

object NativePackagingLayout {
    private val elfByAbi = mapOf(
        "arm64-v8a" to ElfIdentity(elfClass = 2, machine = 183),
        "armeabi-v7a" to ElfIdentity(elfClass = 1, machine = 40),
        "x86" to ElfIdentity(elfClass = 1, machine = 3),
        "x86_64" to ElfIdentity(elfClass = 2, machine = 62)
    )

    fun verifyApk(apk: File, effectiveNativeAbis: Collection<String>, nativeEnabled: Boolean): String {
        require(apk.isFile) { "APK 不存在：${apk.absolutePath}" }
        val selected = effectiveNativeAbis.toSet()
        if (nativeEnabled) {
            require(selected.isNotEmpty()) { "原生模块已启用，但有效 ABI 为空" }
            require(selected.all(elfByAbi::containsKey)) {
                "原生模块包含不支持的 ABI：${selected.filterNot(elfByAbi::containsKey)}"
            }
        }

        ZipFile(apk).use { zip ->
            val actual = zip.entries().asSequence()
                .filterNot { it.isDirectory }
                .map { it.name }
                .filter { it.startsWith("lib/") && it.substringAfterLast('/') == "libvdsuser.so" }
                .toList()
            val expected = if (nativeEnabled) selected.map { "lib/$it/libvdsuser.so" }.toSet() else emptySet()
            require(actual.toSet() == expected && actual.size == expected.size) {
                "原生模块 libvdsuser.so ABI 不精确：expected=$expected, actual=$actual"
            }
            if (nativeEnabled) {
                selected.forEach { abi -> validateElfEntry(zip, "lib/$abi/libvdsuser.so", abi) }
            }
        }
        return if (nativeEnabled) {
            "原生模块 ABI=${selected.toList()}; libvdsuser.so=exact; ELF=verified"
        } else {
            "原生模块=disabled; libvdsuser.so=empty"
        }
    }

    private fun validateElfEntry(zip: ZipFile, path: String, abi: String) {
        val entry = zip.getEntry(path) ?: throw IllegalArgumentException("缺少原生模块 ABI $abi 条目：$path")
        val expected = elfByAbi.getValue(abi)
        require(entry.size >= 20) {
            "原生模块 ABI $abi ELF 头不完整：$path，长度 ${entry.size} 字节，至少需要 20 字节"
        }
        val header = ByteArray(64)
        val bytesRead = zip.getInputStream(entry).use { input ->
            var offset = 0
            val bytesToRead = minOf(entry.size, header.size.toLong()).toInt()
            while (offset < bytesToRead) {
                val count = input.read(header, offset, bytesToRead - offset)
                if (count < 0) break
                offset += count
            }
            offset
        }
        require(bytesRead >= 20) { "原生模块 ABI $abi ELF 头不完整：$path，仅读取 $bytesRead 字节" }
        require(
            header[0] == 0x7f.toByte() && header[1] == 69.toByte() &&
                header[2] == 76.toByte() && header[3] == 70.toByte()
        ) { "原生模块 ABI $abi 不是有效 ELF：$path" }

        val actualClass = header[4].toInt() and 0xff
        require(actualClass == 1 || actualClass == 2) {
            "原生模块 ABI $abi ELF class 无效：$path"
        }
        val minimumHeaderSize = if (actualClass == 2) 64 else 52
        require(bytesRead >= minimumHeaderSize) {
            "原生模块 ABI $abi ELF 头不完整：$path，仅读取 $bytesRead 字节，至少需要 $minimumHeaderSize 字节"
        }
        require((header[6].toInt() and 0xff) == 1) {
            "原生模块 ABI $abi ELF EI_VERSION 必须为 1：$path"
        }
        val littleEndian = when (header[5].toInt() and 0xff) {
            1 -> true
            2 -> false
            else -> throw IllegalArgumentException("原生模块 ABI $abi ELF 数据编码无效：$path")
        }
        fun unsignedShort(offset: Int): Int = if (littleEndian) {
            (header[offset].toInt() and 0xff) or ((header[offset + 1].toInt() and 0xff) shl 8)
        } else {
            ((header[offset].toInt() and 0xff) shl 8) or (header[offset + 1].toInt() and 0xff)
        }
        fun unsignedInt(offset: Int): Long = if (littleEndian) {
            (0..3).fold(0L) { value, index -> value or ((header[offset + index].toLong() and 0xff) shl (index * 8)) }
        } else {
            (0..3).fold(0L) { value, index -> (value shl 8) or (header[offset + index].toLong() and 0xff) }
        }
        require(unsignedShort(16) == 3) {
            "原生模块 ABI $abi ELF 类型必须为 ET_DYN：$path"
        }
        require(unsignedInt(20) == 1L) {
            "原生模块 ABI $abi ELF header version 必须为 1：$path"
        }
        val declaredHeaderSize = unsignedShort(if (actualClass == 2) 52 else 40)
        require(declaredHeaderSize >= minimumHeaderSize && entry.size >= declaredHeaderSize) {
            "原生模块 ABI $abi ELF 头长度不合理：$path，声明 $declaredHeaderSize 字节，实际 ${entry.size} 字节"
        }
        val actualMachine = unsignedShort(18)
        require(actualClass == expected.elfClass && actualMachine == expected.machine) {
            "原生模块 ABI $abi ELF 架构不匹配：$path，期望 ELF${expected.elfClass * 32}/e_machine=${expected.machine}，" +
                "实际 ELF${actualClass * 32}/e_machine=$actualMachine"
        }
    }

    private data class ElfIdentity(val elfClass: Int, val machine: Int)
}
