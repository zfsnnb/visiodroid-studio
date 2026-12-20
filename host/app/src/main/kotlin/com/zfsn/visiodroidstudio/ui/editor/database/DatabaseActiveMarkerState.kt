package com.zfsn.visiodroidstudio.ui.editor.database

internal data class DatabaseActiveMarker(val projectPath: String, val lifecycleTarget: String)

internal object DatabaseActiveMarkerState {
    fun isValid(marker: DatabaseActiveMarker, projectPath: String, activeLifecycleTarget: String?): Boolean =
        marker.projectPath == projectPath &&
            marker.lifecycleTarget.startsWith("mariadb:$projectPath:") &&
            marker.lifecycleTarget == activeLifecycleTarget

    fun lifecycleTarget(projectPath: String, port: Int): String = "mariadb:$projectPath:$port"

    fun encode(marker: DatabaseActiveMarker): String = "${marker.projectPath}\n${marker.lifecycleTarget}\n"

    fun decode(value: String): DatabaseActiveMarker? {
        val lines = value.lineSequence().toList()
        val projectPath = lines.getOrNull(0).orEmpty().trim()
        val lifecycleTarget = lines.getOrNull(1).orEmpty().trim()
        return if (projectPath.isBlank() || lifecycleTarget.isBlank()) null else {
            DatabaseActiveMarker(projectPath, lifecycleTarget)
        }
    }
}
