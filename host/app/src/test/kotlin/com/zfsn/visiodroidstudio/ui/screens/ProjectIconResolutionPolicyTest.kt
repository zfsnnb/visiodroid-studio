package com.zfsn.visiodroidstudio.ui.screens

import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.manager.ProjectListItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectIconResolutionPolicyTest {
    private fun project(path: String) = ProjectListItem(
        name = File(path).name,
        path = path,
        type = ProjectType.WEB,
        createdAt = 0L,
        iconPath = null,
        packageName = "",
        lastModified = 0L
    )

    @Test
    fun onlyProjectsWithoutCachedIconsAreResolvedAfterAnIncrementalListUpdate() {
        val projects = listOf(project("/projects/old"), project("/projects/new"))
        val cached = mapOf(
            "/projects/old" to ProjectIconFile(
                file = File("/projects/old/icon.png"),
                memoryCacheKey = "old"
            )
        )

        assertEquals(
            listOf("/projects/new"),
            pathsNeedingProjectIconResolution(projects, cached, forceRefresh = false)
                .map(ProjectListItem::path)
        )
    }

    @Test
    fun explicitIconRefreshResolvesEveryVisibleProject() {
        val projects = listOf(project("/projects/old"), project("/projects/new"))
        val cached = mapOf(
            "/projects/old" to ProjectIconFile(
                file = File("/projects/old/icon.png"),
                memoryCacheKey = "old"
            )
        )

        assertEquals(
            projects.map(ProjectListItem::path),
            pathsNeedingProjectIconResolution(projects, cached, forceRefresh = true)
                .map(ProjectListItem::path)
        )
    }
}
