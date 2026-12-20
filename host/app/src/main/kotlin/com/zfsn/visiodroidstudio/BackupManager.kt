package com.zfsn.visiodroidstudio.backup

import android.content.Context
import com.zfsn.visiodroidstudio.utils.Constants
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository
import com.zfsn.visiodroidstudio.ui.screens.BackupGenerationGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val PREFS_SETTINGS                  = "VisioDroid_Settings_Prefs"
private const val KEY_BACKUP_ENABLED              = "backup_enabled"
private const val KEY_AUTO_BACKUP_ENABLED         = "auto_backup_enabled"
private const val KEY_BACKUP_INTERVAL_MINUTES     = "backup_interval_minutes"
private const val KEY_BACKUP_LAST_TIME            = "backup_last_time"
private const val KEY_BACKUP_DIRECTORY            = "backup_directory"
private const val KEY_BACKUP_FORMAT               = "backup_format"
private const val KEY_BACKUP_SCOPE                = "backup_scope"
private const val KEY_BACKUP_SELECTED_PROJECTS    = "backup_selected_projects"
private const val KEY_BACKUP_ON_CREATE            = "backup_on_create"
private const val KEY_BACKUP_ON_RENAME            = "backup_on_rename"
private const val KEY_BACKUP_MAX_COUNT            = "backup_max_count"
private const val CLOUD_UPLOADS_DIRECTORY          = "CloudUploads"

// 保留枚举作为快捷预设，实际存储仍用 raw minutes
enum class BackupIntervalPreset(val minutes: Int, val label: String) {
    MIN_30(30,   "30 分钟"),
    HOUR_1(60,   "1 小时"),
    HOUR_6(360,  "6 小时"),
    DAY_1(1440,  "24 小时");

    companion object {
        fun fromMinutes(minutes: Int): BackupIntervalPreset? =
            values().firstOrNull { it.minutes == minutes }
    }
}

enum class BackupFormat(val label: String) {
    FOLDER("文件夹"),
    ZIP("压缩包（ZIP）")
}

enum class BackupScope(val label: String) {
    ALL("全部项目"),
    SELECTED("手动选择项目")
}

/** 备份触发原因，用于文件命名 */
enum class BackupTrigger(val tag: String) {
    CREATE("新建"),
    RENAME("重命名"),
    MANUAL("手动"),
    AUTO("自动")
}

data class BackupResult(
    val success: Boolean,
    val message: String,
    val targetPath: String? = null
)

/** 备份文件条目（用于备份列表展示） */
data class BackupEntry(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long
)

object BackupManager {
    private val backupGeneration = BackupGenerationGate()

