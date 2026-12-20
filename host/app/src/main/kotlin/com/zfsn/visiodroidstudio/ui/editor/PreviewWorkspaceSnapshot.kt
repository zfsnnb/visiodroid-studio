package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.charset.StandardCharsets
import java.util.Comparator

data class PreviewWorkspaceSnapshot(
    val generation: Long,
    val logicalRoot: File,
    val root: File,
    val owner: PreviewSnapshotOwner,
) {
    fun runtimeFile(logicalFile: File): File {
        val relative = requireProjectRelativePath(logicalRoot, logicalFile)
        val target = File(root, relative).canonicalFile
        requireInside(root, target, logicalFile)
        return target
    }

    companion object {
        private val excludedDirectories = setOf(
            ".vds/database/data",
            ".vds/database/run",
            ".vds/database/logs",
            ".vds/database/tmp",
            ".vds/runtime",
            ".vds/logs",
        )

        fun prepare(
            cacheDir: File,
            projectDir: File,
            overlays: Map<File, String>,
            activeGenerations: Set<Long> = emptySet(),
        ): PreviewWorkspaceSnapshot = prepareInternal(
            cacheDir = cacheDir,
            projectDir = projectDir,
            overlays = overlays,
            activeGenerations = activeGenerations,
            nowMillis = System.currentTimeMillis(),
            limits = PreviewSnapshotLimits(),
            beforeCopy = {},
        )

        internal fun prepareForTest(
            cacheDir: File,
            projectDir: File,
            overlays: Map<File, String>,
            activeGenerations: Set<Long> = emptySet(),
            nowMillis: Long = System.currentTimeMillis(),
            limits: PreviewSnapshotLimits = PreviewSnapshotLimits(),
            beforeCopy: () -> Unit = {},
        ): PreviewWorkspaceSnapshot = prepareInternal(
            cacheDir,
            projectDir,
            overlays,
            activeGenerations,
            nowMillis,
            limits,
            beforeCopy,
        )

        private fun prepareInternal(
            cacheDir: File,
            projectDir: File,
            overlays: Map<File, String>,
            activeGenerations: Set<Long>,
            nowMillis: Long,
            limits: PreviewSnapshotLimits,
            beforeCopy: () -> Unit,
        ): PreviewWorkspaceSnapshot {
            PreviewSnapshotCoordinator.recover(cacheDir, activeGenerations)
            val logicalRoot = projectDir.canonicalFile
            require(logicalRoot.isDirectory) { "Preview project does not exist: ${logicalRoot.absolutePath}" }
            rejectSymbolicLinks(logicalRoot)
            val sourceFiles = logicalRoot.walkTopDown().onEnter { directory ->
                directory == logicalRoot || !isExcluded(logicalRoot, directory)
            }.filter { it.isFile && !isExcluded(logicalRoot, it) }.toList()
            validateCapacity(logicalRoot, sourceFiles, overlays, limits)
            val allocation = PreviewSnapshotGenerationStore.allocate(cacheDir, nowMillis)
            val generation = allocation.generation
            val generationRoot = allocation.generationRoot
            val snapshotRoot = allocation.snapshotRoot
            val owner = PreviewSnapshotCoordinator.register(cacheDir, generation, snapshotRoot)
            try {
                PreviewSnapshotMetadataStore.write(
                    generationRoot,
                    PreviewSnapshotMetadata(generation, nowMillis, "project", "owned"),
                )
                beforeCopy()
                val overlayPaths = overlays.keys.map { requireProjectRelativePath(logicalRoot, it) }.toSet()
                var copiedBytes = 0L
                sourceFiles.filter { requireProjectRelativePath(logicalRoot, it) !in overlayPaths }.forEach { source ->
                    val target = File(snapshotRoot, requireProjectRelativePath(logicalRoot, source)).canonicalFile
                    requireInside(snapshotRoot, target, source)
                    target.parentFile?.mkdirs()
                    val currentSize = Files.size(source.toPath())
                    requireFileCapacity(source, currentSize, limits)
                    copiedBytes = addCapacity(copiedBytes, currentSize, source, limits.maxTotalBytes)
                    copyWithinLimits(source, target, currentSize, limits)
                }
                overlays.forEach { (logicalFile, content) ->
                    rejectSymbolicLink(logicalFile)
                    val relative = requireProjectRelativePath(logicalRoot, logicalFile)
                    require(!isExcludedRelative(relative)) { "Preview overlay targets excluded runtime data: ${logicalFile.absolutePath}" }
                    val target = File(snapshotRoot, relative).canonicalFile
                    requireInside(snapshotRoot, target, logicalFile)
                    val bytes = content.toByteArray(StandardCharsets.UTF_8)
                    requireFileCapacity(logicalFile, bytes.size.toLong(), limits)
                    copiedBytes = addCapacity(copiedBytes, bytes.size.toLong(), logicalFile, limits.maxTotalBytes)
                    target.parentFile?.mkdirs()
                    target.writeBytes(bytes)
                }
                return PreviewWorkspaceSnapshot(generation, logicalRoot, snapshotRoot, owner)
            } catch (error: Exception) {
                PreviewSnapshotCoordinator.fail(owner)
                throw error
            }
        }

        private fun validateCapacity(
            logicalRoot: File,
            sourceFiles: List<File>,
            overlays: Map<File, String>,
            limits: PreviewSnapshotLimits,
        ) {
            val overlaySizes = linkedMapOf<String, Pair<File, Long>>()
            overlays.forEach { (logicalFile, content) ->
                rejectSymbolicLink(logicalFile)
                val relative = requireProjectRelativePath(logicalRoot, logicalFile)
                require(!isExcludedRelative(relative)) { "Preview overlay targets excluded runtime data: ${logicalFile.absolutePath}" }
                val size = content.toByteArray(StandardCharsets.UTF_8).size.toLong()
                requireFileCapacity(logicalFile, size, limits)
                overlaySizes[relative] = logicalFile to size
            }
            var total = 0L
            sourceFiles.forEach { source ->
                val relative = requireProjectRelativePath(logicalRoot, source)
                if (relative in overlaySizes) return@forEach
                val size = Files.size(source.toPath())
                requireFileCapacity(source, size, limits)
                total = addCapacity(total, size, source, limits.maxTotalBytes)
            }
            overlaySizes.values.forEach { (logicalFile, size) ->
                total = addCapacity(total, size, logicalFile, limits.maxTotalBytes)
            }
        }

        private fun requireFileCapacity(file: File, size: Long, limits: PreviewSnapshotLimits) {
            require(size <= limits.maxFileBytes) {
                "Preview snapshot file exceeds ${limits.maxFileBytes} byte limit: ${file.absolutePath} ($size bytes)"
            }
        }

        private fun addCapacity(total: Long, size: Long, file: File, maxTotalBytes: Long): Long {
            require(size <= maxTotalBytes - total) {
                "Preview snapshot total exceeds $maxTotalBytes byte limit at ${file.absolutePath}"
            }
            return total + size
        }

        private fun copyWithinLimits(source: File, target: File, expectedSize: Long, limits: PreviewSnapshotLimits) {
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        val next = copied + read
                        require(next <= expectedSize && next <= limits.maxFileBytes) {
                            "Preview snapshot file exceeds ${limits.maxFileBytes} byte limit while copying: ${source.absolutePath}"
                        }
                        output.write(buffer, 0, read)
                        copied = next
                    }
                }
            }
        }

        private fun isExcluded(root: File, file: File): Boolean = runCatching {
            isExcludedRelative(file.relativeTo(root).invariantSeparatorsPath)
        }.getOrDefault(true)

        private fun isExcludedRelative(relative: String): Boolean = excludedDirectories.any { excluded ->
            relative == excluded || relative.startsWith("$excluded/")
        } || relative.substringAfterLast('/').lowercase().let { name ->
            name.endsWith(".log") || name.endsWith(".pid") || name.endsWith(".sock") ||
                name.endsWith(".socket") || isRuntimeArchive(name)
        }

        private fun isRuntimeArchive(name: String): Boolean {
            val archive = name.endsWith(".zip") || name.endsWith(".tar") || name.endsWith(".tgz") || name.endsWith(".gz")
            return archive && (name.startsWith("runtime-") || name.contains("-runtime-") || name.startsWith("mariadb-runtime"))
        }

        fun abandon(owner: PreviewSnapshotOwner) {
            PreviewSnapshotCoordinator.abandon(owner)
        }

        private fun rejectSymbolicLinks(root: File) {
            Files.walk(root.toPath()).use { paths ->
                paths.forEach { path ->
                    require(!Files.isSymbolicLink(path)) {
                        "Preview snapshot rejects symbolic link: ${path.toFile().absolutePath}"
                    }
                }
            }
        }

        private fun rejectSymbolicLink(file: File) {
            var path: Path? = file.absoluteFile.toPath()
            while (path != null) {
                val current = path
                require(!Files.isSymbolicLink(current)) {
                    "Preview snapshot rejects symbolic link: ${current.toFile().absolutePath}"
                }
                path = current.parent
            }
        }
    }
}

