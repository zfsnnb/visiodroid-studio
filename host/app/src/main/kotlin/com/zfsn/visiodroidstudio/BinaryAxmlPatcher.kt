package com.zfsn.visiodroidstudio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 二进制 Android XML (AXML) 字符串替换工具
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 问题背景
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * APK 内的 AndroidManifest.xml 是 aapt/aapt2 编译后的二进制 XML（AXML），
 * 而非人类可读的纯文本 XML。
 *
 * 若直接调用 file.readBytes() → String(..., UTF_8) → writeText() 进行
 * 字符串替换，会将二进制字节误解释为 UTF-8 字符，导致：
 *   1. 字节序列被错误地编解码，非 ASCII 字节被替换为 UTF-8 replacement
 *      character，文件内容损坏；
 *   2. 写回时以 UTF-8 重新编码，文件长度变化，所有偏移量和长度字段
 *      全部失效；
 *   3. apksig 在验签时尝试解析 manifest 以获取 minSdkVersion，
 *      遇到损坏的 AXML 抛出：
 *      "malformed binary resource: AndroidManifest.xml"
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 解决方案
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 本类正确解析 AXML 字符串池（ResStringPool），将目标字符串替换为实际值，
 * 重建字符串池并同步更新所有长度和偏移字段，输出合法、可安装的 AXML。
 *
 * 字符串在池中的位置（索引）保持不变，只修改字符串内容和数据区偏移，
 * 因此 AXML 元素/属性中的所有字符串索引引用依然有效。
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * AXML 文件结构（简要）
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *   [XML 文件头 8 字节]
 *     type=0x0003  headerSize=0x0008  fileSize(uint32)
 *   [ResStringPool Chunk]
 *     type=0x0001  headerSize=0x001C  chunkSize
 *     stringCount  styleCount  flags  stringsStart  stylesStart
 *     [stringCount × uint32 offsets]（相对 stringsStart）
 *     [string data]（UTF-16LE 或 UTF-8，视 flags bit8）
 *   [其余 chunks（Resource IDs、Namespace、Element 等）]
 */
object BinaryAxmlPatcher {

    // ── 魔数 / Chunk 类型（little-endian uint32） ─────────────────────────
    // XML  ：type=0x0003, headerSize=0x0008 → LE int32 = 0x00080003
    private const val XML_MAGIC: Int         = 0x00080003.toInt()
    // 字符串池：type=0x0001, headerSize=0x001C → LE int32 = 0x001C0001
    private const val STRING_POOL_MAGIC: Int = 0x001C0001.toInt()
    private const val START_ELEMENT_MAGIC: Int = 0x00100102.toInt()
    private const val END_ELEMENT_MAGIC: Int = 0x00100103.toInt()
    private const val START_NAMESPACE_MAGIC: Int = 0x00100100.toInt()
    private const val TYPE_STRING: Int = 0x03
    private const val TYPE_INT_DEC: Int = 0x10

    /** flags 中 bit-8 置位表示字符串以 UTF-8 存储（否则为 UTF-16LE） */
    private const val UTF8_FLAG = 0x00000100

    // ══════════════════════════════════════════════════════════════════════════
    // 公开接口
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 对二进制 AXML 文件执行字符串替换，返回修补后的合法 AXML 字节数组。
     *
     * 替换策略：
     *   - 遍历字符串池中的每条字符串
     *   - 若字符串与 replacements 中的某个 key 完全匹配，替换为对应 value
     *   - 字符串索引位置不变，只改变字符串内容和数据区字节偏移
     *   - 重建后的字符串池大小可能改变，所有相关长度字段同步更新
     *
     * @param axmlBytes    原始二进制 AXML（AndroidManifest.xml 完整内容）
     * @param replacements 目标字符串 → 替换值 的映射（完整匹配，不是子串）
     * @return 修补后的 AXML 字节数组（文件大小可能因字符串长度变化而改变）
     * @throws IllegalArgumentException 文件不是合法的 AXML 格式
     */
    fun patch(axmlBytes: ByteArray, replacements: Map<String, String>): ByteArray {
        require(axmlBytes.size >= 8) { "文件过小，不是合法的 AXML：${axmlBytes.size} 字节" }

        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)

