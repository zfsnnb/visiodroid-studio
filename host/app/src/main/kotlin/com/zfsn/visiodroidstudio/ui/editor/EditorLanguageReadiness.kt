package com.zfsn.visiodroidstudio.ui.editor

internal enum class EditorLanguageStatus {
    PENDING,
    HIGHLIGHTED,
    PLAIN_TEXT
}

internal fun migrateEditorPath(path: String, oldPath: String, newPath: String): String = when {
    path == oldPath -> newPath
    path.startsWith("$oldPath/") -> newPath + path.removePrefix(oldPath)
    else -> path
}

internal fun <E, V> publishCurrentEditorPathState(
    states: MutableMap<String, V>,
    editorPaths: Map<E, String>,
    editor: E,
    value: V,
    editorOf: (V) -> E
): String? {
    val currentPath = editorPaths[editor] ?: return null
    val iterator = states.entries.iterator()
    while (iterator.hasNext()) {
        val entry = iterator.next()
        if (entry.key != currentPath && editorOf(entry.value) === editor) iterator.remove()
    }
    states[currentPath] = value
    return currentPath
}

internal fun editorTextCanBeRevealed(
    sessionReady: Boolean,
    currentEditorIdentity: Any?,
    boundEditorIdentity: Any?,
    languageStatus: EditorLanguageStatus
): Boolean = sessionReady &&
    currentEditorIdentity != null &&
    currentEditorIdentity === boundEditorIdentity &&
    languageStatus != EditorLanguageStatus.PENDING