internal data class PreviewSnapshotLimits(
    val maxFileBytes: Long = 64L * 1024L * 1024L,
    val maxTotalBytes: Long = 512L * 1024L * 1024L,
) {
    init {
        require(maxFileBytes >= 0L)
        require(maxTotalBytes >= 0L)
    }
}

internal object PreviewSnapshotGenerationStore {
    const val HIGH_WATERMARK_FILE = ".generation-high-watermark"
    private const val LOCK_FILE = ".generation.lock"
    private val processLock = Any()

    data class Allocation(val generation: Long, val generationRoot: File, val snapshotRoot: File)

    fun allocate(cacheDir: File, nowMillis: Long): Allocation = synchronized(processLock) {
        val snapshotsRoot = cacheDir.resolve("preview-workspaces").absoluteFile.normalize()
        require(snapshotsRoot.mkdirs() || snapshotsRoot.isDirectory) {
            "Unable to create preview snapshot root: ${snapshotsRoot.absolutePath}"
        }
        var allocation: Allocation? = null
        RandomAccessFile(snapshotsRoot.resolve(LOCK_FILE), "rw").use { lock ->
            lock.channel.lock().use {
                var last = snapshotsRoot.resolve(HIGH_WATERMARK_FILE).takeIf(File::isFile)
                    ?.readText()?.trim()?.toLongOrNull() ?: 0L
                while (allocation == null) {
                    val diskMax = snapshotsRoot.listFiles().orEmpty().asSequence()
                        .filter { !Files.isSymbolicLink(it.toPath()) && it.isDirectory }
                        .mapNotNull { it.name.toLongOrNull() }
                        .maxOrNull() ?: 0L
                    val generation = maxOf(nowMillis, last + 1L, diskMax + 1L)
                    val generationRoot = snapshotsRoot.resolve(generation.toString())
                    try {
                        Files.createDirectory(generationRoot.toPath())
                        val snapshotRoot = Files.createDirectory(generationRoot.resolve("project").toPath()).toFile().canonicalFile
                        snapshotsRoot.resolve(HIGH_WATERMARK_FILE).writeText("$generation\n")
                        allocation = Allocation(generation, generationRoot, snapshotRoot)
                    } catch (_: java.nio.file.FileAlreadyExistsException) {
                        last = generation
                    }
                }
            }
        }
        requireNotNull(allocation)
    }
}