        // 验证文件头 magic
        val magic = buf.getInt(0)
        require(magic == XML_MAGIC) {
            "不是二进制 AXML 文件（magic=0x${Integer.toHexString(magic and -1)}，" +
            "期望 0x${Integer.toHexString(XML_MAGIC and -1)}）"
        }

        // 遍历顶层 chunks，找到 String Pool Chunk（通常是第一个 chunk）
        var pos = 8 // 跳过文件头（type+headerSize 4字节 + fileSize 4字节）
        while (pos + 8 <= axmlBytes.size) {
            val chunkType = buf.getInt(pos)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > axmlBytes.size) break

            if (chunkType == STRING_POOL_MAGIC) {
                val patchedPool = rebuildStringPool(axmlBytes, pos, chunkSize, replacements)
                val sizeDiff    = patchedPool.size - chunkSize

                // 重建完整文件：[新文件头(8字节)] + [新字符串池] + [剩余 chunks 原样]
                val out = ByteArrayOutputStream(axmlBytes.size + sizeDiff)
                out.writeLE32(XML_MAGIC)
                out.writeLE32(axmlBytes.size + sizeDiff)   // 更新文件总大小
                out.write(patchedPool)
                // 字符串池之后的所有 chunk 保持不变
                val tailStart = pos + chunkSize
                out.write(axmlBytes, tailStart, axmlBytes.size - tailStart)
                return out.toByteArray()
            }

