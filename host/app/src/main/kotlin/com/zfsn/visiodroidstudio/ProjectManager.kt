package com.zfsn.visiodroidstudio.manager

import android.content.Context
import com.zfsn.visiodroidstudio.EncryptionAlgorithm
import com.zfsn.visiodroidstudio.ProtectionOption
import com.zfsn.visiodroidstudio.ProjectInfo
import com.zfsn.visiodroidstudio.ProjectFileOperationResult
import com.zfsn.visiodroidstudio.ProjectPublicationCoordinator
import com.zfsn.visiodroidstudio.ProjectPublicationWorkspace
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.backup.BackupManager
import com.zfsn.visiodroidstudio.creator.ProjectConfig
import com.zfsn.visiodroidstudio.creator.ProjectCreationResult
import com.zfsn.visiodroidstudio.creator.ProjectCreator
import com.zfsn.visiodroidstudio.utils.Constants
import com.zfsn.visiodroidstudio.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import com.zfsn.visiodroidstudio.ui.screens.canPublishProjectSync

class ProjectManager(private val context: Context) {

    private val projectCreator = ProjectCreator(context)
    private val creationBackupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val projectFileScanner = ProjectFileScanner(MAX_PROJECT_SCAN_NODES)

    private val _projectList = MutableStateFlow<List<ProjectListItem>>(emptyList())
    val projectListFlow: StateFlow<List<ProjectListItem>> = _projectList.asStateFlow()
    private val syncGeneration = AtomicLong(0L)
    private val syncPublishLock = Any()
    private val metadataCache = object : LinkedHashMap<String, CachedProjectMetadata>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedProjectMetadata>?): Boolean =
            size > MAX_METADATA_CACHE_ENTRIES
    }

    private suspend fun scanDisk(
        baseDirectory: String = Constants.DEFAULT_PROJECTS_DIR
    ): List<ProjectListItem> = withContext(Dispatchers.IO) {
        try {
            val baseDir = File(baseDirectory)
            if (!baseDir.exists() || !baseDir.isDirectory) return@withContext emptyList()
            baseDir.listFiles()
                ?.filter { ProjectPublicationCoordinator.isVisibleProjectDirectory(it) }
                ?.map(::projectListItem)
                // 某些文件系统/并发刷新会返回同路径条目，先按路径去重，
                // 避免项目列表用 path 作 key 时触发 Compose 重复 key 崩溃。
                ?.distinctBy { it.path }
                ?.sortedByDescending { it.lastModified }
                ?: emptyList()
        } catch (e: Exception) {
            Logger.e("扫描磁盘失败", e)
            emptyList()
        }
    }

    suspend fun syncLocalProjects(baseDirectory: String = Constants.DEFAULT_PROJECTS_DIR) {
        val requestGeneration = synchronized(syncPublishLock) { syncGeneration.incrementAndGet() }
        val scannedProjects = scanDisk(baseDirectory)
        synchronized(syncPublishLock) {
            if (canPublishProjectSync(requestGeneration, syncGeneration.get())) {
                _projectList.value = scannedProjects
            }
        }
    }

    /**
     * Forces the next project scan to read project metadata from disk.
     * Conversion and external file operations can replace a config without
     * changing its timestamp reliably on all Android file systems.
     */
    fun invalidateAllProjectMetadata() {
        synchronized(metadataCache) {
            metadataCache.clear()
        }
    }

    suspend fun publishProject(projectPath: String) = withContext(Dispatchers.IO) {
        val projectDir = File(projectPath)
        if (!projectDir.isDirectory) return@withContext
        val project = projectListItem(projectDir)
        synchronized(syncPublishLock) {
            syncGeneration.incrementAndGet()
            _projectList.value = upsertProjectListItem(_projectList.value, project)
        }
    }

    fun publishProjectInBackground(projectPath: String) {
        backgroundScope.launch { publishProject(projectPath) }
    }

    suspend fun findFirstEditableFile(projectPath: String): String? = withContext(Dispatchers.IO) {
        projectFileScanner.findFirstFile(File(projectPath))?.absolutePath
    }

    private fun upsertProjectListItem(
        projects: List<ProjectListItem>,
        project: ProjectListItem
    ): List<ProjectListItem> = (projects.filterNot { it.path == project.path } + project)
        .sortedByDescending { it.lastModified }

    /**
     * 更新项目的最后使用时间（打开项目时调用）。
     *
     * 同时将新时间戳写入 project.json 的 "lastModified" 字段，
     * 并立即更新内存中的 _projectList，确保 UI 排序实时反映。
     */
    suspend fun updateProjectLastOpened(projectPath: String) = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val projectDir = File(projectPath)
            if (!projectDir.exists() || !projectDir.isDirectory) return@withContext

            // ── 更新 project.json 中的 lastModified ──────────────────────────────
            for (configFileName in listOf("project.json", "project_config.json")) {
                val configFile = File(projectDir, configFileName)
                if (!configFile.exists()) continue
                try {
                    var content = configFile.readText()
                    // 如果已有 lastModified 字段，则替换其值
                    content = if (content.contains("\"lastModified\"")) {
                        content.replace(
                            Regex("(\"lastModified\"\\s*:\\s*)(\\d+)"),
                            "\$1$now"
                        )
                    } else {
                        // 没有该字段则在 JSON 末尾（最后一个 }）前插入
                        content.trimEnd().removeSuffix("}").trimEnd() +
                            ",\n  \"lastModified\": $now\n}"
                    }
                    configFile.writeText(content)
                } catch (_: Exception) {
                    // 写入失败不影响打开项目流程
                }
            }

            // ── 同步更新内存中的对应条目，让 UI 立即感知变化 ────────────────────
            _projectList.value = _projectList.value.map { item ->
                if (item.path == projectPath) item.copy(lastModified = now) else item
            }
        } catch (e: Exception) {
            Logger.e("更新项目使用时间失败", e)
        }
    }

    suspend fun createProject(projectInfo: ProjectInfo): ProjectCreationResult {
        return withContext(Dispatchers.IO) {
            var workspace: ProjectPublicationWorkspace? = null
            try {
                File(projectInfo.homeDirectory).also { if (!it.exists()) it.mkdirs() }

                val projectConfig = ProjectConfig(
                        appName                           = projectInfo.appName,
                        packageName                       = projectInfo.packageName,
                        versionName                       = projectInfo.versionName,
                        versionCode                       = projectInfo.versionCode,
                        projectType                       = projectInfo.projectType,
                        iconUri                           = projectInfo.iconUri,
                        iconSnapshot                      = projectInfo.iconSnapshot,
                        splashImagePath                   = projectInfo.splashImagePath,
                        splashSnapshot                    = projectInfo.splashSnapshot,
                        homeDirectory                     = projectInfo.homeDirectory,
                        websiteUrl                        = projectInfo.websiteUrl,
                        // ★ FIX：传入打包路径
                        webSourcePath                     = projectInfo.webSourcePath,
                        entryFileName                     = projectInfo.entryFileName,
                        packagingMode                     = projectInfo.packagingMode,
                        resourceMode                      = projectInfo.resourceMode,
                        minSdk                            = projectInfo.minSdk,
                        targetSdk                         = projectInfo.targetSdk,
                        compileSdk                        = projectInfo.compileSdk,
                        // ★ FIX：传入完整保护选项集合（这是唯一真实来源）
                        protectionOptions                 = if (projectInfo.enablePackageProtection) projectInfo.protectionOptions
                            else ProtectionOption.runtimeDetectionOptions(projectInfo.protectionOptions),
                        customDetectList                   = projectInfo.customDetectList,
                        selectedPermissions               = projectInfo.selectedPermissions,
                        securityPolicy                    = projectInfo.securityPolicy,
                        startupPerformanceMode            = projectInfo.startupPerformanceMode.name,
                        enablePackageProtection           = projectInfo.enablePackageProtection,
                        // 以下布尔字段由 ProjectConfig 的显式开关控制
                        enableFullscreenMode              = projectInfo.enableFullscreenMode,
                        enableImmersiveMode               = projectInfo.enableImmersiveMode,
                        enableKeepScreenOn                = projectInfo.enableKeepScreenOn,
                        enableOrientationLock             = projectInfo.enableOrientationLock,
                        selectedOrientation               = projectInfo.selectedOrientation,
                        enablePullToRefresh               = projectInfo.enablePullToRefresh,
                        enableLoadingAnimation            = projectInfo.enableLoadingAnimation,
                        enableCrashReport                 = projectInfo.enableCrashReport,
                        statusBarColor                    = projectInfo.statusBarColor,
                        statusBarAutoAdapt                = projectInfo.statusBarAutoAdapt,
                        statusBarColorSource              = projectInfo.statusBarColorSource,
                        enableCustomSignature             = projectInfo.enableCustomSignature,
                        keystoreFileUri                   = projectInfo.keystoreFileUri,
                        keystoreAlias                     = projectInfo.keystoreAlias,
                        keystoreStorePwd                  = projectInfo.keystoreStorePwd,
                        keystoreKeyPwd                    = projectInfo.keystoreKeyPwd,
                        signingReference                  = projectInfo.signingReference,
                        enableWebViewZoom                 = projectInfo.enableWebViewZoom,
                        enableJavaScript                  = projectInfo.enableJavaScript,
                        enableDomStorage                  = projectInfo.enableDomStorage,
                        enableDatabase                    = projectInfo.enableDatabase,
                        enableGeolocation                 = projectInfo.enableGeolocation,
                        enableCache                       = projectInfo.enableCache,
                        enableCookies                     = projectInfo.enableCookies,
                        enableMixedContent                = projectInfo.enableMixedContent,
                        enableFileAccess                  = projectInfo.enableFileAccess,
                        enableContentAccess               = projectInfo.enableContentAccess,
                        enableFileAccessFromFileURLs      = projectInfo.enableFileAccessFromFileURLs,
                        enableUniversalAccessFromFileURLs = projectInfo.enableUniversalAccessFromFileURLs,
                        selectedUserAgent                 = projectInfo.selectedUserAgent,
                        customUserAgent                   = projectInfo.customUserAgent,
                        enableFullscreenModeWv            = projectInfo.enableFullscreenModeWv,
                        enableImmersiveModeWv             = projectInfo.enableImmersiveModeWv,
                        enableKeepScreenOnWv              = projectInfo.enableKeepScreenOnWv,
                        enableOrientationLockWv           = projectInfo.enableOrientationLockWv,
                        selectedOrientationWv             = projectInfo.selectedOrientationWv,
                        enablePullToRefreshWv             = projectInfo.enablePullToRefreshWv,
                        enableLoadingAnimationWv          = projectInfo.enableLoadingAnimationWv,
                        statusBarColorWv                  = projectInfo.statusBarColorWv,
                        statusBarAutoAdaptWv              = projectInfo.statusBarAutoAdaptWv,
                        statusBarColorSourceWv            = projectInfo.statusBarColorSourceWv,
                        encryptHtml                       = projectInfo.encryptHtml,
                        encryptCss                        = projectInfo.encryptCss,
                        encryptJs                         = projectInfo.encryptJs,
                        obfuscateCode                     = projectInfo.obfuscateCode,
                        encryptStrings                    = projectInfo.encryptStrings,
                        antiDebug                         = projectInfo.antiDebug,
                        selectedEncryptionAlgorithm       = projectInfo.selectedEncryptionAlgorithm
                    )
                workspace = ProjectPublicationCoordinator.createWorkspace(
                    File(projectInfo.homeDirectory),
                    projectInfo.appName
                )
                val activeWorkspace = requireNotNull(workspace)
                val creatorResult = projectCreator.createProject(projectConfig, activeWorkspace.stagingDirectory)

                // 备份属于非关键后处理，避免阻塞创建页退出和结果回传。
                if (creatorResult.success && !creatorResult.projectPath.isNullOrBlank()) {
                    val publication = ProjectPublicationCoordinator.publish(activeWorkspace)
                    if (publication.success) {
                        launchCreationBackup(activeWorkspace.finalDirectory)
                        creatorResult.copy(projectPath = activeWorkspace.finalDirectory.absolutePath)
                    } else {
                        val markerResult = ProjectPublicationCoordinator.markFailed(activeWorkspace, publication.message)
                        ProjectCreationResult(false, creationFailureMessage(publication.message, markerResult), null)
                    }
                } else if (creatorResult.success) {
                    val failure = "项目配置未完整写入"
                    val markerResult = ProjectPublicationCoordinator.markFailed(activeWorkspace, failure)
                    ProjectCreationResult(false, creationFailureMessage(failure, markerResult), null)
                } else {
                    val markerResult = ProjectPublicationCoordinator.markFailed(activeWorkspace, creatorResult.message)
                    creatorResult.copy(message = creationFailureMessage(creatorResult.message, markerResult))
                }
            } catch (e: Exception) {
                Logger.e("创建项目异常", e)
                val markerResult = workspace?.let { ProjectPublicationCoordinator.markFailed(it, e.message.orEmpty()) }
                val message = markerResult?.let { creationFailureMessage(e.message.orEmpty(), it) }
                    ?: "创建失败：${e.message}"
                ProjectCreationResult(success = false, message = message, projectPath = null)
            }
        }
    }

    private fun creationFailureMessage(reason: String, markerResult: ProjectFileOperationResult): String =
        if (markerResult.success) "创建失败：$reason" else "创建失败：$reason；${markerResult.message}"

    private fun launchCreationBackup(projectDir: File) {
        creationBackupScope.launch {
            runCatching { BackupManager.backupProjectCreation(context, projectDir) }
                .onFailure { Logger.e("项目创建后备份失败", it) }
        }
    }

    suspend fun deleteProject(projectPath: String): Boolean {
        val deleted = withContext(Dispatchers.IO) {
            try {
                val dir = File(projectPath)
                if (dir.exists()) dir.deleteRecursively() else true
            } catch (e: Exception) { Logger.e("删除项目失败", e); false }
        }
        if (deleted) _projectList.value = _projectList.value.filter { it.path != projectPath }
        return deleted
    }

    suspend fun initializeProjectDirectory(directoryPath: String = Constants.DEFAULT_PROJECTS_DIR): Boolean =
        withContext(Dispatchers.IO) {
            try { File(directoryPath).also { if (!it.exists()) it.mkdirs() }; true }
            catch (e: Exception) { Logger.e("初始化目录失败", e); false }
        }

    suspend fun getProjectList(baseDirectory: String = Constants.DEFAULT_PROJECTS_DIR): List<ProjectListItem> {
        syncLocalProjects(baseDirectory); return _projectList.value
    }

    suspend fun projectExists(projectName: String, baseDirectory: String = Constants.DEFAULT_PROJECTS_DIR): Boolean =
        withContext(Dispatchers.IO) { File(baseDirectory, projectName).let { it.exists() && it.isDirectory } }

    suspend fun getProjectDetail(projectPath: String): ProjectDetail? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(projectPath)
                if (!dir.exists() || !dir.isDirectory) return@withContext null
                val metadata = readProjectMetadata(dir)
                ProjectDetail(
                    name       = dir.name,
                    path       = projectPath,
                    type       = metadata.projectType ?: determineProjectType(dir),
                    createdAt  = metadata.createTime ?: dir.lastModified(),
                    modifiedAt = metadata.lastModified ?: dir.lastModified(),
                    size       = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                    iconPath   = metadata.iconPath ?: findIconPath(dir)
                )
            } catch (e: Exception) { Logger.e("获取项目详情失败", e); null }
        }

    // ── 内部工具 ──────────────────────────────────────────────────────────────
    private data class ProjectMetadata(
        val name: String? = null,
        val packageName: String? = null,
        val projectType: ProjectType? = null,
        val lastModified: Long? = null,
        val createTime: Long? = null,
        val iconPath: String? = null
    )

    private data class CachedProjectMetadata(
        val configPath: String?,
        val configLastModified: Long,
        val metadata: ProjectMetadata
    )

    private fun projectListItem(projectDir: File): ProjectListItem {
        val metadata = readProjectMetadata(projectDir)
        return ProjectListItem(
            name = metadata.name ?: projectDir.name,
            path = projectDir.absolutePath,
            type = metadata.projectType ?: determineProjectType(projectDir),
            createdAt = metadata.createTime ?: projectDir.lastModified(),
            iconPath = metadata.iconPath ?: findIconPath(projectDir),
            packageName = metadata.packageName.orEmpty(),
            lastModified = metadata.lastModified ?: projectDir.lastModified()
        )
    }

    private fun readProjectMetadata(projectDir: File): ProjectMetadata {
        val configFiles = listOf(File(projectDir, "project.json"), File(projectDir, "project_config.json"))
        val selectedConfig = configFiles.firstOrNull(File::isFile)
        val cached = synchronized(metadataCache) { metadataCache[projectDir.absolutePath] }
        if (cached != null && cached.configPath == selectedConfig?.absolutePath &&
            cached.configLastModified == (selectedConfig?.lastModified() ?: 0L)) {
            return cached.metadata
        }
        for (file in configFiles) {
            if (!file.exists()) continue
            try {
                val content = file.readText()
                val name        = readStringField(content, "appName") ?: readStringField(content, "name")
                val packageName = readStringField(content, "packageName")
                val projectType = readStringField(content, "projectType")?.let {
                    when (it.uppercase()) {
                        "WEB"              -> ProjectType.WEB
                        "APK"              -> ProjectType.APK
                        "PHP"              -> ProjectType.PHP
                        "NODEJS", "NODE" -> ProjectType.NODEJS
                        else               -> null
                    }
                }
                val lastModified = readLongField(content, "lastModified")
                val createTime = readLongField(content, "createTime")
                val iconPath = readStringField(content, "iconPath")?.takeIf { it.isNotBlank() }

                if (name != null || packageName != null || projectType != null ||
                    lastModified != null || createTime != null || iconPath != null) {
                    val metadata = ProjectMetadata(name, packageName, projectType, lastModified, createTime, iconPath)
                    synchronized(metadataCache) {
                        metadataCache[projectDir.absolutePath] = CachedProjectMetadata(
                            file.absolutePath,
                            file.lastModified(),
                            metadata
                        )
                    }
                    return metadata
                }
            } catch (_: Exception) {}
        }
        return ProjectMetadata().also { metadata ->
            synchronized(metadataCache) {
                metadataCache[projectDir.absolutePath] = CachedProjectMetadata(null, 0L, metadata)
            }
        }
    }

    private fun readStringField(content: String, key: String) =
        Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(content)?.groupValues?.getOrNull(1)

    private fun readLongField(content: String, key: String) =
        Regex("\"$key\"\\s*:\\s*(\\d+)").find(content)?.groupValues?.getOrNull(1)?.toLongOrNull()

    private fun findIconPath(projectDir: File): String? {
        val iconDir = File(projectDir, "assets/icon")
        if (iconDir.exists()) {
            val icon = iconDir.listFiles()?.firstOrNull { it.name.startsWith("project_icon_") }
            if (icon != null) return icon.absolutePath
        }
        return listOf(
            File(projectDir, "icon.png"),
            File(projectDir, "project_icon.png"),
            File(projectDir, "assets/icon/icon_default.png"),
            File(projectDir, "assets/icon/icon_default.webp")
        ).firstOrNull { it.exists() }?.absolutePath
    }

    private fun determineProjectType(projectDir: File): ProjectType =
        ProjectPublicationCoordinator.determineProjectType(projectDir)

    private companion object {
        const val MAX_PROJECT_SCAN_NODES = 4_096
        const val MAX_METADATA_CACHE_ENTRIES = 256
    }

}

data class ProjectDetail(
    val name: String, val path: String, val type: ProjectType,
    val createdAt: Long, val modifiedAt: Long, val size: Long,
    val iconPath: String? = null
)