data class PreviewSnapshotOwner(val generation: Long, val token: Long)

internal data class PreviewSnapshotLease(val generation: Long, val owner: String, val token: Long)
internal data class PreviewSnapshotProcessToken(val generation: Long, val token: Long)

internal data class PreviewSnapshotMetadata(
    val generation: Long,
    val createdAtMillis: Long,
    val runtimeRelativePath: String,
    val status: String,
)

internal object PreviewSnapshotMetadataStore {
    const val MARKER_FILE = ".vds-preview-generation"

    fun write(generationRoot: File, metadata: PreviewSnapshotMetadata) {
        require(metadata.runtimeRelativePath == "project" && metadata.status == "owned")
        generationRoot.resolve(MARKER_FILE).writeText(
            listOf(metadata.generation, metadata.createdAtMillis, metadata.runtimeRelativePath, metadata.status)
                .joinToString("\n", postfix = "\n"),
        )
    }

    fun read(generationRoot: File): PreviewSnapshotMetadata? = runCatching {
        val marker = generationRoot.resolve(MARKER_FILE)
        if (Files.isSymbolicLink(marker.toPath())) return null
        val values = marker.readLines()
        PreviewSnapshotMetadata(
            generation = values.getOrNull(0)?.toLongOrNull() ?: return null,
            createdAtMillis = values.getOrNull(1)?.toLongOrNull() ?: return null,
            runtimeRelativePath = values.getOrNull(2).orEmpty(),
            status = values.getOrNull(3).orEmpty(),
        ).takeIf {
            it.generation == generationRoot.name.toLongOrNull() &&
                it.runtimeRelativePath == "project" && it.status == "owned"
        }
    }.getOrNull()
}

