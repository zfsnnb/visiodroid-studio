package com.zfsn.visiodroidstudio.ui.editor.database

internal data class PreviewDatabaseLease(
    val token: Long,
    val projectPath: String,
    val startedDatabase: Boolean,
    val keepConnected: Boolean,
)

internal class PreviewDatabaseCleanupState {
    private val lock = Any()
    private var nextToken = 0L
    private var persistentSessionProjectPath: String? = null
    private val leases = mutableMapOf<Long, PreviewDatabaseLease>()
    private val projects = mutableMapOf<String, ProjectPreviewState>()

    private data class ProjectPreviewState(
        var ownerCount: Int,
        var startedDatabase: Boolean,
    )

    fun registerPersistentSession(projectPath: String) = synchronized(lock) {
        persistentSessionProjectPath = projectPath
    }

    fun clearPersistentSession(projectPath: String? = null) = synchronized(lock) {
        if (projectPath == null || persistentSessionProjectPath == projectPath) {
            persistentSessionProjectPath = null
        }
    }

    fun beginPreviewLease(
        projectPath: String,
        startedDatabase: Boolean,
        keepConnected: Boolean,
    ): PreviewDatabaseLease = synchronized(lock) {
        nextToken += 1
        PreviewDatabaseLease(nextToken, projectPath, startedDatabase, keepConnected).also { lease ->
            leases[lease.token] = lease
            val project = projects[projectPath]
            if (project == null) {
                projects[projectPath] = ProjectPreviewState(1, startedDatabase)
            } else {
                project.ownerCount += 1
                project.startedDatabase = project.startedDatabase || startedDatabase
            }
        }
    }

    fun shouldStopAfterRelease(
        lease: PreviewDatabaseLease,
        activeDatabaseProjectPath: String?,
    ): Boolean = synchronized(lock) {
        if (leases.remove(lease.token) != lease) return@synchronized false
        val project = projects[lease.projectPath] ?: return@synchronized false
        project.ownerCount -= 1
        if (project.ownerCount > 0) return@synchronized false
        projects.remove(lease.projectPath)
        project.startedDatabase &&
            !lease.keepConnected &&
            persistentSessionProjectPath != lease.projectPath &&
            activeDatabaseProjectPath == lease.projectPath
    }

}
