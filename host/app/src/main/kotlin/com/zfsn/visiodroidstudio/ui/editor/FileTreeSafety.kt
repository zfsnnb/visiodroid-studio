package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import java.util.ArrayDeque

internal const val MAX_TREE_COMPOSED_NODES = 4_096
internal const val MAX_TREE_SCAN_DEPTH = 128

internal class TreeNodeCompositionBudget(private val limit: Int = MAX_TREE_COMPOSED_NODES) {
    private var consumed = 0

    fun tryAcquire(): Boolean {
        if (consumed >= limit) return false
        consumed++
        return true
    }
}

internal data class FileTreeScanNode(val file: File, val depth: Int)

internal data class BoundedFileTreeScan(
    val nodes: List<FileTreeScanNode>,
    val childrenByDirectory: Map<String, List<File>>,
    val truncated: Boolean
)

internal fun isSamePathOrDescendant(path: String, parentPath: String): Boolean {
    if (path == parentPath) return true
    val parentBoundary = if (parentPath.endsWith(File.separator)) parentPath else parentPath + File.separator
    return path.startsWith(parentBoundary)
}

internal fun isCanonicalSamePathOrDescendant(file: File, parent: File): Boolean = runCatching {
    isSamePathOrDescendant(file.canonicalFile.path, parent.canonicalFile.path)
}.getOrDefault(false)

internal fun scanBoundedFileTree(
    root: File,
    maxNodes: Int = MAX_TREE_COMPOSED_NODES,
    maxDepth: Int = MAX_TREE_SCAN_DEPTH,
    isHidden: (File) -> Boolean = { false },
    orderChildren: (List<File>) -> List<File> = { it }
): BoundedFileTreeScan {
    if (maxNodes <= 0 || maxDepth < 0) return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = true)
    val rootCanonical = runCatching { root.canonicalFile }.getOrNull()
        ?: return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
    if (!rootCanonical.isDirectory) return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)

    val budget = TreeNodeCompositionBudget(maxNodes)
    val visitedCanonicalDirectories = mutableSetOf<String>()
    val nodes = mutableListOf<FileTreeScanNode>()
    val rawChildren = linkedMapOf<String, List<File>>()
    val pending = ArrayDeque<FileTreeScanNode>()
    var truncated = false
    pending.addLast(FileTreeScanNode(root, 0))

    while (pending.isNotEmpty() && budget.tryAcquire()) {
        val node = pending.removeLast()
        val file = node.file
        if (node.depth > maxDepth || (file != root && isHidden(file))) continue
        val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: continue
        if (!isSamePathOrDescendant(canonicalFile.path, rootCanonical.path)) continue
        if (canonicalFile.isDirectory && !visitedCanonicalDirectories.add(canonicalFile.path)) continue

        nodes += node
        if (canonicalFile.isDirectory) {
            val children = runCatching { file.listFiles().orEmpty().filterNot(isHidden) }
                .getOrDefault(emptyList())
            if (node.depth >= maxDepth) {
                truncated = truncated || children.isNotEmpty()
                rawChildren[file.absolutePath] = emptyList()
                continue
            }
            val remainingQueueCapacity = (maxNodes - nodes.size - pending.size).coerceAtLeast(0)
            val orderedChildren = orderChildren(children)
            val boundedChildren = orderedChildren.take(remainingQueueCapacity)
            truncated = truncated || boundedChildren.size < orderedChildren.size
            rawChildren[file.absolutePath] = boundedChildren
            boundedChildren.asReversed().forEach { child ->
                pending.addLast(FileTreeScanNode(child, node.depth + 1))
            }
        }
    }
    truncated = truncated || pending.isNotEmpty()

    val allowedPaths = nodes.mapTo(mutableSetOf()) { it.file.absolutePath }
    return BoundedFileTreeScan(
        nodes = nodes,
        childrenByDirectory = rawChildren.mapValues { entry ->
            entry.value.filter { it.absolutePath in allowedPaths }
        },
        truncated = truncated
    )
}

internal fun scanBoundedPathToTarget(
    root: File,
    target: File,
    maxNodes: Int = MAX_TREE_COMPOSED_NODES,
    maxDepth: Int = MAX_TREE_SCAN_DEPTH,
    isHidden: (File) -> Boolean = { false }
): BoundedFileTreeScan {
    if (maxNodes <= 0 || maxDepth < 0) return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = true)
    val rootCanonical = runCatching { root.canonicalFile }.getOrNull()
        ?: return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
    val targetCanonical = runCatching { target.canonicalFile }.getOrNull()
        ?: return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
    if (!rootCanonical.isDirectory || !isSamePathOrDescendant(targetCanonical.path, rootCanonical.path)) {
        return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
    }

    val relativeParts = runCatching {
        rootCanonical.toPath().relativize(targetCanonical.toPath()).iterator().asSequence()
            .map { it.toString() }
            .toList()
    }.getOrDefault(emptyList())
    if (relativeParts.size > maxDepth || relativeParts.any { it.isBlank() }) {
        return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = true)
    }

    val fullChain = mutableListOf(root)
    var current = root
    relativeParts.forEach { part ->
        current = File(current, part)
        if (isHidden(current)) return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
        val canonical = runCatching { current.canonicalFile }.getOrNull()
            ?: return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
        if (!isSamePathOrDescendant(canonical.path, rootCanonical.path)) {
            return BoundedFileTreeScan(emptyList(), emptyMap(), truncated = false)
        }
        fullChain.add(current)
    }
    val chain = fullChain.take(maxNodes)
    val nodes = chain.mapIndexed { depth, file -> FileTreeScanNode(file, depth) }
    val children = linkedMapOf<String, List<File>>()
    chain.zipWithNext().forEach { (parent, child) ->
        if (runCatching { parent.canonicalFile.isDirectory }.getOrDefault(false)) {
            children[parent.absolutePath] = listOf(child)
        }
    }
    chain.lastOrNull()?.takeIf { runCatching { it.canonicalFile.isDirectory }.getOrDefault(false) }
        ?.let { children.putIfAbsent(it.absolutePath, emptyList()) }
    return BoundedFileTreeScan(nodes, children, truncated = chain.size < fullChain.size)
}

internal fun shouldPublishFileTreeSnapshot(snapshotVersion: Int, latestVersion: Int): Boolean =
    snapshotVersion == latestVersion