internal data class PreviewSnapshotRecoveryResult(
    val retainedGenerations: Set<Long>,
    val cleanedGenerations: Set<Long>,
)

internal object PreviewSnapshotRecovery {
    const val DEFAULT_ORPHAN_GRACE_MILLIS = 60_000L

    fun recover(
        cacheDir: File,
        activeGenerations: Set<Long>,
        nowMillis: Long = System.currentTimeMillis(),
        orphanGraceMillis: Long = DEFAULT_ORPHAN_GRACE_MILLIS,
    ): PreviewSnapshotRecoveryResult {
        val snapshotsRoot = cacheDir.resolve("preview-workspaces").absoluteFile.normalize().toPath()
        if (Files.isSymbolicLink(snapshotsRoot) || !Files.isDirectory(snapshotsRoot, LinkOption.NOFOLLOW_LINKS)) {
            return PreviewSnapshotRecoveryResult(emptySet(), emptySet())
        }
        val verifiedSnapshotsRoot = snapshotsRoot.toRealPath(LinkOption.NOFOLLOW_LINKS)
        val retained = linkedSetOf<Long>()
        val cleaned = linkedSetOf<Long>()
        Files.newDirectoryStream(snapshotsRoot).use { children ->
            children.forEach { child ->
                val generationRoot = child.toRealPath(LinkOption.NOFOLLOW_LINKS)
                val generation = generationRoot.fileName.toString().toLongOrNull() ?: return@forEach
                require(generationRoot.parent == verifiedSnapshotsRoot) {
                    "Preview cleanup escaped snapshots root: $generationRoot"
                }
                if (Files.isSymbolicLink(generationRoot)) {
                    Files.deleteIfExists(generationRoot)
                    cleaned += generation
                    return@forEach
                }
                if (!Files.isDirectory(generationRoot, LinkOption.NOFOLLOW_LINKS)) return@forEach
                val generationRootFile = generationRoot.toFile()
                val metadata = PreviewSnapshotMetadataStore.read(generationRootFile)
                val createdAt = metadata?.createdAtMillis ?: generationRootFile.lastModified()
                if (generation in activeGenerations || nowMillis - createdAt < orphanGraceMillis) {
                    retained += generation
                } else {
                    deleteTree(generationRootFile)
                    cleaned += generation
                }
            }
        }
        return PreviewSnapshotRecoveryResult(retained, cleaned)
    }
}

internal class PreviewSnapshotOwnershipState {
    private data class Entry(
        val requests: MutableSet<Long> = linkedSetOf(),
        val leases: MutableMap<Long, PreviewSnapshotLease> = linkedMapOf(),
        val processes: MutableMap<Long, PreviewSnapshotProcessToken> = linkedMapOf(),
        var externalRuntime: Boolean = false,
    ) {
        fun hasReferences(): Boolean = externalRuntime || requests.isNotEmpty() || leases.isNotEmpty() || processes.isNotEmpty()
    }

    private val entries = linkedMapOf<Long, Entry>()
    private var nextToken = 0L

    @Synchronized
    fun createRequest(generation: Long): PreviewSnapshotOwner {
        val token = ++nextToken
        entries.getOrPut(generation) { Entry() }.requests += token
        return PreviewSnapshotOwner(generation, token)
    }

