package com.zfsn.visiodroidstudio

import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ProjectPublicationWorkspace(
    val stagingDirectory: File,
    val finalDirectory: File
)

data class ProjectFileOperationResult(
    val success: Boolean,
    val message: String = ""
)

data class ProjectLayout(
    val projectType: ProjectType,
    val sourcePath: String,
    val entryFileName: String
)

object ProjectPublicationCoordinator {
    private const val STAGING_PREFIX = ".vds-staging-"
    private const val FAILURE_MARKER = ".vds-import-failed"
    private val publicationLocks = ConcurrentHashMap<String, Any>()

    fun createWorkspace(parentDirectory: File, projectName: String): ProjectPublicationWorkspace {
        check(parentDirectory.isDirectory || parentDirectory.mkdirs()) { "无法创建项目根目录" }
        val projectsRoot = parentDirectory.canonicalFile
        check(projectName.isNotBlank() && projectName == projectName.trim()) { "项目名称不能为空或包含首尾空白" }
        check(projectName != "." && projectName != "..") { "项目名称不能是路径标记" }
        check(projectName.none { it == '/' || it == '\\' || it == File.separatorChar }) { "项目名称必须是单一路径段" }
        val finalDirectory = File(projectsRoot, projectName).canonicalFile
        check(finalDirectory.parentFile == projectsRoot) { "项目目录必须位于项目根目录下" }
        check(!finalDirectory.exists()) { "目标项目已存在" }
        val stagingDirectory = File(projectsRoot, "$STAGING_PREFIX${UUID.randomUUID()}")
        check(stagingDirectory.mkdir()) { "无法创建项目暂存目录" }
        return ProjectPublicationWorkspace(stagingDirectory, finalDirectory)
    }

    fun publish(workspace: ProjectPublicationWorkspace): ProjectFileOperationResult {
        val validation = validateCompletedProject(workspace.stagingDirectory)
        if (!validation.success) return validation
        val finalDirectory = workspace.finalDirectory.canonicalFile
        val lock = publicationLocks.computeIfAbsent(finalDirectory.path) { Any() }
        return synchronized(lock) {
            if (finalDirectory.exists()) return@synchronized ProjectFileOperationResult(false, "目标项目已存在")
            try {
                Files.move(workspace.stagingDirectory.toPath(), finalDirectory.toPath())
                ProjectFileOperationResult(true)
            } catch (_: FileAlreadyExistsException) {
                ProjectFileOperationResult(false, "目标项目已存在")
            } catch (error: Exception) {
                ProjectFileOperationResult(false, "无法安全发布项目目录: ${error.message.orEmpty()}")
            }
        }
    }

    fun markFailed(workspace: ProjectPublicationWorkspace, message: String): ProjectFileOperationResult {
        val diagnostic = message.ifBlank { "未知错误" }
        return runCatching { File(workspace.stagingDirectory, FAILURE_MARKER).writeText(diagnostic) }
            .fold(
                onSuccess = { ProjectFileOperationResult(true, diagnostic) },
                onFailure = { ProjectFileOperationResult(false, "写入失败标记失败: ${it.message.orEmpty()}; 原因: $diagnostic") }
            )
    }

    fun detectProjectLayout(projectDir: File): ProjectLayout? {
        detectExplicitProjectLayout(projectDir)?.let { return it }
        if (listOf("AndroidManifest.xml", "app/src/main/AndroidManifest.xml", "build.gradle", "build.gradle.kts")
                .any { File(projectDir, it).isFile }) {
            return ProjectLayout(ProjectType.APK, "", "")
        }
        listOf("package.json", "app/package.json", "server.js", "app.js", "node_modules")
            .firstOrNull { File(projectDir, it).let { marker -> if (it == "node_modules") marker.isDirectory else marker.isFile } }
            ?.let { marker ->
                val sourcePath = if (marker.startsWith("app/")) "app" else ""
                val sourceDir = if (sourcePath.isEmpty()) projectDir else File(projectDir, sourcePath)
                val entry = listOf("server.js", "app.js").firstOrNull { File(sourceDir, it).isFile }
                    ?: if (sourcePath.isEmpty()) "server.js" else ""
                return ProjectLayout(ProjectType.NODEJS, sourcePath, entry)
            }
        listOf("index.php", "src/index.php").firstOrNull { File(projectDir, it).isFile }?.let { path ->
            return ProjectLayout(ProjectType.PHP, path.substringBeforeLast('/', ""), path.substringAfterLast('/'))
        }
        listOf("app/index.html", "www/index.html", "public/index.html", "src/index.html", "web/index.html", "index.html")
            .firstOrNull { File(projectDir, it).isFile }?.let { path ->
                return ProjectLayout(ProjectType.WEB, path.substringBeforeLast('/', ""), path.substringAfterLast('/'))
            }
        return null
    }

    private fun detectExplicitProjectLayout(projectDir: File): ProjectLayout? {
        for (file in listOf(File(projectDir, "project_config.json"), File(projectDir, "project.json"))) {
            val content = runCatching { if (file.isFile) file.readText() else null }.getOrNull() ?: continue
            val typeName = readJsonString(content, "projectType") ?: continue
            val projectType = runCatching { ProjectType.valueOf(typeName.uppercase()) }.getOrNull() ?: continue
            val sourcePath = readJsonString(content, "webSourcePath")
                ?: readJsonString(content, "webSourcePathWv")
                ?: continue
            val entryFileName = readJsonString(content, "entryFileName")
                ?: readJsonString(content, "entryFileNameWv")
                ?: continue
            resolveConfiguredEntry(projectDir, sourcePath, entryFileName) ?: continue
            return ProjectLayout(projectType, sourcePath, entryFileName)
        }
        return null
    }