    private fun settingsPrefs(context: Context) =
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)

    // ── 总开关 ────────────────────────────────────────────────────────────────
    fun isBackupEnabled(context: Context): Boolean =
        settingsPrefs(context).getBoolean(KEY_BACKUP_ENABLED, SettingsDefaults.BACKUP_ENABLED)

    fun setBackupEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean(KEY_BACKUP_ENABLED, enabled) }
        if (!enabled) backupGeneration.invalidate()
    }

    fun resetSettingsDomain(context: Context) {
        backupGeneration.invalidate()
    }

    // ── 自动备份开关 ──────────────────────────────────────────────────────────
    fun isAutoBackupEnabled(context: Context): Boolean =
        settingsPrefs(context).getBoolean(KEY_AUTO_BACKUP_ENABLED, SettingsDefaults.AUTO_BACKUP_ENABLED)

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean(KEY_AUTO_BACKUP_ENABLED, enabled) }
        if (!enabled) backupGeneration.invalidate()
    }

    // ── 源目录 ────────────────────────────────────────────────────────────────
    fun getSourceDirectory(): File = File(Constants.DEFAULT_PROJECTS_DIR)

    // ── 备份目录 ──────────────────────────────────────────────────────────────
    fun getBackupDirectory(context: Context): File {
        val prefs = settingsPrefs(context)
        val savedPath = prefs.getString(KEY_BACKUP_DIRECTORY, null)
        return if (!savedPath.isNullOrBlank()) {
            File(savedPath)
        } else {
            val source = getSourceDirectory()
            val parent = source.parentFile ?: context.filesDir
            File(parent, "VisioDroid_Backups")
        }
    }

    fun setBackupDirectory(context: Context, path: String) {
        SettingsRepository.edit(context) { putString(KEY_BACKUP_DIRECTORY, path) }
    }

    // ── 自动备份间隔 ──────────────────────────────────────────────────────────
    fun getBackupIntervalMinutes(context: Context): Int =
        settingsPrefs(context).getInt(KEY_BACKUP_INTERVAL_MINUTES, SettingsDefaults.BACKUP_INTERVAL_MINUTES)

    fun setBackupIntervalMinutes(context: Context, minutes: Int) {
        SettingsRepository.edit(context) { putInt(KEY_BACKUP_INTERVAL_MINUTES, minutes.coerceAtLeast(1)) }
    }

    // ── 备份格式 ──────────────────────────────────────────────────────────────
    fun getBackupFormat(context: Context): BackupFormat {
        val name = settingsPrefs(context).getString(KEY_BACKUP_FORMAT, SettingsDefaults.BACKUP_FORMAT.name)
        return try { BackupFormat.valueOf(name ?: SettingsDefaults.BACKUP_FORMAT.name) } catch (_: Exception) { SettingsDefaults.BACKUP_FORMAT }
    }

    fun setBackupFormat(context: Context, format: BackupFormat) {
        SettingsRepository.edit(context) { putString(KEY_BACKUP_FORMAT, format.name) }
    }

    // ── 自动备份范围 ──────────────────────────────────────────────────────────
    fun getBackupScope(context: Context): BackupScope {
        val name = settingsPrefs(context).getString(KEY_BACKUP_SCOPE, SettingsDefaults.BACKUP_SCOPE.name)
        return try { BackupScope.valueOf(name ?: SettingsDefaults.BACKUP_SCOPE.name) } catch (_: Exception) { SettingsDefaults.BACKUP_SCOPE }
    }

    fun setBackupScope(context: Context, scope: BackupScope) {
        SettingsRepository.edit(context) { putString(KEY_BACKUP_SCOPE, scope.name) }
    }

    // ── 已选项目 ──────────────────────────────────────────────────────────────
    fun getSelectedBackupProjects(context: Context): Set<String> =
        settingsPrefs(context).getStringSet(KEY_BACKUP_SELECTED_PROJECTS, emptySet()) ?: emptySet()

    fun setSelectedBackupProjects(context: Context, projects: Set<String>) {
        SettingsRepository.edit(context) { putStringSet(KEY_BACKUP_SELECTED_PROJECTS, projects) }
    }

    // ── 创建时备份开关 ────────────────────────────────────────────────────────
    fun isBackupOnCreateEnabled(context: Context): Boolean =
        settingsPrefs(context).getBoolean(KEY_BACKUP_ON_CREATE, true)

    fun setBackupOnCreateEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean(KEY_BACKUP_ON_CREATE, enabled) }
    }

    // ── 重命名时备份开关 ──────────────────────────────────────────────────────
    fun isBackupOnRenameEnabled(context: Context): Boolean =
        settingsPrefs(context).getBoolean(KEY_BACKUP_ON_RENAME, false)

    fun setBackupOnRenameEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.edit(context) { putBoolean(KEY_BACKUP_ON_RENAME, enabled) }
    }

    // ── 最大备份保留数量 ──────────────────────────────────────────────────────
    // 0 表示不限制
    fun getMaxBackupCount(context: Context): Int =
        settingsPrefs(context).getInt(KEY_BACKUP_MAX_COUNT, 10)

    fun setMaxBackupCount(context: Context, count: Int) {
        SettingsRepository.edit(context) { putInt(KEY_BACKUP_MAX_COUNT, count.coerceAtLeast(0)) }
    }

    // ── 列出所有备份条目（按时间降序）────────────────────────────────────────
    fun listBackups(context: Context): List<BackupEntry> {
        val backupRoot = getBackupDirectory(context)
        if (!backupRoot.exists() || !backupRoot.isDirectory) return emptyList()
        return backupRoot.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip") || it.isDirectory }
            ?.map { file ->
                BackupEntry(
                    file         = file,
                    name         = file.name,
                    sizeBytes    = if (file.isDirectory) file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                   else file.length(),
                    lastModified = file.lastModified()
                )
            }
            ?.sortedByDescending { it.lastModified }
            ?: emptyList()
    }

    // ── 删除指定备份文件 ──────────────────────────────────────────────────────
    suspend fun deleteBackup(entry: BackupEntry): BackupResult = withContext(Dispatchers.IO) {
        return@withContext try {
            val deleted = if (entry.file.isDirectory) entry.file.deleteRecursively()
                          else entry.file.delete()
            if (deleted) BackupResult(true, "备份已删除：${entry.name}")
            else BackupResult(false, "删除失败：${entry.name}")
        } catch (e: Exception) {
            BackupResult(false, "删除异常：${e.message}")
        }
    }

    // ── 获取备份目录总占用大小（字节）────────────────────────────────────────
    fun getBackupTotalSize(context: Context): Long {
        val backupRoot = getBackupDirectory(context)
        if (!backupRoot.exists()) return 0L
        return backupRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    // ── 上次备份时间 ──────────────────────────────────────────────────────────
    fun getLastBackupTime(context: Context): Long =
        settingsPrefs(context).getLong(KEY_BACKUP_LAST_TIME, 0L)

    // ── 创建项目时自动备份 ────────────────────────────────────────────────────
    suspend fun backupProjectCreation(context: Context, projectDir: File): BackupResult {
        return withContext(Dispatchers.IO) {
            if (!isBackupEnabled(context)) return@withContext BackupResult(false, "备份总开关已关闭")
            if (!isBackupOnCreateEnabled(context)) return@withContext BackupResult(false, "创建时备份已关闭")
            if (!projectDir.exists() || !projectDir.isDirectory) {
                return@withContext BackupResult(false, "项目目录不存在")
            }
            backupSingleProject(context, projectDir, BackupTrigger.CREATE)
        }
    }

    // ── 重命名项目前备份（可选）──────────────────────────────────────────────
    suspend fun backupProjectBeforeRename(context: Context, projectDir: File): BackupResult {
        return withContext(Dispatchers.IO) {
            if (!isBackupEnabled(context)) return@withContext BackupResult(false, "备份总开关已关闭")
            if (!isBackupOnRenameEnabled(context)) return@withContext BackupResult(false, "重命名时备份已关闭")
            if (!projectDir.exists() || !projectDir.isDirectory) {
                return@withContext BackupResult(false, "项目目录不存在")
            }
            backupSingleProject(context, projectDir, BackupTrigger.RENAME)
        }
    }

    // ── 内部：备份单个项目 ────────────────────────────────────────────────────
    private suspend fun backupSingleProject(
        context: Context,
        projectDir: File,
        trigger: BackupTrigger
    ): BackupResult {
        val generation = backupGeneration.snapshot()
        ensureBackupActive(generation)
        val backupRoot = getBackupDirectory(context)
        if (!backupRoot.exists()) backupRoot.mkdirs()

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val target = File(backupRoot, "${projectDir.name}_${trigger.tag}_$stamp.zip")
        return try {
            createZipBackup(listOf(projectDir), target, generation)
            // 创建/重命名触发的备份也受最大数量限制管理
            if (!backupGeneration.writeIfCurrent(generation) {
                    pruneOldBackupsForProject(context, projectDir.name, backupRoot)
                }) {
                throw CancellationException("backup settings changed")
            }
            BackupResult(true, "${trigger.tag}备份成功：${target.name}", target.absolutePath)
        } catch (cancelled: CancellationException) {
            BackupResult(false, "${trigger.tag}备份已取消")
        } catch (e: Exception) {
            BackupResult(false, "${trigger.tag}备份失败：${e.message}")
        }
    }

    // ── 定时自动备份 ──────────────────────────────────────────────────────────
    suspend fun maybeRunScheduledBackup(context: Context): BackupResult? {
        return withContext(Dispatchers.IO) {
            val prefs = settingsPrefs(context)
            if (!prefs.getBoolean(KEY_BACKUP_ENABLED, false)) return@withContext null
            if (!prefs.getBoolean(KEY_AUTO_BACKUP_ENABLED, SettingsDefaults.AUTO_BACKUP_ENABLED)) return@withContext null

            val intervalMinutes = prefs.getInt(KEY_BACKUP_INTERVAL_MINUTES, SettingsDefaults.BACKUP_INTERVAL_MINUTES)
            val lastBackup = prefs.getLong(KEY_BACKUP_LAST_TIME, 0L)
            val now = System.currentTimeMillis()
            val intervalMs = intervalMinutes * 60L * 1000L
            if (lastBackup > 0 && now - lastBackup < intervalMs) return@withContext null

            val selected = when (getBackupScope(context)) {
                BackupScope.SELECTED -> getSelectedBackupProjects(context).also {
                    if (it.isEmpty()) return@withContext BackupResult(false, "自动备份未选择项目")
                }
                BackupScope.ALL -> null
            }
            val localResult = performBackupInternal(
                context,
                updateLastTime = true,
                targetProjects = selected,
                trigger = BackupTrigger.AUTO
            )
            if (!localResult.success || !CloudBackupManager.load(context).enabled) {
                return@withContext localResult
            }
            val cloudResult = CloudBackupManager.backupAndUpload(context, selected)
            BackupResult(
                success = cloudResult.success,
                message = if (cloudResult.success) {
                    "${localResult.message}；${cloudResult.message}"
                } else {
                    "${localResult.message}；云端上传失败：${cloudResult.message}"
                },
                targetPath = localResult.targetPath
            )
        }
    }

    // ── 立即手动备份 ──────────────────────────────────────────────────────────
    suspend fun performBackupNow(context: Context, targetProjects: Set<String>? = null): BackupResult {
        return withContext(Dispatchers.IO) {
            performBackupInternal(
                context,
                updateLastTime = true,
                targetProjects = targetProjects?.takeIf { it.isNotEmpty() },
                trigger = BackupTrigger.MANUAL
            )
        }
    }

    // ── 内部执行备份 ──────────────────────────────────────────────────────────
    private suspend fun performBackupInternal(
        context: Context,
        updateLastTime: Boolean,
        targetProjects: Set<String>?,
        trigger: BackupTrigger = BackupTrigger.MANUAL
    ): BackupResult {
        val generation = backupGeneration.snapshot()
        ensureBackupActive(generation)
        val source = getSourceDirectory()
        if (!source.exists() || !source.isDirectory) {
            return BackupResult(false, "源项目目录不存在")
        }

        val dirsToBackup = if (targetProjects == null) {
            source.listFiles()?.filter { it.isDirectory } ?: emptyList()
        } else {
            source.listFiles()?.filter { it.isDirectory && targetProjects.contains(it.name) } ?: emptyList()
        }

        if (dirsToBackup.isEmpty()) {
            return BackupResult(false, "没有找到需要备份的项目")
        }

        val backupRoot = getBackupDirectory(context)
        if (!backupRoot.exists()) backupRoot.mkdirs()

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val format = getBackupFormat(context)

        return try {
            ensureBackupActive(generation)
            val result = when (format) {
                BackupFormat.FOLDER -> {
                    val target = File(backupRoot, "${trigger.tag}_$stamp")
                    if (target.exists()) target.deleteRecursively()
                    target.mkdirs()
                    dirsToBackup.forEach { projectDir ->
                        copyDirectoryCancellable(projectDir, File(target, projectDir.name), generation)
                    }
                    if (updateLastTime && !writeLastBackupTimeIfCurrent(context, generation)) {
                        throw CancellationException("backup settings changed")
                    }
                    BackupResult(true, "备份完成：${target.name}", target.absolutePath)
                }
                BackupFormat.ZIP -> {
                    val target = File(backupRoot, "${trigger.tag}_$stamp.zip")
                    createZipBackup(dirsToBackup, target, generation)
                    if (updateLastTime && !writeLastBackupTimeIfCurrent(context, generation)) {
                        throw CancellationException("backup settings changed")
                    }
                    BackupResult(true, "备份完成：${target.name}", target.absolutePath)
                }
            }
            // 执行备份数量清理
            if (!backupGeneration.writeIfCurrent(generation) { pruneOldBackups(context, backupRoot) }) {
                throw CancellationException("backup settings changed")
            }
            result
        } catch (cancelled: CancellationException) {
            BackupResult(false, "备份已取消")
        } catch (e: Exception) {
            BackupResult(false, "备份失败：${e.message}")
        }
    }

    private suspend fun ensureBackupActive(generation: Long) {
        coroutineContext.ensureActive()
        if (!backupGeneration.isCurrent(generation)) throw CancellationException("backup settings changed")
    }

    private suspend fun copyDirectoryCancellable(source: File, target: File, generation: Long) {
        source.walkTopDown().forEach { file ->
            ensureBackupActive(generation)
            val relative = source.toPath().relativize(file.toPath()).toString()
            val destination = if (relative.isEmpty()) target else File(target, relative)
            if (file.isDirectory) {
                destination.mkdirs()
            } else {
                destination.parentFile?.mkdirs()
                FileInputStream(file).use { input ->
                    FileOutputStream(destination).use { output -> copyCancellable(input, output, generation) }
                }
            }
        }
    }

    private suspend fun copyCancellable(input: java.io.InputStream, output: java.io.OutputStream, generation: Long) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            ensureBackupActive(generation)
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
        }
    }

    // ── 清理超出最大数量的旧备份（按修改时间升序删除最旧的）────────────────
    private fun pruneOldBackups(context: Context, backupRoot: File) {
        val maxCount = getMaxBackupCount(context)
        if (maxCount <= 0) return  // 0 = 不限制
        val allEntries = backupRoot.listFiles()
            ?.filter { it.name != CLOUD_UPLOADS_DIRECTORY && (it.isFile && it.name.endsWith(".zip") || it.isDirectory) }
            ?.sortedBy { it.lastModified() }
            ?: return
        if (allEntries.size <= maxCount) return
        val toDelete = allEntries.take(allEntries.size - maxCount)
        toDelete.forEach { file ->
            try {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            } catch (_: Exception) {}
        }
    }

    // ── 清理某个项目的单独备份（创建/重命名触发的）──────────────────────────
    private fun pruneOldBackupsForProject(context: Context, projectName: String, backupRoot: File) {
        val maxCount = getMaxBackupCount(context)
        if (maxCount <= 0) return
        // 只清理以该项目名开头的备份，不影响全局备份
        val projectBackups = backupRoot.listFiles()
            ?.filter { it.isFile && it.name.startsWith("${projectName}_") && it.name.endsWith(".zip") }
            ?.sortedBy { it.lastModified() }
            ?: return
        if (projectBackups.size <= maxCount) return
        val toDelete = projectBackups.take(projectBackups.size - maxCount)
        toDelete.forEach { file ->
            try { file.delete() } catch (_: Exception) {}
        }
    }

    private fun writeLastBackupTimeIfCurrent(context: Context, generation: Long): Boolean =
        backupGeneration.writeIfCurrent(generation) {
            SettingsRepository.edit(context) { putLong(KEY_BACKUP_LAST_TIME, System.currentTimeMillis()) }
        }

    internal fun createZipBackup(sourceDirs: List<File>, targetZip: File) {
        ZipOutputStream(FileOutputStream(targetZip)).use { zip ->
            sourceDirs.forEach { projectDir ->
                projectDir.walkTopDown().forEach { file ->
                    val relativePath = projectDir.toPath().relativize(file.toPath()).toString().replace('\\', '/')
                    val entryName = if (relativePath.isEmpty()) projectDir.name
                    else "${projectDir.name}/$relativePath"

                    if (file.isDirectory) {
                        if (relativePath.isNotEmpty()) {
                            zip.putNextEntry(ZipEntry("$entryName/"))
                            zip.closeEntry()
                        }
                    } else {
                        zip.putNextEntry(ZipEntry(entryName))
                        FileInputStream(file).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    private suspend fun createZipBackup(sourceDirs: List<File>, targetZip: File, generation: Long) {
        ZipOutputStream(FileOutputStream(targetZip)).use { zip ->
            sourceDirs.forEach { projectDir ->
                projectDir.walkTopDown().forEach { file ->
                    ensureBackupActive(generation)
                    val relativePath = projectDir.toPath().relativize(file.toPath()).toString().replace('\\', '/')
                    val entryName = if (relativePath.isEmpty()) projectDir.name else "${projectDir.name}/$relativePath"
                    if (file.isDirectory) {
                        zip.putNextEntry(ZipEntry("$entryName/"))
                        zip.closeEntry()
                    } else {
                        zip.putNextEntry(ZipEntry(entryName))
                        FileInputStream(file).use { input -> copyCancellable(input, zip, generation) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    // ── 工具：格式化文件大小 ──────────────────────────────────────────────────
    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L              -> "$bytes B"
        bytes < 1024L * 1024L      -> "%.1f KB".format(bytes / 1024f)
        bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
        else                       -> "%.2f GB".format(bytes / (1024f * 1024f * 1024f))
    }
}