    @Synchronized
    fun restoreGeneration(generation: Long) {
        entries.getOrPut(generation) { Entry() }
    }

    @Synchronized
    fun syncExternalRuntime(activeGenerations: Set<Long>) {
        activeGenerations.forEach { generation -> entries.getOrPut(generation) { Entry() }.externalRuntime = true }
        entries.toMap().forEach { (generation, entry) ->
            if (generation !in activeGenerations && entry.externalRuntime) {
                entry.externalRuntime = false
                removeIfUnused(generation, entry)
            }
        }
    }

    @Synchronized
    fun acquire(request: PreviewSnapshotOwner, owner: String): PreviewSnapshotLease? {
        val entry = entries[request.generation] ?: return null
        if (!entry.requests.remove(request.token)) return null
        return newLease(request.generation, owner, entry)
    }

    @Synchronized
    fun acquire(generation: Long, owner: String): PreviewSnapshotLease? {
        val entry = entries[generation] ?: return null
        return entry.leases.values.firstOrNull { it.owner == owner } ?: newLease(generation, owner, entry)
    }

    @Synchronized
    fun abandon(request: PreviewSnapshotOwner): Boolean = finishRequest(request)

    @Synchronized
    fun fail(request: PreviewSnapshotOwner): Boolean = finishRequest(request)

    @Synchronized
    fun release(lease: PreviewSnapshotLease): Boolean {
        val entry = entries[lease.generation] ?: return false
        if (entry.leases.remove(lease.token) != lease) return false
        return removeIfUnused(lease.generation, entry)
    }

    @Synchronized
    fun processStarted(generation: Long): PreviewSnapshotProcessToken? {
        val entry = entries[generation] ?: return null
        return PreviewSnapshotProcessToken(generation, ++nextToken).also { entry.processes[it.token] = it }
    }

    @Synchronized
    fun processEnded(process: PreviewSnapshotProcessToken): Boolean {
        val entry = entries[process.generation] ?: return false
        if (entry.processes.remove(process.token) != process) return false
        return removeIfUnused(process.generation, entry)
    }

    @Synchronized
    fun activeGenerations(): Set<Long> = entries.filterValues(Entry::hasReferences).keys.toSet()

    @Synchronized
    fun forgetRestoredGeneration(generation: Long) {
        entries[generation]?.takeUnless(Entry::hasReferences)?.let { entries.remove(generation) }
    }

    private fun finishRequest(request: PreviewSnapshotOwner): Boolean {
        val entry = entries[request.generation] ?: return false
        if (!entry.requests.remove(request.token)) return false
        return removeIfUnused(request.generation, entry)
    }

    private fun newLease(generation: Long, owner: String, entry: Entry): PreviewSnapshotLease =
        PreviewSnapshotLease(generation, owner, ++nextToken).also { entry.leases[it.token] = it }

    private fun removeIfUnused(generation: Long, entry: Entry): Boolean {
        val unused = !entry.hasReferences()
        if (unused) entries.remove(generation)
        return unused
    }
}

internal object PreviewSnapshotCoordinator {
    private data class Location(val cacheDir: File, val runtimeRoot: File)

    private val state = PreviewSnapshotOwnershipState()
    private val locations = linkedMapOf<Long, Location>()

    @Synchronized
    fun register(cacheDir: File, generation: Long, runtimeRoot: File): PreviewSnapshotOwner {
        locations[generation] = Location(cacheDir.canonicalFile, runtimeRoot.canonicalFile)
        return state.createRequest(generation)
    }

    @Synchronized
    fun recover(cacheDir: File, activeGenerations: Set<Long> = emptySet()): PreviewSnapshotRecoveryResult {
        state.syncExternalRuntime(activeGenerations)
        val active = state.activeGenerations()
        val result = PreviewSnapshotRecovery.recover(cacheDir, active)
        activeGenerations.intersect(result.retainedGenerations).forEach { generation ->
            val generationRoot = cacheDir.resolve("preview-workspaces/$generation")
            val metadata = PreviewSnapshotMetadataStore.read(generationRoot) ?: return@forEach
            locations.putIfAbsent(generation, Location(cacheDir.canonicalFile, generationRoot.resolve(metadata.runtimeRelativePath).canonicalFile))
            state.restoreGeneration(generation)
        }
        result.cleanedGenerations.forEach { generation ->
            locations.remove(generation)
            state.forgetRestoredGeneration(generation)
        }
        return result
    }