    private fun resolveConfiguredEntry(projectDir: File, sourcePath: String, entryFileName: String): File? {
        if (sourcePath != sourcePath.trim() || entryFileName != entryFileName.trim()) return null
        if (sourcePath.contains('\\') || entryFileName.contains('\\')) return null
        if (sourcePath.startsWith('/') || Regex("^[A-Za-z]:").containsMatchIn(sourcePath)) return null
        if (entryFileName.isBlank() || entryFileName == "." || entryFileName == "..") return null
        if (entryFileName.contains('/') || File(entryFileName).isAbsolute) return null
        val sourceSegments = sourcePath.split('/').filter { sourcePath.isNotEmpty() }
        if (sourceSegments.any { it.isBlank() || it == "." || it == ".." }) return null
        val root = projectDir.canonicalFile
        val sourceDirectory = if (sourcePath.isEmpty()) root else File(root, sourcePath).canonicalFile
        if (sourceDirectory != root && !sourceDirectory.path.startsWith(root.path + File.separator)) return null
        if (!sourceDirectory.isDirectory) return null
        val entry = File(sourceDirectory, entryFileName).canonicalFile
        if (!entry.path.startsWith(root.path + File.separator) || !entry.isFile) return null
        return entry
    }

    private fun readJsonString(content: String, key: String): String? =
        Regex("\\\"${Regex.escape(key)}\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"")
            .find(content)?.groupValues?.getOrNull(1)

    fun determineProjectType(projectDir: File): ProjectType =
        detectProjectLayout(projectDir)?.projectType ?: ProjectType.APK

    fun isVisibleProjectDirectory(directory: File): Boolean {
        if (!directory.isDirectory || directory.name.startsWith(STAGING_PREFIX) || directory.name.startsWith(".")) return false
        if (File(directory, FAILURE_MARKER).exists()) return false
        return hasValidConfig(directory) || detectProjectLayout(directory) != null
    }

    fun resolveImportChild(destinationDirectory: File, childName: String, stagingRoot: File): File {
        check(childName.isNotBlank() && childName == childName.trim()) { "Provider 子项名称不能为空或包含首尾空白" }
        check(childName != "." && childName != "..") { "Provider 子项名称不能是路径标记" }
        check(childName.none { it == '/' || it == '\\' || it == File.separatorChar }) { "Provider 子项名称必须是单一路径段" }
        val root = stagingRoot.canonicalFile
        val destination = destinationDirectory.canonicalFile
        check(destination == root || destination.path.startsWith(root.path + File.separator)) { "复制目标超出暂存目录" }
        val child = File(destination, childName).canonicalFile
        check(child.parentFile == destination) { "Provider 子项目标超出当前目录" }
        check(child.path.startsWith(root.path + File.separator)) { "Provider 子项目标超出暂存目录" }
        check(!child.exists()) { "Provider 导入目标已存在: $childName" }
        return child
    }

    fun copyDirectory(
        sourceDirectory: File,
        destinationDirectory: File,
        copyFile: (File, File) -> Unit = { source, destination -> source.copyTo(destination) }
    ): ProjectFileOperationResult {
        if (!sourceDirectory.isDirectory) return ProjectFileOperationResult(false, "源目录不可读")
        return try {
            sourceDirectory.listFiles()?.sortedBy { it.name }?.forEach { source ->
                val destination = File(destinationDirectory, source.name)
                check(!destination.exists()) { "Provider 导入目标已存在: ${source.name}" }
                if (source.isDirectory) {
                    check(destination.mkdir()) { "无法创建目录: ${source.name}" }
                    val nested = copyDirectory(source, destination, copyFile)
                    check(nested.success) { nested.message }
                } else {
                    try {
                        copyFile(source, destination)
                    } catch (error: Exception) {
                        error("${source.name}: ${error.message.orEmpty()}")
                    }
                }
            } ?: error("无法读取源目录")
            ProjectFileOperationResult(true)
        } catch (error: Exception) {
            ProjectFileOperationResult(false, "复制失败: ${error.message.orEmpty()}")
        }
    }

    private fun validateCompletedProject(directory: File): ProjectFileOperationResult {
        val missingOrInvalid = listOf("project.json", "project_config.json").firstOrNull { name ->
            !isJsonObjectFile(File(directory, name))
        }
        return if (missingOrInvalid == null) {
            ProjectFileOperationResult(true)
        } else {
            ProjectFileOperationResult(false, "项目配置不完整: $missingOrInvalid")
        }
    }

    private fun hasValidConfig(directory: File): Boolean =
        listOf("project.json", "project_config.json").any { isJsonObjectFile(File(directory, it)) }

    private fun isJsonObjectFile(file: File): Boolean {
        if (!file.isFile) return false
        val content = runCatching { file.readText().trim() }.getOrNull() ?: return false
        return content.startsWith("{") && content.endsWith("}")
    }
}
