package com.zfsn.visiodroidstudio.mcp

import com.zfsn.visiodroidstudio.ProjectPublicationCoordinator
import java.io.File
import java.nio.file.Files

data class McpAuthorizedProject(val root: File) {
    companion object {
        fun authorize(projectPath: String, projectsDirectory: File): McpAuthorizedProject {
            val projectsRoot = projectsDirectory.canonicalFile
            val requested = File(projectPath).absoluteFile
            rejectSymbolicLinks(requested)
            val project = requested.canonicalFile
            if (
                project.parentFile != projectsRoot ||
                !project.isDirectory ||
                !ProjectPublicationCoordinator.isVisibleProjectDirectory(project)
            ) {
                throw McpWorkspaceException("project_not_authorized", "项目不在授权集合中")
            }
            return McpAuthorizedProject(project)
        }

        private fun rejectSymbolicLinks(file: File) {
            var current: File? = file
            while (current != null) {
                if (Files.isSymbolicLink(current.toPath())) {
                    throw McpWorkspaceException("symbolic_link", "符号链接不可作为授权项目")
                }
                current = current.parentFile
            }
        }
    }
}