    @Synchronized
    fun activeGenerations(): Set<Long> = state.activeGenerations()

    @Synchronized
    fun acquire(request: PreviewSnapshotOwner, owner: String): PreviewSnapshotLease? = state.acquire(request, owner)

    @Synchronized
    fun acquire(generation: Long, owner: String): PreviewSnapshotLease? = state.acquire(generation, owner)

    @Synchronized
    fun abandon(request: PreviewSnapshotOwner) = cleanupIf(state.abandon(request), request.generation)

    @Synchronized
    fun fail(request: PreviewSnapshotOwner) = cleanupIf(state.fail(request), request.generation)

    @Synchronized
    fun release(lease: PreviewSnapshotLease) = cleanupIf(state.release(lease), lease.generation)

    @Synchronized
    fun processStarted(generation: Long): PreviewSnapshotProcessToken? = state.processStarted(generation)

    @Synchronized
    fun processEnded(process: PreviewSnapshotProcessToken) = cleanupIf(state.processEnded(process), process.generation)

    private fun cleanupIf(cleanup: Boolean, generation: Long) {
        if (!cleanup) return
        val location = locations.remove(generation) ?: return
        val snapshotsRoot = File(location.cacheDir, "preview-workspaces").absoluteFile.normalize().toPath()
        if (Files.isSymbolicLink(snapshotsRoot) || !Files.isDirectory(snapshotsRoot, LinkOption.NOFOLLOW_LINKS)) return
        val verifiedSnapshotsRoot = snapshotsRoot.toRealPath(LinkOption.NOFOLLOW_LINKS)
        val generationRoot = snapshotsRoot.resolve(generation.toString()).normalize()
        if (!Files.exists(generationRoot, LinkOption.NOFOLLOW_LINKS)) return
        val verifiedGenerationRoot = generationRoot.toRealPath(LinkOption.NOFOLLOW_LINKS)
        if (verifiedGenerationRoot.parent != verifiedSnapshotsRoot) return
        if (Files.isSymbolicLink(verifiedGenerationRoot)) {
            Files.deleteIfExists(verifiedGenerationRoot)
            return
        }
        val expectedRuntimeRoot = verifiedGenerationRoot.resolve("project").toFile().canonicalFile
        if (location.runtimeRoot != expectedRuntimeRoot) return
        deleteTree(verifiedGenerationRoot.toFile())
    }
}

private fun requireInside(root: File, target: File, source: File) {
    require(target.toPath().startsWith(root.canonicalFile.toPath())) {
        "Preview snapshot path escapes root: ${source.absolutePath}"
    }
}

private fun deleteTree(root: File) {
    val generationRoot = root.absoluteFile.normalize().toPath()
    if (!Files.exists(generationRoot, LinkOption.NOFOLLOW_LINKS)) return
    Files.walk(generationRoot).use { paths ->
        paths.sorted(Comparator.reverseOrder()).forEach { entry ->
            val normalized = entry.toAbsolutePath().normalize()
            require(normalized.startsWith(generationRoot)) { "Preview cleanup escaped generation root: $normalized" }
            Files.deleteIfExists(normalized)
        }
    }
}

private fun File.normalize(): File = toPath().toAbsolutePath().normalize().toFile()

private fun requireProjectRelativePath(projectRoot: File, file: File): String {
    val root = projectRoot.canonicalFile
    val target = file.canonicalFile
    require(target.toPath().startsWith(root.toPath()) && target != root) {
        "Preview file is outside project: ${file.absolutePath}"
    }
    return target.relativeTo(root).invariantSeparatorsPath
}

internal fun mapPreviewRuntimeFile(projectRoot: File, snapshotRoot: File, logicalFile: File): File {
    val relative = requireProjectRelativePath(projectRoot, logicalFile)
    val root = snapshotRoot.canonicalFile
    val target = File(root, relative).canonicalFile
    requireInside(root, target, logicalFile)
    return target
}
