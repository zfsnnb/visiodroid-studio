package com.zfsn.visiodroidstudio.ui.editor

import java.io.File

internal const val MAX_RESTORED_EDITOR_TABS = 32
private const val MAX_INITIAL_FILE_SCAN_NODES = 256
private const val MAX_INITIAL_FILE_SCAN_DEPTH = 4

internal data class EditorSessionSkeleton(
    val currentFile: File,
    val tabs: List<File>,
    val sessionReady: Boolean = false,
    val isEmpty: Boolean = false
)

internal fun restoreEditorSessionSkeleton(
    projectDir: File,
    startFile: File,
    restoredPath: String,
    persistedPaths: List<String>
): EditorSessionSkeleton {
    val canonicalProject = runCatching { projectDir.canonicalFile }.getOrDefault(projectDir.absoluteFile)

    fun existingProjectFile(path: String): File? = path.takeIf(String::isNotBlank)
        ?.let(::File)
        ?.let { canonicalProjectFile(it, canonicalProject) }

    val currentFile = existingProjectFile(restoredPath)
        ?: existingProjectFile(startFile.absolutePath)
        ?: preferredInitialFile(canonicalProject.absolutePath, startFile.absolutePath)
        ?: return EditorSessionSkeleton(
            currentFile = File(canonicalProject, ".vds-empty-session"),
            tabs = emptyList(),
            sessionReady = true,
            isEmpty = true
        )
    val tabs = buildList {
        add(currentFile)
        persistedPaths.asSequence()
            .take(MAX_RESTORED_EDITOR_TABS - 1)
            .mapNotNull(::existingProjectFile)
            .forEach(::add)
    }.distinctBy(File::getAbsolutePath)

    return EditorSessionSkeleton(currentFile = currentFile, tabs = tabs)
}

internal fun preferredInitialFile(projectPath: String, initialFilePath: String): File? {
    val projectDir = runCatching { File(projectPath).canonicalFile }.getOrDefault(File(projectPath).absoluteFile)
    val preferredCandidates = listOf(
        "index.html",
        "index.htm",
        "assets/index.html",
        "app/src/main/assets/index.html"
    ).map { path -> File(projectDir, path) } + File(initialFilePath)
    preferredCandidates.firstNotNullOfOrNull { candidate ->
        canonicalProjectFile(candidate, projectDir)
    }?.let { return it }

    return projectDir.walkTopDown()
        .onEnter { file ->
            val name = file.name
            name !in IGNORED_SCAN_DIRECTORIES && !name.startsWith(".")
        }
        .maxDepth(MAX_INITIAL_FILE_SCAN_DEPTH)
        .take(MAX_INITIAL_FILE_SCAN_NODES)
        .mapNotNull { canonicalProjectFile(it, projectDir) }
        .firstOrNull()
}

private val IGNORED_SCAN_DIRECTORIES = setOf(
    "node_modules",
    "build",
    "dist",
    ".git",
    ".gradle",
    ".idea",
    ".vds",
)

private fun canonicalProjectFile(candidate: File, canonicalProject: File): File? {
    val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    return canonical.takeIf {
        it.isFile && isCanonicalSamePathOrDescendant(it, canonicalProject)
    }
}
