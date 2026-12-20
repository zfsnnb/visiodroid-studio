package com.zfsn.visiodroidstudio.mcp

import java.io.File
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.FileSystems
import java.nio.file.LinkOption
import java.nio.file.StandardOpenOption
import java.nio.file.StandardCopyOption
import java.nio.file.SecureDirectoryStream
import java.nio.file.attribute.BasicFileAttributes
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.PriorityQueue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

data class McpFileEntry(
    val path: String,
    val size: Long,
    val modifiedAtEpochMillis: Long
)

data class McpFileList(val entries: List<McpFileEntry>, val truncated: Boolean)

data class McpFileRead(
    val path: String,
    val content: String,
    val version: String,
    val size: Long,
    val truncated: Boolean
)

data class McpFileWrite(val path: String, val version: String)

data class McpTextReplace(val path: String, val version: String, val replacements: Int)

data class McpPathDelete(val path: String, val type: String, val deletedEntries: Int)

data class McpPathInfo(
    val path: String,
    val type: String,
    val size: Long,
    val modifiedAtEpochMillis: Long
)

data class McpProjectDiagnostic(val code: String, val message: String, val path: String?)

data class McpSearchMatch(val path: String, val line: Int, val preview: String)

data class McpSearchResult(val matches: List<McpSearchMatch>, val truncated: Boolean)

data class McpPathSearchResult(val matches: List<String>, val truncated: Boolean)

data class McpFilesReadItem(
    val path: String,
    val success: Boolean,
    val content: String? = null,
    val version: String? = null,
    val size: Long? = null,
    val truncated: Boolean? = null,
    val error: String? = null
)

data class McpFilesRead(
    val files: List<McpFilesReadItem>,
    val totalBytes: Long,
    val truncated: Boolean,
    val budgetBytes: Long,
    val remainingBytes: Long
)

data class McpFileHash(val path: String, val algorithm: String, val hash: String, val size: Long)

data class McpTextStats(val path: String, val lines: Int, val words: Int, val characters: Int, val bytes: Long)

data class McpDirectoryTree(val tree: String, val truncated: Boolean)

data class McpProjectConfigSummary(
    val projectName: String?,
    val projectType: String,
    val configFiles: List<String>,
    val entryPoints: List<String>
)

data class McpBatchPatchItem(
    val path: String,
    val context: String,
    val replacement: String,
    val expectedVersion: String
)

data class McpBatchPatchResult(val files: List<McpTextReplace>)

data class McpHeadTailRead(
    val path: String,
    val version: String,
    val lines: List<String>,
    val totalLines: Int,
    val truncated: Boolean
)

data class McpFileComparison(
    val leftPath: String,
    val rightPath: String,
    val different: Boolean,
    val leftVersion: String,
    val rightVersion: String,
    val firstDifferentLine: Int?
)

data class McpFileRangeRequest(val path: String, val startLine: Int, val endLine: Int)

data class McpFileRangeResult(
    val path: String,
    val success: Boolean,
    val content: String? = null,
    val version: String? = null,
    val error: String? = null
)

data class McpBatchRangeRead(val ranges: List<McpFileRangeResult>, val totalBytes: Long, val budgetBytes: Long)

data class McpJsonRead(val path: String, val value: JsonElement, val version: String)

data class McpProjectDependencySummary(val files: List<String>, val dependencies: List<String>, val truncated: Boolean)

open class McpWorkspaceException(val code: String, message: String) : IllegalArgumentException(message) {
    constructor(message: String) : this("invalid_request", message)
}

class McpConflictException(message: String) : McpWorkspaceException("version_conflict", message)

internal fun interface McpFileMoveStrategy {
    fun move(source: Path, target: Path, replaceExisting: Boolean)
}

internal enum class McpWorkspaceOperationStage {
    BEFORE_WRITE_MOVE,
    BEFORE_COPY_MOVE,
    BEFORE_PATH_MOVE,
    BEFORE_BATCH_PREPARE,
    BEFORE_BATCH_COMMIT,
    BEFORE_READ_OPEN,
    AFTER_READ,
    AFTER_MOVE,
    BEFORE_DIRECTORY_CREATE,
    BEFORE_DELETE
}

internal fun interface McpWorkspaceOperationHook {
    fun invoke(stage: McpWorkspaceOperationStage, relativePath: String)
}

internal fun interface McpFileIdentityKeyProvider {
    fun key(path: Path, attributes: BasicFileAttributes): String?
}