            pos += chunkSize
        }

        // 未找到字符串池 → 原样返回（不做修改）
        return axmlBytes
    }

    fun patchManifest(
        axmlBytes: ByteArray,
        replacements: Map<String, String>,
        permissions: List<String>,
        versionName: String? = null,
        versionCode: Int? = null
    ): ByteArray {
        val stringPatched = patch(axmlBytes, replacements)
        val metadataPatched = patchManifestVersion(stringPatched, versionName, versionCode)
        val normalized = permissions
            .map { it.trim() }
            .filter { it.startsWith("android.permission.") }
            .distinct()
        if (normalized.isEmpty()) return metadataPatched

        val parsed = parseStringPool(metadataPatched) ?: return metadataPatched
        val usesPermissionNameIndex = parsed.strings.indexOf("uses-permission")
        val applicationNameIndex = parsed.strings.indexOf("application")
        val attributeNameIndex = parsed.strings.indexOf("name")
        if (usesPermissionNameIndex < 0 || applicationNameIndex < 0 || attributeNameIndex < 0) return metadataPatched

        val existing = readDeclaredPermissions(metadataPatched, parsed.strings, usesPermissionNameIndex, attributeNameIndex)
        val additions = normalized.filterNot { it in existing }
        if (additions.isEmpty()) return metadataPatched

        val appendStrings = additions.filterNot { it in parsed.strings }
        val appendResult = appendStringsToPool(metadataPatched, parsed, appendStrings)
        val updatedBytes = appendResult.bytes
        val updatedStrings = parsed.strings + appendStrings
        val permissionIndexByName = additions.associateWith { permission ->
            val appendedIndex = appendStrings.indexOf(permission)
            if (appendedIndex >= 0) parsed.strings.size + appendedIndex else parsed.strings.indexOf(permission)
        }
        val insertOffset = findStartElementOffset(updatedBytes, updatedStrings, applicationNameIndex) ?: return updatedBytes
        val template = findUsesPermissionTemplate(updatedBytes, updatedStrings, usesPermissionNameIndex, attributeNameIndex)
            ?: return updatedBytes

        val permissionChunks = ByteArrayOutputStream()
        additions.forEach { permission ->
            val permissionIndex = permissionIndexByName[permission] ?: return@forEach
            permissionChunks.write(template.withPermissionIndex(permissionIndex))
        }
        if (permissionChunks.size() == 0) return updatedBytes

        val out = ByteArrayOutputStream(updatedBytes.size + permissionChunks.size())
        out.write(updatedBytes, 0, insertOffset)
        out.write(permissionChunks.toByteArray())
        out.write(updatedBytes, insertOffset, updatedBytes.size - insertOffset)
        val result = out.toByteArray()
        writeLE32(result, 4, result.size)
        return result
    }

    private fun patchManifestVersion(bytes: ByteArray, versionName: String?, versionCode: Int?): ByteArray {
        if (versionName == null && versionCode == null) return bytes
        var parsed = parseStringPool(bytes) ?: return bytes
        var result = bytes
        if (versionName != null && versionName !in parsed.strings) {
            result = appendStringsToPool(result, parsed, listOf(versionName)).bytes
            parsed = parseStringPool(result) ?: return result
        }

        val manifestIndex = parsed.strings.indexOf("manifest")
        val versionNameIndex = parsed.strings.indexOf("versionName")
        val versionCodeIndex = parsed.strings.indexOf("versionCode")
        val versionNameValueIndex = versionName?.let(parsed.strings::indexOf) ?: -1
        if (manifestIndex < 0) return result

        forEachStartElement(result) { offset, chunkSize ->
            if (readLE32(result, offset + 20) != manifestIndex) return@forEachStartElement
            readAttributes(result, offset, chunkSize).forEach { attr ->
                when (attr.nameIndex) {
                    versionNameIndex -> if (versionNameValueIndex >= 0) {
                        writeLE32(result, attr.offset + 8, versionNameValueIndex)
                        result[attr.offset + 15] = TYPE_STRING.toByte()
                        writeLE32(result, attr.offset + 16, versionNameValueIndex)
                    }
                    versionCodeIndex -> if (versionCode != null) {
                        writeLE32(result, attr.offset + 8, -1)
                        result[attr.offset + 15] = TYPE_INT_DEC.toByte()
                        writeLE32(result, attr.offset + 16, versionCode)
                    }
                }
            }
        }
        return result
    }

    internal fun readManifestVersion(bytes: ByteArray): Pair<String?, Int?> {
        val parsed = parseStringPool(bytes) ?: return null to null
        val manifestIndex = parsed.strings.indexOf("manifest")
        val versionNameIndex = parsed.strings.indexOf("versionName")
        val versionCodeIndex = parsed.strings.indexOf("versionCode")
        var versionName: String? = null
        var versionCode: Int? = null
        forEachStartElement(bytes) { offset, chunkSize ->
            if (readLE32(bytes, offset + 20) != manifestIndex) return@forEachStartElement
            readAttributes(bytes, offset, chunkSize).forEach { attr ->
                when (attr.nameIndex) {
                    versionNameIndex -> versionName = parsed.strings.getOrNull(attr.valueIndex)
                    versionCodeIndex -> versionCode = readLE32(bytes, attr.offset + 16)
                }
            }
        }
        return versionName to versionCode
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 字符串池重建
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 解析原始字符串池，应用替换，重建并返回新的字符串池字节序列。
     *
     * ResStringPool 内存布局：
     *   [28 字节头部]
     *   [stringCount × 4 字节字符串偏移表]（相对于 stringsStart 基址）
     *   [styleCount  × 4 字节样式偏移表]（若有）
     *   [字符串数据区]
     *   [样式数据区]（若有）
     */
    private fun rebuildStringPool(
        data: ByteArray,
        poolStart: Int,
        poolSize: Int,
        replacements: Map<String, String>
    ): ByteArray {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

        // ── 读取头部字段（28 字节固定头）────────────────────────────────────
        // +0  : chunk type (uint16) = 0x0001
        // +2  : headerSize (uint16) = 0x001C = 28
        // +4  : chunkSize (uint32)
        // +8  : stringCount (uint32)
        // +12 : styleCount (uint32)
        // +16 : flags (uint32)
        // +20 : stringsStart (uint32) 相对于 poolStart
        // +24 : stylesStart (uint32)  相对于 poolStart，0 = 无样式
        val stringCount  = buf.getInt(poolStart + 8)
        val styleCount   = buf.getInt(poolStart + 12)
        val flags        = buf.getInt(poolStart + 16)
        val stringsStart = buf.getInt(poolStart + 20)
        val stylesStart  = buf.getInt(poolStart + 24)
        val isUtf8       = (flags and UTF8_FLAG) != 0

        // ── 读取字符串偏移表 ──────────────────────────────────────────────────
        val offsetTableStart = poolStart + 28           // 头部 28 字节之后
        val strDataBase      = poolStart + stringsStart // 字符串数据区绝对起始
        val strOffsets = IntArray(stringCount) { i ->
            buf.getInt(offsetTableStart + i * 4)
        }

         // ── 读取并替换所有字符串 ───────────────────────────────────────────────
        val patchedStrings = Array(stringCount) { i ->
            val raw = readAString(data, strDataBase + strOffsets[i], isUtf8)
            var patched = raw
            // 改为子串遍历替换，解决 fileprovider 等衍生属性的冲突问题
            for ((key, value) in replacements) {
                if (patched.contains(key)) {
                    patched = patched.replace(key, value)
                }
            }
            patched
        }

        // ── 重建字符串数据区 ────────────────────────────────────────────────────
        val strDataOut = ByteArrayOutputStream()
        val newOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            newOffsets[i] = strDataOut.size()
            writeAString(strDataOut, patchedStrings[i], isUtf8)
        }
        // 字符串数据区必须 4 字节对齐（AXML 规范要求）
        while (strDataOut.size() % 4 != 0) strDataOut.write(0)
        val newStrData = strDataOut.toByteArray()

        // ── 复制样式数据（保持完全不变）────────────────────────────────────────
        val styleData: ByteArray = if (stylesStart > 0 && styleCount > 0) {
            val absStyleStart = poolStart + stylesStart
            val absStyleEnd   = poolStart + poolSize
            if (absStyleStart in 0 until data.size &&
                absStyleEnd   <= data.size &&
                absStyleEnd    > absStyleStart
            )
                data.copyOfRange(absStyleStart, absStyleEnd)
            else
                ByteArray(0)
        } else {
            ByteArray(0)
        }

        // ── 计算新偏移量 ────────────────────────────────────────────────────────
        // 新的 stringsStart = 头部(28) + 字符串偏移表 + 样式偏移表
        val newStringsStart = 28 + stringCount * 4 + styleCount * 4
        // 样式数据紧跟字符串数据之后
        val newStylesStart  = if (stylesStart > 0 && styleData.isNotEmpty())
                                  newStringsStart + newStrData.size
                              else
                                  0
        val newChunkSize    = newStringsStart + newStrData.size + styleData.size

        // ── 构建新字符串池 Chunk ────────────────────────────────────────────────
        val out = ByteArrayOutputStream(newChunkSize)
        out.writeLE32(STRING_POOL_MAGIC)
        out.writeLE32(newChunkSize)
        out.writeLE32(stringCount)
        out.writeLE32(styleCount)
        out.writeLE32(flags)
        out.writeLE32(newStringsStart)
        out.writeLE32(newStylesStart)

        // 写入新字符串偏移表
        newOffsets.forEach { out.writeLE32(it) }

        // 写入样式偏移表（原样复制，样式数据本身不修改）
        if (styleCount > 0) {
            val styleOffTableStart = offsetTableStart + stringCount * 4
            out.write(data, styleOffTableStart, styleCount * 4)
        }

        // 写入字符串数据
        out.write(newStrData)
        // 写入样式数据（若有）
        if (styleData.isNotEmpty()) out.write(styleData)

        return out.toByteArray()
    }

    private data class ParsedStringPool(
        val poolStart: Int,
        val poolSize: Int,
        val stringCount: Int,
        val styleCount: Int,
        val flags: Int,
        val stringsStart: Int,
        val stylesStart: Int,
        val strings: List<String>
    )

    private data class AppendPoolResult(val bytes: ByteArray)

    /**
     * 为 <application> 起始标签补充 android:name 属性（用于挂载自定义 Application）。
     *
     * AXML 属性通过字符串池索引 + 资源映射表解析。这里复用已有的 "name" 字符串与
     * android 命名空间索引，只需追加类名字符串并插入一条属性记录。
     */
    fun injectApplicationName(axmlBytes: ByteArray, applicationClassName: String): ByteArray {
        val parsed = parseStringPool(axmlBytes) ?: return axmlBytes
        val applicationIndex = parsed.strings.indexOf("application")
        val nameIndex = parsed.strings.indexOf("name")
        if (applicationIndex < 0 || nameIndex < 0) return axmlBytes

        val nsIndex = findAndroidNamespaceIndex(axmlBytes, parsed.strings)
            ?: findAttributeNamespaceIndex(axmlBytes, nameIndex)
            ?: return axmlBytes

        val pool = appendStringsToPool(axmlBytes, parsed, listOf(applicationClassName))
        val bytes = pool.bytes
        val valueIndex = parsed.strings.size

        var patched: ByteArray? = null
        forEachStartElement(bytes) { offset, chunkSize ->
            if (patched != null) return@forEachStartElement
            if (readLE32(bytes, offset + 20) != applicationIndex) return@forEachStartElement
            val existing = readAttributes(bytes, offset, chunkSize)
                .firstOrNull { it.nameIndex == nameIndex && it.nsIndex != 0 }
            patched = if (existing != null) {
                val result = bytes.copyOf()
                writeLE32(result, existing.offset + 8, valueIndex)
                result[existing.offset + 15] = TYPE_STRING.toByte()
                writeLE32(result, existing.offset + 16, valueIndex)
                result
            } else {
                insertAttribute(bytes, offset, chunkSize, nameIndex, nsIndex, valueIndex)
            }
        }
        return patched ?: bytes
    }

    private fun findAndroidNamespaceIndex(bytes: ByteArray, strings: List<String>): Int? {
        val target = "http://schemas.android.com/apk/res/android"
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 8
        while (pos + 8 <= bytes.size) {
            val chunkType = buf.getInt(pos)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > bytes.size) return null
            if (chunkType == START_NAMESPACE_MAGIC && pos + 24 <= bytes.size) {
                val uriIndex = readLE32(bytes, pos + 20)
                if (strings.getOrNull(uriIndex) == target) return uriIndex
            }
            pos += chunkSize
        }
        return null
    }

    private fun findAttributeNamespaceIndex(bytes: ByteArray, nameIndex: Int): Int? {
        var result: Int? = null
        forEachStartElement(bytes) { offset, chunkSize ->
            if (result != null) return@forEachStartElement
            readAttributes(bytes, offset, chunkSize).forEach { attr ->
                if (attr.nameIndex == nameIndex && attr.nsIndex != 0) result = attr.nsIndex
            }
        }
        return result
    }

    private fun insertAttribute(
        bytes: ByteArray,
        elementOffset: Int,
        chunkSize: Int,
        nameIndex: Int,
        nsIndex: Int,
        valueIndex: Int
    ): ByteArray {
        val attrStart = readLE16(bytes, elementOffset + 24)
        val attrSize = readLE16(bytes, elementOffset + 26)
        val attrCount = readLE16(bytes, elementOffset + 28)
        if (attrStart <= 0 || attrSize < 20) return bytes
        val attrsOffset = elementOffset + 16 + attrStart
        val insertAt = attrsOffset + attrCount * attrSize

        val record = ByteArray(attrSize)
        writeLE32(record, 0, nsIndex)
        writeLE32(record, 4, nameIndex)
        writeLE32(record, 8, valueIndex)
        record[15] = TYPE_STRING.toByte()
        writeLE32(record, 16, valueIndex)

        val out = ByteArrayOutputStream(bytes.size + attrSize)
        out.write(bytes, 0, insertAt)
        out.write(record)
        out.write(bytes, insertAt, bytes.size - insertAt)
        val result = out.toByteArray()
        writeLE32(result, elementOffset + 4, chunkSize + attrSize)
        writeLE16(result, elementOffset + 26, attrSize)
        writeLE16(result, elementOffset + 28, attrCount + 1)
        writeLE32(result, 4, result.size)
        return result
    }

    private data class UsesPermissionTemplate(
        val startChunk: ByteArray,
        val endChunk: ByteArray,
        val attrOffsetInStart: Int
    ) {
        fun withPermissionIndex(permissionIndex: Int): ByteArray {
            val patchedStart = startChunk.copyOf()
            writeLE32(patchedStart, attrOffsetInStart + 8, permissionIndex)
            patchedStart[attrOffsetInStart + 15] = TYPE_STRING.toByte()
            writeLE32(patchedStart, attrOffsetInStart + 16, permissionIndex)
            return patchedStart + endChunk
        }
    }

    private fun parseStringPool(bytes: ByteArray): ParsedStringPool? {
        if (bytes.size < 8) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.getInt(0) != XML_MAGIC) return null
        var pos = 8
        while (pos + 8 <= bytes.size) {
            val chunkType = buf.getInt(pos)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > bytes.size) return null
            if (chunkType == STRING_POOL_MAGIC) {
                val stringCount = buf.getInt(pos + 8)
                val styleCount = buf.getInt(pos + 12)
                val flags = buf.getInt(pos + 16)
                val stringsStart = buf.getInt(pos + 20)
                val stylesStart = buf.getInt(pos + 24)
                val isUtf8 = (flags and UTF8_FLAG) != 0
                val offsetTableStart = pos + 28
                val strDataBase = pos + stringsStart
                val strings = List(stringCount) { index ->
                    val offset = buf.getInt(offsetTableStart + index * 4)
                    readAString(bytes, strDataBase + offset, isUtf8)
                }
                return ParsedStringPool(pos, chunkSize, stringCount, styleCount, flags, stringsStart, stylesStart, strings)
            }
            pos += chunkSize
        }
        return null
    }

    private fun appendStringsToPool(bytes: ByteArray, parsed: ParsedStringPool, additions: List<String>): AppendPoolResult {
        if (additions.isEmpty()) return AppendPoolResult(bytes)
        val allStrings = parsed.strings + additions
        val isUtf8 = (parsed.flags and UTF8_FLAG) != 0
        val strDataOut = ByteArrayOutputStream()
        val offsets = IntArray(allStrings.size)
        allStrings.forEachIndexed { index, value ->
            offsets[index] = strDataOut.size()
            writeAString(strDataOut, value, isUtf8)
        }
        while (strDataOut.size() % 4 != 0) strDataOut.write(0)
        val newStrData = strDataOut.toByteArray()

        val oldStyleData = if (parsed.stylesStart > 0 && parsed.styleCount > 0) {
            val styleStart = parsed.poolStart + parsed.stylesStart
            bytes.copyOfRange(styleStart, parsed.poolStart + parsed.poolSize)
        } else {
            ByteArray(0)
        }
        val newStringsStart = 28 + allStrings.size * 4 + parsed.styleCount * 4
        val newStylesStart = if (oldStyleData.isNotEmpty()) newStringsStart + newStrData.size else 0
        val newPoolSize = newStringsStart + newStrData.size + oldStyleData.size
        val newPool = ByteArrayOutputStream(newPoolSize)
        newPool.writeLE32(STRING_POOL_MAGIC)
        newPool.writeLE32(newPoolSize)
        newPool.writeLE32(allStrings.size)
        newPool.writeLE32(parsed.styleCount)
        newPool.writeLE32(parsed.flags)
        newPool.writeLE32(newStringsStart)
        newPool.writeLE32(newStylesStart)
        offsets.forEach { newPool.writeLE32(it) }
        if (parsed.styleCount > 0) {
            val oldStyleOffsetTableStart = parsed.poolStart + 28 + parsed.stringCount * 4
            newPool.write(bytes, oldStyleOffsetTableStart, parsed.styleCount * 4)
        }
        newPool.write(newStrData)
        if (oldStyleData.isNotEmpty()) newPool.write(oldStyleData)

        val out = ByteArrayOutputStream(bytes.size + (newPoolSize - parsed.poolSize))
        out.write(bytes, 0, parsed.poolStart)
        out.write(newPool.toByteArray())
        out.write(bytes, parsed.poolStart + parsed.poolSize, bytes.size - parsed.poolStart - parsed.poolSize)
        val result = out.toByteArray()
        writeLE32(result, 4, result.size)
        return AppendPoolResult(result)
    }

    private fun readDeclaredPermissions(bytes: ByteArray, strings: List<String>, usesPermissionNameIndex: Int, attributeNameIndex: Int): Set<String> {
        val result = linkedSetOf<String>()
        forEachStartElement(bytes) { offset, chunkSize ->
            val elementNameIndex = readLE32(bytes, offset + 20)
            if (elementNameIndex != usesPermissionNameIndex) return@forEachStartElement
            readAttributes(bytes, offset, chunkSize).forEach { attr ->
                if (attr.nameIndex == attributeNameIndex) {
                    strings.getOrNull(attr.valueIndex)?.takeIf { it.startsWith("android.permission.") }?.let(result::add)
                }
            }
        }
        return result
    }

    private fun findStartElementOffset(bytes: ByteArray, strings: List<String>, elementNameIndex: Int): Int? {
        var result: Int? = null
        forEachStartElement(bytes) { offset, _ ->
            if (readLE32(bytes, offset + 20) == elementNameIndex && strings.getOrNull(elementNameIndex) != null && result == null) {
                result = offset
            }
        }
        return result
    }

    private fun findUsesPermissionTemplate(
        bytes: ByteArray,
        strings: List<String>,
        usesPermissionNameIndex: Int,
        attributeNameIndex: Int
    ): UsesPermissionTemplate? {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 8
        while (pos + 8 <= bytes.size) {
            val chunkType = buf.getInt(pos)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > bytes.size) return null
            if (chunkType == START_ELEMENT_MAGIC && readLE32(bytes, pos + 20) == usesPermissionNameIndex) {
                val attr = readAttributes(bytes, pos, chunkSize).firstOrNull { it.nameIndex == attributeNameIndex }
                val nextOffset = pos + chunkSize
                if (attr != null && nextOffset + 8 <= bytes.size && readLE32(bytes, nextOffset) == END_ELEMENT_MAGIC) {
                    val endSize = readLE32(bytes, nextOffset + 4)
                    if (endSize > 0 && nextOffset + endSize <= bytes.size && strings.getOrNull(usesPermissionNameIndex) != null) {
                        return UsesPermissionTemplate(
                            startChunk = bytes.copyOfRange(pos, pos + chunkSize),
                            endChunk = bytes.copyOfRange(nextOffset, nextOffset + endSize),
                            attrOffsetInStart = attr.offset - pos
                        )
                    }
                }
            }
            pos += chunkSize
        }
        return null
    }

    private data class AxmlAttribute(val offset: Int, val nameIndex: Int, val valueIndex: Int, val nsIndex: Int = 0)

    private fun readAttributes(bytes: ByteArray, elementOffset: Int, chunkSize: Int): List<AxmlAttribute> {
        if (elementOffset + 36 > bytes.size) return emptyList()
        val attrStart = readLE16(bytes, elementOffset + 24)
        val attrSize = readLE16(bytes, elementOffset + 26)
        val attrCount = readLE16(bytes, elementOffset + 28)
        if (attrStart <= 0 || attrSize < 20 || attrCount <= 0) return emptyList()
        val attrsOffset = elementOffset + 16 + attrStart
        val attrsEnd = elementOffset + chunkSize
        return buildList {
            repeat(attrCount) { index ->
                val attrOffset = attrsOffset + index * attrSize
                if (attrOffset + 20 <= attrsEnd && attrOffset + 20 <= bytes.size) {
                    add(
                        AxmlAttribute(
                            offset = attrOffset,
                            nameIndex = readLE32(bytes, attrOffset + 4),
                            valueIndex = readLE32(bytes, attrOffset + 16),
                            nsIndex = readLE32(bytes, attrOffset)
                        )
                    )
                }
            }
        }
    }

    private inline fun forEachStartElement(bytes: ByteArray, block: (offset: Int, chunkSize: Int) -> Unit) {
        if (bytes.size < 8) return
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 8
        while (pos + 8 <= bytes.size) {
            val chunkType = buf.getInt(pos)
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > bytes.size) return
            if (chunkType == START_ELEMENT_MAGIC) block(pos, chunkSize)
            pos += chunkSize
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // AXML 字符串读写
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 从 AXML 字符串数据区读取一条字符串。
     *
     * UTF-16LE 格式：
     *   [uint16 charCount] [uint16×charCount 字符] [uint16 0x0000]
     *
     * UTF-8 格式：
     *   [1~2字节 utf16CharLen（可变长编码）]
     *   [1~2字节 utf8ByteLen（可变长编码）]
     *   [utf8Bytes]
     *   [0x00]
     */
    private fun readAString(data: ByteArray, offset: Int, isUtf8: Boolean): String {
        if (offset < 0 || offset >= data.size) return ""
        return try {
            if (isUtf8) {
                var pos = offset
                // 跳过 UTF-16 字符数字段（AXML 特有的双重长度编码）
                val c0 = data[pos++].toInt() and 0xFF
                if (c0 and 0x80 != 0) pos++ // 高位为 1 → 双字节编码

                // 读取 UTF-8 字节数
                val b0 = data[pos++].toInt() and 0xFF
                val byteLen = if (b0 and 0x80 != 0) {
                    ((b0 and 0x7F) shl 8) or (data[pos++].toInt() and 0xFF)
                } else b0

                if (byteLen <= 0 || pos + byteLen > data.size) ""
                else String(data, pos, byteLen, Charsets.UTF_8)
            } else {
                // UTF-16LE：前 2 字节为 little-endian 字符数
                if (offset + 2 > data.size) return ""
                val charCount = (data[offset].toInt() and 0xFF) or
                                ((data[offset + 1].toInt() and 0xFF) shl 8)
                if (charCount <= 0) ""
                else {
                    val byteStart = offset + 2
                    val byteLen   = charCount * 2
                    if (byteStart + byteLen > data.size) ""
                    else String(data, byteStart, byteLen, Charsets.UTF_16LE)
                }
            }
        } catch (e: Exception) {
            "" // 读取失败时返回空字符串，不中断整体替换流程
        }
    }

    /**
     * 将一个字符串以 AXML 格式写入 ByteArrayOutputStream。
     *
     * UTF-8 编码：[utf16CharLen(varlen)][utf8ByteLen(varlen)][utf8Bytes][0x00]
     * UTF-16LE 编码：[uint16 charCount][uint16[] chars][uint16 0x0000]
     */
    private fun writeAString(out: ByteArrayOutputStream, str: String, isUtf8: Boolean) {
        if (isUtf8) {
            val utf8Bytes = str.toByteArray(Charsets.UTF_8)
            writeVarLen(out, str.length)       // UTF-16 字符数（可变长）
            writeVarLen(out, utf8Bytes.size)   // UTF-8 字节数（可变长）
            if (utf8Bytes.isNotEmpty()) out.write(utf8Bytes)
            out.write(0)                       // null 终结符
        } else {
            val utf16Bytes = str.toByteArray(Charsets.UTF_16LE)
            // 字符数（little-endian uint16）
            out.write(str.length and 0xFF)
            out.write((str.length shr 8) and 0xFF)
            if (utf16Bytes.isNotEmpty()) out.write(utf16Bytes)
            out.write(0); out.write(0)         // null 终结符（UTF-16LE 双字节）
        }
    }

    /**
     * AXML 可变长度整数写入：
     *   < 0x80 → 1 字节；
     *   >= 0x80 → 2 字节，高字节置 0x80 标志位。
     */
    private fun writeVarLen(out: ByteArrayOutputStream, value: Int) {
        if (value > 0x7F) {
            out.write(0x80 or ((value shr 8) and 0x7F))
            out.write(value and 0xFF)
        } else {
            out.write(value and 0xFF)
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 字节工具
    // ══════════════════════════════════════════════════════════════════════════

    /** 以 little-endian 格式写入一个 32 位整数 */
    private fun ByteArrayOutputStream.writeLE32(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun readLE16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readLE32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun writeLE16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun writeLE32(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value shr 8) and 0xFF).toByte()
        bytes[offset + 2] = ((value shr 16) and 0xFF).toByte()
        bytes[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }
}