class McpProjectWorkspace internal constructor(
    projectDirectory: File,
    private val maxFileBytes: Long = 1024L * 1024L,
    private val maxScanEntries: Int = 2_000,
    private val maxSearchMatches: Int = 200,
    private val maxScanBytes: Long = 16L * 1024L * 1024L,
    private val moveStrategy: McpFileMoveStrategy = McpFileMoveStrategy { source, target, replaceExisting ->
        val options = if (replaceExisting) {
            arrayOf(StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } else {
            arrayOf(StandardCopyOption.ATOMIC_MOVE)
        }
        Files.move(source, target, *options)
    },
    private val operationHook: McpWorkspaceOperationHook = McpWorkspaceOperationHook { _, _ -> },
    private val identityKeyProvider: McpFileIdentityKeyProvider = McpFileIdentityKeyProvider { _, attributes ->
        attributes.fileKey()?.toString()
    }
) {
    val root: File = projectDirectory.also(::rejectWorkspaceRootSymbolicLinks).canonicalFile.also {
        if (!it.isDirectory) throw McpWorkspaceException("授权项目目录不存在")
    }
    private val rootIdentity = captureIdentity(root.toPath())

    fun listFiles(
        relativeDirectory: String = "",
        maxDepth: Int = Int.MAX_VALUE,
        maxResults: Int = maxScanEntries
    ): McpFileList {
        if (maxDepth < 0) throw McpWorkspaceException("目录深度不能小于 0")
        if (maxResults !in 1..maxScanEntries) throw McpWorkspaceException("文件数量上限必须为 1 到 $maxScanEntries")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("目标路径不是目录")
        val entries = mutableListOf<McpFileEntry>()
        val truncated = walkFiles(directory, maxDepth) { file ->
            if (entries.size >= maxResults) return@walkFiles false
            entries += McpFileEntry(relative(file), file.length(), file.lastModified())
            true
        }
        return McpFileList(entries.sortedBy(McpFileEntry::path), truncated)
    }

    fun readFile(relativePath: String, startLine: Int? = null, endLine: Int? = null): McpFileRead {
        if (startLine != null && startLine < 1) throw McpWorkspaceException("起始行必须大于 0")
        if (endLine != null && endLine < (startLine ?: 1)) throw McpWorkspaceException("结束行不能小于起始行")
        val file = resolve(relativePath, requireExisting = true)
        val bytes = readTextBytes(file)
        val fullContent = bytes.toString(StandardCharsets.UTF_8)
        val content = if (startLine == null && endLine == null) {
            fullContent
        } else {
            fullContent.lineSequence()
                .drop((startLine ?: 1) - 1)
                .take((endLine ?: Int.MAX_VALUE) - (startLine ?: 1) + 1)
                .joinToString("\n")
        }
        return McpFileRead(
            path = relative(file),
            content = content,
            version = sha256(bytes),
            size = bytes.size.toLong(),
            truncated = content != fullContent
        )
    }

    fun fileInfo(relativePath: String): McpPathInfo {
        val file = resolve(relativePath, requireExisting = true)
        return McpPathInfo(
            path = relative(file),
            type = if (file.isDirectory) "directory" else "file",
            size = if (file.isFile) file.length() else 0,
            modifiedAtEpochMillis = file.lastModified()
        )
    }

    fun listDirectory(relativeDirectory: String = "", maxResults: Int = maxScanEntries): McpFileList {
        if (maxResults !in 1..maxScanEntries) throw McpWorkspaceException("条目数量上限必须为 1 到 $maxScanEntries")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("目标路径不是目录")
        val visible = PriorityQueue<File>(maxResults, compareByDescending { it.name })
        var scanned = 0
        var eligible = 0
        Files.newDirectoryStream(directory.toPath()).use { entries ->
            val iterator = entries.iterator()
            while (iterator.hasNext() && scanned < maxScanEntries + 1) {
                val path = iterator.next()
                scanned++
                val file = path.toFile()
                if (isExcludedSegment(file.name) || Files.isSymbolicLink(path)) continue
                val canonical = runCatching { file.canonicalFile }.getOrNull() ?: continue
                if (canonical != root && !canonical.path.startsWith(root.path + File.separator)) continue
                eligible++
                visible += canonical
                if (visible.size > maxResults) visible.poll()
            }
        }
        val results = visible.sortedBy { it.name }
        return McpFileList(
            results.map { McpFileEntry(relative(it), if (it.isFile) it.length() else 0, it.lastModified()) },
            scanned > maxScanEntries || eligible > maxResults
        )
    }

    fun searchPaths(pattern: String, relativeDirectory: String = "", maxResults: Int = maxSearchMatches): McpPathSearchResult {
        if (pattern.isBlank() || pattern.length > 256) throw McpWorkspaceException("路径模式长度必须为 1 到 256 个字符")
        if (maxResults !in 1..maxSearchMatches) throw McpWorkspaceException("搜索结果上限必须为 1 到 $maxSearchMatches")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("搜索路径不是目录")
        val matcher = runCatching { FileSystems.getDefault().getPathMatcher("glob:$pattern") }
            .getOrElse { throw McpWorkspaceException("glob 格式无效") }
        val matches = mutableListOf<String>()
        val truncated = walkFiles(directory) { file ->
            val relative = relative(file)
            if (matcher.matches(File(relative).toPath()) || matcher.matches(file.toPath().fileName)) {
                if (matches.size >= maxResults) return@walkFiles false
                matches += relative
            }
            true
        }
        return McpPathSearchResult(matches.sorted(), truncated)
    }

    fun readFiles(relativePaths: List<String>): McpFilesRead {
        if (relativePaths.isEmpty() || relativePaths.size > MAX_READ_FILES) {
            throw McpWorkspaceException("读取路径数量必须为 1 到 $MAX_READ_FILES")
        }
        var totalBytes = 0L
        var budgetExceeded = false
        val files = relativePaths.map { path ->
            if (budgetExceeded) {
                return@map McpFilesReadItem(path, success = false, error = "批量读取字节预算已耗尽")
            }
            try {
                val file = resolve(path, requireExisting = true)
                val remaining = MAX_MULTI_READ_BYTES - totalBytes
                val limitedByBudget = remaining < maxFileBytes
                val bytes = readTextBytes(
                    file,
                    minOf(maxFileBytes, remaining),
                    if (limitedByBudget) "批量读取总量超过 2 MiB 字节预算" else "文件超过 1 MiB 限制"
                )
                totalBytes += bytes.size
                McpFilesReadItem(
                    path = relative(file),
                    success = true,
                    content = bytes.toString(StandardCharsets.UTF_8),
                    version = sha256(bytes),
                    size = bytes.size.toLong(),
                    truncated = false
                )
            } catch (error: McpWorkspaceException) {
                if (error.isPathIntegrityFailure()) throw error
                if (error.message?.contains("批量读取总量") == true) budgetExceeded = true
                McpFilesReadItem(path, success = false, error = error.message ?: "读取失败")
            }
        }
        return McpFilesRead(
            files = files,
            totalBytes = totalBytes,
            truncated = budgetExceeded,
            budgetBytes = MAX_MULTI_READ_BYTES,
            remainingBytes = MAX_MULTI_READ_BYTES - totalBytes
        )
    }

    fun fileHash(relativePath: String): McpFileHash {
        val file = resolve(relativePath, requireExisting = true)
        if (!file.isFile) throw McpWorkspaceException("目标路径不是普通文件")
        val bytes = readBytes(file, MAX_HASH_BYTES, "file_too_large", "文件超过 16 MiB 哈希限制")
        return McpFileHash(relative(file), "SHA-256", sha256(bytes), bytes.size.toLong())
    }

    fun textStats(relativePath: String): McpTextStats {
        val read = readFile(relativePath)
        val lines = if (read.content.isEmpty()) 0 else read.content.lineSequence().count()
        val words = WORD_PATTERN.findAll(read.content).count()
        return McpTextStats(read.path, lines, words, read.content.length, read.size)
    }

    fun directoryTree(relativeDirectory: String = "", maxDepth: Int = 4, maxResults: Int = maxScanEntries): McpDirectoryTree {
        if (maxDepth !in 0..32) throw McpWorkspaceException("目录深度必须为 0 到 32")
        if (maxResults !in 1..maxScanEntries) throw McpWorkspaceException("目录树条目上限必须为 1 到 $maxScanEntries")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("目标路径不是目录")
        val lines = mutableListOf<String>()
        val truncated = walkEntries(directory, maxDepth) { entry, depth ->
            if (lines.size >= maxResults) return@walkEntries false
            lines += "  ".repeat(depth) + entry.name + if (entry.isDirectory) "/" else ""
            true
        }
        return McpDirectoryTree(lines.joinToString("\n"), truncated)
    }

    fun projectConfigSummary(): McpProjectConfigSummary {
        val candidates = listOf("settings.gradle.kts", "settings.gradle", "build.gradle.kts", "build.gradle", "pom.xml", "package.json")
        val configs = candidates.filter { safeExistingCandidate(it)?.isFile == true }
        val settings = configs.firstOrNull { it.startsWith("settings.gradle") }?.let { readFile(it).content }
        val projectName = settings?.let { ROOT_PROJECT_NAME.find(it)?.groupValues?.get(1) }
        val entryCandidates = listOf("app/src/main/AndroidManifest.xml", "src/main/AndroidManifest.xml", "src/main.kt", "src/main/java", "src/main/kotlin", "src/main.ts", "src/index.ts", "index.html")
        val entryPoints = entryCandidates.filter { safeExistingCandidate(it)?.exists() == true }
        val projectType = when {
            configs.any { it.startsWith("settings.gradle") || it.startsWith("build.gradle") } &&
                entryPoints.any { it.endsWith("AndroidManifest.xml") } -> "gradle-android"
            configs.any { it.startsWith("settings.gradle") || it.startsWith("build.gradle") } -> "gradle"
            "pom.xml" in configs -> "maven"
            "package.json" in configs -> "node"
            else -> "unknown"
        }
        return McpProjectConfigSummary(projectName, projectType, configs, entryPoints)
    }

    fun searchText(
        query: String,
        relativeDirectory: String = "",
        glob: String? = null,
        maxResults: Int = maxSearchMatches
    ): McpSearchResult {
        val needle = query.trim()
        if (needle.isEmpty() || needle.length > 256) throw McpWorkspaceException("搜索文本长度必须为 1 到 256 个字符")
        if (maxResults !in 1..maxSearchMatches) throw McpWorkspaceException("搜索结果上限必须为 1 到 $maxSearchMatches")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("搜索路径不是目录")
        val pathMatcher = glob?.takeIf(String::isNotBlank)?.let { pattern ->
            runCatching { FileSystems.getDefault().getPathMatcher("glob:$pattern") }
                .getOrElse { throw McpWorkspaceException("glob 格式无效") }
        }
        val matches = mutableListOf<McpSearchMatch>()
        var scannedBytes = 0L
        val truncated = walkFiles(directory) { file ->
            if (pathMatcher != null && !pathMatcher.matches(file.toPath().fileName)) return@walkFiles true
            if (scannedBytes + file.length() > maxScanBytes) return@walkFiles false
            scannedBytes += file.length()
            val bytes = try {
                readTextBytes(file)
            } catch (error: McpWorkspaceException) {
                if (error.isPathIntegrityFailure()) throw error
                return@walkFiles true
            }
            bytes.toString(StandardCharsets.UTF_8).lineSequence().forEachIndexed { index, line ->
                if (line.contains(needle, ignoreCase = true)) {
                    if (matches.size >= maxResults) return@walkFiles false
                    matches += McpSearchMatch(relative(file), index + 1, line.take(300))
                }
            }
            true
        }
        return McpSearchResult(matches, truncated)
    }

    @Synchronized
    fun writeFile(relativePath: String, content: String, expectedVersion: String?): McpFileWrite {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > maxFileBytes) throw McpWorkspaceException("file_too_large", "文件超过大小限制")
        var file = resolve(relativePath, requireExisting = false)
        if (file.exists()) {
            val currentVersion = sha256(readTextBytes(file))
            if (expectedVersion == null || expectedVersion != currentVersion) {
                throw McpConflictException("文件已变化，请重新读取后再写入")
            }
        } else if (expectedVersion != null) {
            throw McpConflictException("新文件不能携带旧版本")
        }
        ensureParentDirectories(relativePath)
        file = resolve(relativePath, requireExisting = false)
        val parent = file.parentFile ?: throw McpWorkspaceException("目标文件没有父目录")
        val snapshot = snapshot(relativePath, requireExisting = file.exists())
        val temporary = File.createTempFile(".vds-mcp-", ".tmp", parent)
        var temporaryIdentity = captureIdentity(temporary.toPath())
        try {
            temporary.writeBytes(bytes)
            temporaryIdentity = captureIdentity(temporary.toPath())
            operationHook.invoke(McpWorkspaceOperationStage.BEFORE_WRITE_MOVE, relativePath)
            validate(snapshot)
            val movedIdentity = captureMoveIdentity(temporary.toPath())
            moveStrategy.move(temporary.toPath(), file.toPath(), true)
            operationHook.invoke(McpWorkspaceOperationStage.AFTER_MOVE, relativePath)
            validateAfterMove(snapshot.relativePath, snapshot, movedIdentity)
        } finally {
            deleteCreatedFile(temporary.toPath(), temporaryIdentity)
        }
        return McpFileWrite(relative(file), sha256(bytes))
    }

    @Synchronized
    fun replaceText(
        relativePath: String,
        oldText: String,
        newText: String,
        expectedVersion: String
    ): McpTextReplace {
        if (oldText.isEmpty()) throw McpWorkspaceException("待替换文本不能为空")
        val current = readFile(relativePath)
        if (current.version != expectedVersion) throw McpConflictException("文件已变化，请重新读取后再替换")
        val replacements = current.content.windowed(oldText.length, partialWindows = true).count { it == oldText }
        if (replacements == 0) throw McpWorkspaceException("文件中未找到待替换文本")
        val result = writeFile(relativePath, current.content.replace(oldText, newText), expectedVersion)
        return McpTextReplace(result.path, result.version, replacements)
    }

    @Synchronized
    fun deletePath(path: String, recursive: Boolean, expectedVersion: String?): McpPathDelete {
        val target = resolve(path, requireExisting = true)
        if (target == root) throw McpWorkspaceException("project_root", "不能删除授权项目根目录")
        if (target.isFile) {
            val currentVersion = fileHash(path).hash
            if (expectedVersion == null || expectedVersion != currentVersion) {
                throw McpConflictException("文件已变化，请重新读取后再删除")
            }
            val snapshot = snapshot(relative(target), requireExisting = true)
            operationHook.invoke(McpWorkspaceOperationStage.BEFORE_DELETE, snapshot.relativePath)
            secureDelete(snapshot)
            return McpPathDelete(relative(target), "file", 1)
        }
        if (!target.isDirectory) throw McpWorkspaceException("unsupported_type", "只支持删除普通文件或目录")
        if (!recursive && target.listFiles()?.isNotEmpty() == true) {
            throw McpWorkspaceException("directory_not_empty", "目录非空，请显式启用递归删除")
        }
        val entries = mutableListOf<PathSnapshot>()
        fun collect(directory: Path) {
            Files.newDirectoryStream(directory).use { children ->
                for (entry in children) {
                    rejectSymbolicLinks(entry.toFile())
                    if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                        if (recursive) collect(entry)
                    }
                    entries.add(snapshot(relative(entry.toFile()), requireExisting = true))
                }
            }
        }
        collect(target.toPath())
        entries.add(snapshot(relative(target), requireExisting = true))
        entries.sortWith(compareByDescending { it.file.toPath().nameCount })
        if (entries.size > MAX_DELETE_ENTRIES) throw McpWorkspaceException("scan_budget_exceeded", "删除条目超过预算")
        entries.forEach { entry ->
            val file = entry.file
            if (file != target && isExcludedSegment(file.name)) throw McpWorkspaceException("excluded_path", "该路径不允许通过 MCP 访问")
            rejectSymbolicLinks(file)
            if (!recursive && file != target) throw McpWorkspaceException("directory_not_empty", "目录非空，请显式启用递归删除")
        }
        entries.forEach { entry ->
            operationHook.invoke(McpWorkspaceOperationStage.BEFORE_DELETE, entry.relativePath)
            secureDelete(entry)
        }
        return McpPathDelete(relative(target), "directory", entries.size)
    }

    fun applyPatch(
        relativePath: String,
        context: String,
        replacement: String,
        expectedVersion: String
    ): McpTextReplace = replaceText(relativePath, context, replacement, expectedVersion)

    @Synchronized
    fun copyFile(sourcePath: String, destinationPath: String): String {
        val source = resolve(sourcePath, requireExisting = true)
        if (!source.isFile) throw McpWorkspaceException("复制源必须是普通文件")
        var destination = resolve(destinationPath, requireExisting = false)
        if (destination.exists()) throw McpWorkspaceException("复制目标已存在")
        ensureParentDirectories(destinationPath)
        destination = resolve(destinationPath, requireExisting = false)
        val parent = destination.parentFile ?: throw McpWorkspaceException("目标文件没有父目录")
        val sourceSnapshot = snapshot(sourcePath, requireExisting = true)
        val destinationSnapshot = snapshot(destinationPath, requireExisting = false)
        val temporary = File.createTempFile(".vds-mcp-copy-", ".tmp", parent)
        var temporaryIdentity = captureIdentity(temporary.toPath())
        try {
            val copied = readBytes(sourceSnapshot, maxScanBytes, "scan_budget_exceeded", "复制文件超过扫描预算")
            temporary.writeBytes(copied)
            temporaryIdentity = captureIdentity(temporary.toPath())
            operationHook.invoke(McpWorkspaceOperationStage.BEFORE_COPY_MOVE, destinationPath)
            validate(sourceSnapshot)
            validate(destinationSnapshot)
            val movedIdentity = captureMoveIdentity(temporary.toPath())
            moveStrategy.move(temporary.toPath(), destination.toPath(), false)
            operationHook.invoke(McpWorkspaceOperationStage.AFTER_MOVE, destinationPath)
            validateAfterMove(destinationPath, destinationSnapshot, movedIdentity)
        } finally {
            deleteCreatedFile(temporary.toPath(), temporaryIdentity)
        }
        return relative(destination)
    }

    @Synchronized
    fun batchPatch(items: List<McpBatchPatchItem>): McpBatchPatchResult {
        if (items.isEmpty() || items.size > MAX_BATCH_PATCHES) {
            throw McpWorkspaceException("补丁数量必须为 1 到 $MAX_BATCH_PATCHES")
        }
        val canonicalPaths = items.map { resolve(it.path, requireExisting = true).path }
        if (canonicalPaths.toSet().size != canonicalPaths.size) {
            throw McpWorkspaceException("同一文件在批量补丁中只能出现一次")
        }
        val prepared = items.map { item ->
            if (item.context.isEmpty()) throw McpWorkspaceException("补丁上下文不能为空")
            val current = readFile(item.path)
            if (current.version != item.expectedVersion) throw McpConflictException("${item.path} 已变化，请重新读取")
            val occurrences = current.content.windowed(item.context.length, partialWindows = true).count { it == item.context }
            if (occurrences == 0) throw McpWorkspaceException("${item.path} 未找到补丁上下文")
            val updated = current.content.replace(item.context, item.replacement)
            if (updated.toByteArray(StandardCharsets.UTF_8).size > maxFileBytes) {
                throw McpWorkspaceException("${item.path} 补丁结果超过 1 MiB 限制")
            }
            PreparedBatchPatch(
                item = item,
                file = resolve(item.path, requireExisting = true),
                snapshot = snapshot(item.path, requireExisting = true),
                original = current.content.toByteArray(StandardCharsets.UTF_8),
                updated = updated.toByteArray(StandardCharsets.UTF_8),
                occurrences = occurrences
            )
        }
        val committed = mutableListOf<PreparedBatchPatch>()
        try {
            prepared.forEach { patch ->
                operationHook.invoke(McpWorkspaceOperationStage.BEFORE_BATCH_PREPARE, patch.item.path)
                val parent = requireNotNull(patch.file.parentFile)
                patch.temporary = createTrackedTempFile(".vds-mcp-batch-", parent).also {
                    it.file.writeBytes(patch.updated)
                    it.identity = captureIdentity(it.file.toPath())
                }
                patch.backup = createTrackedTempFile(".vds-mcp-backup-", parent).also {
                    it.file.writeBytes(patch.original)
                    it.identity = captureIdentity(it.file.toPath())
                }
            }
            prepared.forEach { patch ->
                operationHook.invoke(McpWorkspaceOperationStage.BEFORE_BATCH_COMMIT, patch.item.path)
                validate(patch.snapshot)
                val current = readFile(patch.item.path)
                if (current.version != patch.item.expectedVersion) {
                    throw McpConflictException("文件已变化，请重新读取")
                }
                validate(patch.snapshot)
                val movedIdentity = captureMoveIdentity(requireNotNull(patch.temporary).file.toPath())
                moveStrategy.move(requireNotNull(patch.temporary).file.toPath(), patch.file.toPath(), true)
                patch.committedIdentity = movedIdentity
                committed += patch
                operationHook.invoke(McpWorkspaceOperationStage.AFTER_MOVE, patch.item.path)
                validateAfterMove(patch.item.path, patch.snapshot, movedIdentity)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val restoreFailures = committed.asReversed().mapNotNull { patch ->
                val restored = (1..2).any {
                    runCatching {
                        val backup = requireNotNull(patch.backup)
                        if (!backup.file.exists()) throw McpWorkspaceException("批量补丁备份不存在")
                        val rollbackSnapshot = snapshot(patch.item.path, requireExisting = true)
                        validate(rollbackSnapshot)
                        if (!sameMoveIdentity(requireNotNull(patch.committedIdentity), captureMoveIdentity(rollbackSnapshot.file.toPath()))) {
                            pathChanged()
                        }
                        val movedIdentity = captureMoveIdentity(backup.file.toPath())
                        moveStrategy.move(backup.file.toPath(), rollbackSnapshot.file.toPath(), true)
                        validateAfterMove(patch.item.path, rollbackSnapshot, movedIdentity)
                    }.isSuccess
                }
                patch.item.path.takeUnless { restored }
            }
            if (restoreFailures.isNotEmpty()) {
                throw McpWorkspaceException(
                    "batch_patch_rollback_failed",
                    "批量补丁恢复失败：${restoreFailures.sorted().joinToString()}"
                )
            }
            if (error is McpWorkspaceException && error.code in setOf("symbolic_link", "path_changed")) {
                throw McpWorkspaceException("batch_patch_failed", "批量补丁提交失败，原文件已恢复")
            }
            throw McpWorkspaceException("batch_patch_failed", "批量补丁提交失败，原文件已恢复")
        } finally {
            prepared.forEach { patch ->
                patch.temporary?.let { deleteCreatedFile(it.file.toPath(), it.identity) }
                patch.backup?.let { deleteCreatedFile(it.file.toPath(), it.identity) }
            }
        }
        return McpBatchPatchResult(prepared.map { patch ->
            McpTextReplace(relative(patch.file), sha256(patch.updated), patch.occurrences)
        })
    }

    @Synchronized
    fun createDirectories(relativePaths: List<String>): List<String> {
        if (relativePaths.isEmpty() || relativePaths.size > MAX_CREATE_DIRECTORIES) {
            throw McpWorkspaceException("目录数量必须为 1 到 $MAX_CREATE_DIRECTORIES")
        }
        return relativePaths.map(::createDirectory)
    }

    @Synchronized
    fun writeTemplate(relativePath: String, template: String, variables: Map<String, String>): McpFileWrite {
        val target = resolve(relativePath, requireExisting = false)
        if (target.exists()) throw McpWorkspaceException("模板目标已存在")
        variables.keys.forEach { if (!VARIABLE_NAME.matches(it)) throw McpWorkspaceException("模板变量名无效：$it") }
        TEMPLATE_PLACEHOLDER.findAll(template).forEach {
            if (!VARIABLE_NAME.matches(it.groupValues[1])) throw McpWorkspaceException("模板变量名无效：${it.groupValues[1]}")
        }
        val withoutPlaceholders = TEMPLATE_PLACEHOLDER.replace(template, "")
        if (withoutPlaceholders.contains("{{") || withoutPlaceholders.contains("}}")) {
            throw McpWorkspaceException("模板占位符格式无效")
        }
        val requested = TEMPLATE_VARIABLE.findAll(template).map { it.groupValues[1] }.toSet()
        val missing = requested - variables.keys
        if (missing.isNotEmpty()) throw McpWorkspaceException("缺少模板变量：${missing.sorted().joinToString()}")
        val rendered = TEMPLATE_VARIABLE.replace(template) { variables.getValue(it.groupValues[1]) }
        if (rendered.toByteArray(StandardCharsets.UTF_8).size > maxFileBytes) throw McpWorkspaceException("模板输出超过 1 MiB 限制")
        return writeFile(relativePath, rendered, null)
    }

    fun readFileHeadTail(relativePath: String, headLines: Int, tailLines: Int): McpHeadTailRead {
        if (headLines !in 1..MAX_HEAD_TAIL_LINES || tailLines !in 1..MAX_HEAD_TAIL_LINES) {
            throw McpWorkspaceException("头尾行数必须为 1 到 $MAX_HEAD_TAIL_LINES")
        }
        val read = readFile(relativePath)
        val lines = if (read.content.isEmpty()) emptyList() else read.content.lines()
        val selected = if (lines.size <= headLines + tailLines) lines else lines.take(headLines) + lines.takeLast(tailLines)
        return McpHeadTailRead(read.path, read.version, selected, lines.size, selected.size < lines.size)
    }

    fun readFileRange(relativePath: String, startLine: Int, endLine: Int): McpFileRead {
        if (endLine - startLine + 1 > MAX_RANGE_LINES) throw McpWorkspaceException("单次读取行数不能超过 $MAX_RANGE_LINES")
        return readFile(relativePath, startLine, endLine)
    }

    fun compareFiles(leftPath: String, rightPath: String): McpFileComparison {
        val left = readFile(leftPath)
        val right = readFile(rightPath)
        val leftLines = left.content.lines()
        val rightLines = right.content.lines()
        val firstDifferent = (0 until maxOf(leftLines.size, rightLines.size))
            .firstOrNull { leftLines.getOrNull(it) != rightLines.getOrNull(it) }
            ?.plus(1)
        return McpFileComparison(
            left.path,
            right.path,
            left.version != right.version,
            left.version,
            right.version,
            firstDifferent
        )
    }

    fun listRecentFiles(
        relativeDirectory: String = "",
        sinceEpochMillis: Long,
        maxResults: Int = maxSearchMatches
    ): McpFileList {
        if (sinceEpochMillis < 0) throw McpWorkspaceException("时间戳不能小于 0")
        if (maxResults !in 1..maxSearchMatches) throw McpWorkspaceException("文件数量上限必须为 1 到 $maxSearchMatches")
        val directory = resolve(relativeDirectory, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("目标路径不是目录")
        val entries = mutableListOf<McpFileEntry>()
        val truncated = walkFiles(directory) { file ->
            if (file.lastModified() < sinceEpochMillis) return@walkFiles true
            if (entries.size >= maxResults) return@walkFiles false
            entries += McpFileEntry(relative(file), file.length(), file.lastModified())
            true
        }
        return McpFileList(entries.sortedWith(compareByDescending<McpFileEntry> { it.modifiedAtEpochMillis }.thenBy { it.path }), truncated)
    }

    fun searchDefinitions(
        name: String,
        relativeDirectory: String = "",
        maxResults: Int = maxSearchMatches
    ): McpSearchResult {
        if (!DEFINITION_NAME.matches(name)) throw McpWorkspaceException("定义名称格式无效")
        val definition = Regex("\\b(?:class|interface|object|fun|val|var|typealias|enum\\s+class)\\s+${Regex.escape(name)}\\b")
        val candidates = searchText(name, relativeDirectory, null, maxResults)
        val matches = candidates.matches.filter { definition.containsMatchIn(it.preview) }.take(maxResults)
        return McpSearchResult(matches, candidates.truncated || matches.size < candidates.matches.size && candidates.matches.size >= maxResults)
    }

    fun readJson(relativePath: String): McpJsonRead {
        val read = readFile(relativePath)
        val value = runCatching { JSON.parseToJsonElement(read.content) }
            .getOrElse { throw McpWorkspaceException("文件不是有效 JSON") }
        if (value is JsonPrimitive && !value.isString && !JSON_LITERAL.matches(read.content.trim())) {
            throw McpWorkspaceException("文件不是有效 JSON")
        }
        return McpJsonRead(read.path, value, read.version)
    }

    @Synchronized
    fun writeJson(relativePath: String, value: JsonObject, expectedVersion: String?): McpFileWrite {
        val content = JSON.encodeToString(JsonElement.serializer(), value)
        return writeFile(relativePath, content, expectedVersion)
    }

    fun batchReadRanges(requests: List<McpFileRangeRequest>): McpBatchRangeRead {
        if (requests.isEmpty() || requests.size > MAX_BATCH_RANGES) {
            throw McpWorkspaceException("范围数量必须为 1 到 $MAX_BATCH_RANGES")
        }
        var totalBytes = 0L
        val results = requests.map { request ->
            try {
                val read = readFileRange(request.path, request.startLine, request.endLine)
                val bytes = read.content.toByteArray(StandardCharsets.UTF_8).size.toLong()
                if (totalBytes + bytes > MAX_MULTI_READ_BYTES) throw McpWorkspaceException("批量读取总量超过 2 MiB 字节预算")
                totalBytes += bytes
                McpFileRangeResult(read.path, true, read.content, read.version)
            } catch (error: McpWorkspaceException) {
                if (error.isPathIntegrityFailure()) throw error
                McpFileRangeResult(request.path, false, error = error.message ?: "读取失败")
            }
        }
        return McpBatchRangeRead(results, totalBytes, MAX_MULTI_READ_BYTES)
    }

    fun projectDependencySummary(): McpProjectDependencySummary {
        val files = DEPENDENCY_FILES.filter { safeExistingCandidate(it)?.isFile == true }
        val dependencies = mutableListOf<String>()
        var truncated = false
        files.forEach { path ->
            val read = readFile(path)
            read.content.lineSequence().forEach { line ->
                if (DEPENDENCY_LINE.containsMatchIn(line)) {
                    if (dependencies.size >= MAX_DEPENDENCIES) truncated = true else dependencies += line.trim().take(300)
                }
            }
            if (path == "package.json") {
                val rootObject = runCatching { JSON.parseToJsonElement(read.content).jsonObject }.getOrNull()
                listOf("dependencies", "devDependencies").forEach { section ->
                    (rootObject?.get(section) as? JsonObject)?.forEach { (name, version) ->
                        if (dependencies.size >= MAX_DEPENDENCIES) truncated = true else dependencies += "$name:$version"
                    }
                }
            }
        }
        return McpProjectDependencySummary(files, dependencies.distinct().sorted(), truncated)
    }

    @Synchronized
    fun createDirectory(relativePath: String): String {
        var directory = resolve(relativePath, requireExisting = false)
        if (directory.exists() && !directory.isDirectory) throw McpWorkspaceException("目标路径已被文件占用")
        createDirectoriesSafely(relativePath)
        directory = resolve(relativePath, requireExisting = true)
        if (!directory.isDirectory) throw McpWorkspaceException("目标路径已被文件占用")
        return relative(directory)
    }

    @Synchronized
    fun movePath(sourcePath: String, destinationPath: String): String {
        val source = resolve(sourcePath, requireExisting = true)
        if (source == root) throw McpWorkspaceException("不能重命名项目根目录")
        var destination = resolve(destinationPath, requireExisting = false)
        if (destination.exists()) throw McpWorkspaceException("目标路径已存在")
        ensureParentDirectories(destinationPath)
        destination = resolve(destinationPath, requireExisting = false)
        val sourceSnapshot = snapshot(sourcePath, requireExisting = true)
        val destinationSnapshot = snapshot(destinationPath, requireExisting = false)
        operationHook.invoke(McpWorkspaceOperationStage.BEFORE_PATH_MOVE, destinationPath)
        validate(sourceSnapshot)
        validate(destinationSnapshot)
        val movedIdentity = captureMoveIdentity(source.toPath())
        moveStrategy.move(source.toPath(), destination.toPath(), false)
        operationHook.invoke(McpWorkspaceOperationStage.AFTER_MOVE, destinationPath)
        validateAfterMove(destinationPath, destinationSnapshot, movedIdentity)
        return relative(destination)
    }


    fun rename(sourcePath: String, destinationPath: String): String = movePath(sourcePath, destinationPath)

    fun projectDiagnostics(): List<McpProjectDiagnostic> {
        val diagnostics = mutableListOf<McpProjectDiagnostic>()
        val configCandidates = listOf("settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts")
        if (configCandidates.none { safeExistingCandidate(it)?.isFile == true }) {
            diagnostics += McpProjectDiagnostic(
                code = "missing_project_config",
                message = "未找到受支持的项目配置文件",
                path = null
            )
        }
        val entryCandidates = listOf("src", "app", "main", "index.html")
        if (entryCandidates.none { safeExistingCandidate(it)?.exists() == true }) {
            diagnostics += McpProjectDiagnostic(
                code = "missing_project_entry",
                message = "未找到常见项目入口",
                path = null
            )
        }
        return diagnostics
    }

    private fun safeExistingCandidate(relativePath: String): File? =
        runCatching { resolve(relativePath, requireExisting = true) }.getOrNull()

    private fun resolve(relativePath: String, requireExisting: Boolean): File {
        val trimmedPath = relativePath.trim()
        // UNC 路径无法可靠地做根目录归属校验，直接拒绝；盘符绝对路径仍需通过下方根目录裁剪校验。
        if (trimmedPath.startsWith("\\\\") || trimmedPath.startsWith("//")) {
            throw McpWorkspaceException("path_outside_project", "路径格式不受支持")
        }
        val unresolved =
            if (File(trimmedPath).isAbsolute) {
                File(trimmedPath)
            } else {
                File(root, trimmedPath.ifBlank { "." })
            }
        rejectSymbolicLinks(unresolved)
        val candidate = unresolved.canonicalFile
        val insideRoot = candidate == root || candidate.path.startsWith(root.path + File.separator)
        if (!insideRoot) throw McpWorkspaceException("path_outside_project", "路径超出授权项目")
        if (requireExisting && !candidate.exists()) throw McpWorkspaceException("目标路径不存在")
        if (candidate != root && relative(candidate).split('/').any(::isExcludedSegment)) {
            throw McpWorkspaceException("该路径不允许通过 MCP 访问")
        }
        return candidate
    }

    private fun rejectSymbolicLinks(file: File) {
        var current: File? = file.absoluteFile
        while (current != null && current != root.parentFile) {
            if (Files.isSymbolicLink(current.toPath())) throw McpWorkspaceException("symbolic_link", "符号链接路径不可通过 MCP 访问")
            if (current == root) return
            current = current.parentFile
        }
    }

    private fun walkFiles(start: File, maxDepth: Int = Int.MAX_VALUE, visitor: (File) -> Boolean): Boolean {
        val pending = ArrayDeque<Pair<File, Int>>().apply { add(start to 0) }
        val visited = mutableSetOf<String>()
        var scannedEntries = 0
        while (pending.isNotEmpty()) {
            val (nextDirectory, depth) = pending.removeFirst()
            val directory = nextDirectory.canonicalFile
            if (!visited.add(directory.path)) continue
            val children = directory.listFiles()?.sortedBy(File::getName).orEmpty()
            for (child in children) {
                if (isExcludedSegment(child.name)) continue
                if (Files.isSymbolicLink(child.toPath())) continue
                val canonical = runCatching { child.canonicalFile }.getOrNull() ?: continue
                if (canonical != root && !canonical.path.startsWith(root.path + File.separator)) continue
                if (scannedEntries >= maxScanEntries) return true
                scannedEntries++
                if (canonical.isDirectory && depth < maxDepth) pending.add(canonical to depth + 1)
                if (canonical.isFile && !visitor(canonical)) return true
            }
        }
        return false
    }

    private fun walkEntries(start: File, maxDepth: Int, visitor: (File, Int) -> Boolean): Boolean {
        var scannedEntries = 0
        fun visitDirectory(directory: File, depth: Int): Boolean {
            val children = directory.listFiles()?.sortedBy(File::getName).orEmpty()
            for (child in children) {
                if (isExcludedSegment(child.name) || Files.isSymbolicLink(child.toPath())) continue
                val canonical = runCatching { child.canonicalFile }.getOrNull() ?: continue
                if (!canonical.path.startsWith(root.path + File.separator)) continue
                if (scannedEntries++ >= maxScanEntries) return true
                if (!visitor(canonical, depth)) return true
                if (canonical.isDirectory && depth < maxDepth && visitDirectory(canonical, depth + 1)) return true
            }
            return false
        }
        return visitDirectory(start, 0)
    }

    private fun readTextBytes(
        file: File,
        byteLimit: Long = maxFileBytes,
        limitMessage: String = "文件超过 1 MiB 限制"
    ): ByteArray {
        val pathSnapshot = snapshot(relative(file), requireExisting = true)
        if (!pathSnapshot.file.isFile) throw McpWorkspaceException("目标路径不是文件")
        val code = if (limitMessage.contains("总量")) "scan_budget_exceeded" else "file_too_large"
        val bytes = readBytes(pathSnapshot, byteLimit, code, limitMessage)
        if (bytes.any { it == 0.toByte() }) throw McpWorkspaceException("二进制文件不可读取")
        return bytes
    }

    private fun readBytes(
        file: File,
        byteLimit: Long,
        limitCode: String,
        limitMessage: String
    ): ByteArray = readBytes(snapshot(relative(file), requireExisting = true), byteLimit, limitCode, limitMessage)

    private fun readBytes(
        pathSnapshot: PathSnapshot,
        byteLimit: Long,
        limitCode: String,
        limitMessage: String
    ): ByteArray {
        operationHook.invoke(McpWorkspaceOperationStage.BEFORE_READ_OPEN, pathSnapshot.relativePath)
        validate(pathSnapshot)
        val output = ByteArrayOutputStream()
        Files.newByteChannel(
            pathSnapshot.file.toPath(),
            setOf<OpenOption>(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)
        ).use { channel ->
            val buffer = ByteBuffer.allocate(DEFAULT_BUFFER_SIZE)
            var totalBytes = 0L
            while (true) {
                val count = channel.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                totalBytes += count
                if (totalBytes > byteLimit) {
                    throw McpWorkspaceException(limitCode, limitMessage)
                }
                output.write(buffer.array(), 0, count)
                buffer.clear()
            }
        }
        val bytes = output.toByteArray()
        operationHook.invoke(McpWorkspaceOperationStage.AFTER_READ, pathSnapshot.relativePath)
        validate(pathSnapshot)
        return bytes
    }

    private fun ensureParentDirectories(relativePath: String) {
        if (File(relativePath).isAbsolute) {
            val parent = File(relativePath).parentFile ?: return
            createDirectoriesSafely(parent.absolutePath)
            return
        }
        val normalized = relativePath.replace(File.separatorChar, '/')
        val parent = normalized.substringBeforeLast('/', "")
        if (parent.isNotBlank()) createDirectoriesSafely(parent)
    }

    private fun createDirectoriesSafely(relativePath: String) {
        if (File(relativePath).isAbsolute) {
            val candidate = resolve(relativePath, requireExisting = false)
            createDirectoriesSafely(relative(candidate))
            return
        }
        val segments = relativePath.replace(File.separatorChar, '/').split('/').filter(String::isNotBlank)
        var current = ""
        segments.forEach { segment ->
            current = if (current.isEmpty()) segment else "$current/$segment"
            val candidate = resolve(current, requireExisting = false)
            if (candidate.exists()) {
                if (!candidate.isDirectory) throw McpWorkspaceException("目标路径已被文件占用")
                snapshot(current, requireExisting = true).also(::validate)
            } else {
                val before = snapshot(current, requireExisting = false)
                operationHook.invoke(McpWorkspaceOperationStage.BEFORE_DIRECTORY_CREATE, current)
                validate(before)
                Files.createDirectory(before.file.toPath())
                snapshot(current, requireExisting = true).also(::validate)
            }
        }
    }

    private fun relative(file: File): String = root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/')

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun isExcludedSegment(name: String): Boolean = name in EXCLUDED_SEGMENTS

    private fun McpWorkspaceException.isPathIntegrityFailure(): Boolean = code == "path_changed" || code == "symbolic_link"

    private fun snapshot(relativePath: String, requireExisting: Boolean): PathSnapshot {
        val file = resolve(relativePath, requireExisting)
        val normalizedPath = relative(file)
        val parent = file.parentFile ?: root
        val chain = generateSequence(parent) { it.parentFile }
            .takeWhile { it != root.parentFile }
            .toList()
            .asReversed()
            .filter(File::exists)
            .map { captureIdentity(it.toPath()) }
        return PathSnapshot(normalizedPath, file, chain, file.takeIf(File::exists)?.toPath()?.let(::captureIdentity))
    }

    private fun validate(snapshot: PathSnapshot) {
        rejectSymbolicLinks(File(root, snapshot.relativePath.ifBlank { "." }))
        if (!sameIdentity(rootIdentity, captureIdentity(root.toPath()))) pathChanged()
        snapshot.parents.forEach { expected ->
            if (!Files.exists(expected.path, LinkOption.NOFOLLOW_LINKS)) pathChanged()
            if (!sameIdentity(expected, captureIdentity(expected.path))) pathChanged()
        }
        val current = File(root, snapshot.relativePath.ifBlank { "." })
        val currentCanonical = current.canonicalFile
        if (!insideRoot(currentCanonical)) throw McpWorkspaceException("path_outside_project", "路径超出授权项目")
        val expectedTarget = snapshot.target
        if (expectedTarget != null) {
            if (!Files.exists(current.toPath(), LinkOption.NOFOLLOW_LINKS)) pathChanged()
            if (!sameIdentity(expectedTarget, captureIdentity(current.toPath()))) pathChanged()
        } else if (Files.exists(current.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            pathChanged()
        }
    }

    private fun validateAfterMove(relativePath: String, before: PathSnapshot, movedIdentity: MoveIdentity) {
        rejectSymbolicLinks(File(root, relativePath))
        if (!sameIdentity(rootIdentity, captureIdentity(root.toPath()))) pathChanged()
        before.parents.forEach { expected ->
            if (!Files.exists(expected.path, LinkOption.NOFOLLOW_LINKS) || !sameIdentity(expected, captureIdentity(expected.path))) {
                pathChanged()
            }
        }
        val target = File(root, relativePath).canonicalFile
        if (!insideRoot(target) || !target.exists()) pathChanged()
        if (!sameMoveIdentity(movedIdentity, captureMoveIdentity(target.toPath()))) pathChanged()
    }

    private fun insideRoot(file: File): Boolean = file == root || file.path.startsWith(root.path + File.separator)

    private fun captureIdentity(path: Path): PathIdentity {
        if (Files.isSymbolicLink(path)) throw McpWorkspaceException("symbolic_link", "符号链接路径不可通过 MCP 访问")
        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        return PathIdentity(
            path = path.toAbsolutePath().normalize(),
            realPath = path.toRealPath(LinkOption.NOFOLLOW_LINKS).normalize(),
            fileKey = identityKeyProvider.key(path, attributes),
            directory = attributes.isDirectory,
            regularFile = attributes.isRegularFile,
            size = attributes.size(),
            created = attributes.creationTime().toMillis(),
            modified = attributes.lastModifiedTime().toMillis()
        )
    }

    private fun sameIdentity(expected: PathIdentity, actual: PathIdentity): Boolean =
        if (expected.fileKey != null && actual.fileKey != null) {
            expected.fileKey == actual.fileKey && expected.realPath == actual.realPath
        } else if (expected.directory && actual.directory) {
            expected.realPath == actual.realPath && expected.created == actual.created
        } else {
            expected.realPath == actual.realPath && expected.directory == actual.directory &&
                expected.regularFile == actual.regularFile && expected.size == actual.size &&
                expected.created == actual.created && expected.modified == actual.modified
        }

    private fun captureMoveIdentity(path: Path): MoveIdentity {
        val identity = captureIdentity(path)
        val contentHash = if (identity.regularFile) {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newByteChannel(path, setOf<OpenOption>(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)).use { channel ->
                val buffer = ByteBuffer.allocate(DEFAULT_BUFFER_SIZE)
                while (channel.read(buffer) >= 0) {
                    if (buffer.position() > 0) {
                        digest.update(buffer.array(), 0, buffer.position())
                        buffer.clear()
                    }
                }
            }
            digest.digest().toHex()
        } else null
        return MoveIdentity(identity.fileKey, identity.directory, identity.regularFile, identity.size, identity.created, contentHash)
    }

    private fun sameMoveIdentity(expected: MoveIdentity, actual: MoveIdentity): Boolean =
        if (expected.fileKey != null && actual.fileKey != null) {
            expected.fileKey == actual.fileKey
        } else {
            expected.directory == actual.directory && expected.regularFile == actual.regularFile &&
                expected.size == actual.size && expected.created == actual.created && expected.contentHash == actual.contentHash
        }

    private fun pathChanged(): Nothing = throw McpWorkspaceException("path_changed", "路径身份已变化")

    private fun createTrackedTempFile(prefix: String, parent: File): TrackedFile {
        val file = File.createTempFile(prefix, ".tmp", parent)
        return TrackedFile(file, captureIdentity(file.toPath()))
    }

    private fun deleteCreatedFile(path: Path, identity: PathIdentity) {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path)) return
        val current = runCatching { captureIdentity(path) }.getOrNull() ?: return
        if (sameIdentity(identity, current)) Files.deleteIfExists(path)
    }

    private fun secureDelete(snapshot: PathSnapshot) {
        val absoluteParent = snapshot.file.parentFile?.toPath()?.toAbsolutePath()?.normalize()
            ?: throw McpWorkspaceException("secure_delete_unavailable", "目标路径缺少父目录")
        val fileSystemRoot = absoluteParent.root
            ?: throw McpWorkspaceException("secure_delete_unavailable", "目标文件系统缺少根目录")
        Files.newDirectoryStream(fileSystemRoot).use { rootStream ->
            val secureRoot = rootStream as? SecureDirectoryStream<Path>
            if (secureRoot == null) {
                // 部分平台（如 Windows）不提供 SecureDirectoryStream：
                // 退化为“逐级符号链接复核 + 身份校验 + 普通删除”，仍保证不跟随链接越界。
                fallbackSecureDelete(snapshot)
                return
            }
            var current: SecureDirectoryStream<Path> = secureRoot
            val opened = mutableListOf<SecureDirectoryStream<Path>>()
            var inspectedPath = fileSystemRoot
            try {
                fileSystemRoot.relativize(absoluteParent).forEach { segment ->
                    inspectedPath = inspectedPath.resolve(segment)
                    if (Files.isSymbolicLink(inspectedPath)) {
                        throw McpWorkspaceException("symbolic_link", "符号链接路径不可通过 MCP 访问")
                    }
                    current = try {
                        current.newDirectoryStream(segment, LinkOption.NOFOLLOW_LINKS).also(opened::add)
                    } catch (error: IOException) {
                        if (Files.isSymbolicLink(inspectedPath)) {
                            throw McpWorkspaceException("symbolic_link", "符号链接路径不可通过 MCP 访问")
                        }
                        pathChanged()
                    }
                }
                validate(snapshot)
                val name = snapshot.file.toPath().fileName
                if (snapshot.target?.directory == true) current.deleteDirectory(name) else current.deleteFile(name)
            } finally {
                opened.asReversed().forEach { runCatching { it.close() } }
            }
        }
    }

    /**
     * 平台不支持 [SecureDirectoryStream] 时的删除兜底：
     * 删除前重新校验父链无符号链接、文件身份未变化，再逐项删除（不跟随链接）。
     */
    private fun fallbackSecureDelete(snapshot: PathSnapshot) {
        rejectSymbolicLinks(snapshot.file)
        validate(snapshot)
        val target = snapshot.file
        if (!Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS)) return
        deleteWithoutFollowingLinks(target)
    }

    private fun deleteWithoutFollowingLinks(file: File) {
        if (Files.isSymbolicLink(file.toPath())) {
            Files.deleteIfExists(file.toPath())
            return
        }
        if (file.isDirectory) {
            file.listFiles()?.forEach(::deleteWithoutFollowingLinks)
        }
        Files.deleteIfExists(file.toPath())
    }

    private fun rejectWorkspaceRootSymbolicLinks(directory: File) {
        var current: File? = directory.absoluteFile
        while (current != null) {
            if (Files.isSymbolicLink(current.toPath())) {
                throw McpWorkspaceException("symbolic_link", "符号链接不可作为授权项目")
            }
            current = current.parentFile
        }
    }

    private data class PreparedBatchPatch(
        val item: McpBatchPatchItem,
        val file: File,
        val snapshot: PathSnapshot,
        val original: ByteArray,
        val updated: ByteArray,
        val occurrences: Int,
        var temporary: TrackedFile? = null,
        var backup: TrackedFile? = null,
        var committedIdentity: MoveIdentity? = null
    )

    private data class PathSnapshot(
        val relativePath: String,
        val file: File,
        val parents: List<PathIdentity>,
        val target: PathIdentity?
    )

    private data class PathIdentity(
        val path: Path,
        val realPath: Path,
        val fileKey: String?,
        val directory: Boolean,
        val regularFile: Boolean,
        val size: Long,
        val created: Long,
        val modified: Long
    )

    private data class TrackedFile(val file: File, var identity: PathIdentity)

    private data class MoveIdentity(
        val fileKey: String?,
        val directory: Boolean,
        val regularFile: Boolean,
        val size: Long,
        val created: Long,
        val contentHash: String?
    )

    private companion object {
        val WINDOWS_ABSOLUTE_PATH = Regex("^[A-Za-z]:[\\\\/].*")
        val EXCLUDED_SEGMENTS = setOf(".git", ".gradle", ".idea", "build", "node_modules", "signing")
        const val MAX_READ_FILES = 20
        const val MAX_MULTI_READ_BYTES = 2L * 1024L * 1024L
        const val MAX_HASH_BYTES = 16L * 1024L * 1024L
        const val MAX_BATCH_PATCHES = 10
        const val MAX_CREATE_DIRECTORIES = 20
        const val MAX_HEAD_TAIL_LINES = 200
        const val MAX_RANGE_LINES = 2_000
        const val MAX_BATCH_RANGES = 20
        const val MAX_DELETE_ENTRIES = 10_000
        const val MAX_DEPENDENCIES = 500
        val WORD_PATTERN = Regex("\\S+")
        val ROOT_PROJECT_NAME = Regex("rootProject\\.name\\s*=\\s*[\\\"']([^\\\"']+)[\\\"']")
        val VARIABLE_NAME = Regex("[A-Za-z_][A-Za-z0-9_]{0,63}")
        val TEMPLATE_PLACEHOLDER = Regex("""\{\{([^{}]*)\}\}""")
        val TEMPLATE_VARIABLE = Regex("""\{\{([A-Za-z_][A-Za-z0-9_]{0,63})\}\}""")
        val DEFINITION_NAME = Regex("[A-Za-z_][A-Za-z0-9_]{0,127}")
        val DEPENDENCY_FILES = listOf("build.gradle.kts", "build.gradle", "settings.gradle.kts", "settings.gradle", "pom.xml", "package.json")
        val DEPENDENCY_LINE = Regex("(?:implementation|api|compileOnly|runtimeOnly|testImplementation|<dependency>|<groupId>|<artifactId>)")
        val JSON = Json { ignoreUnknownKeys = false; prettyPrint = true }
        val JSON_LITERAL = Regex("(?:true|false|null|-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)")
    }
}
