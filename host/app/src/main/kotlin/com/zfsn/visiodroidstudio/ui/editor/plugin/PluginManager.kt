package com.zfsn.visiodroidstudio.ui.editor.plugin

import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

private const val TAG = "PluginManager"
private const val PLUGIN_PREFS_NAME = "VisioDroid_Plugin_Prefs"
private const val KEY_DISABLED_PLUGINS = "disabled_plugins"
private const val PLUGIN_ROOT_DIR_NAME = ".plugins"

internal data class PluginRuntime(
    val manifest: PluginManifest,
    val projectDir: File,
    val session: RhinoSession,
    val topBarActions: MutableList<PluginTopBarAction> = mutableListOf(),
    val overflowMenuItems: MutableList<PluginOverflowMenuItem> = mutableListOf(),
    val editorBanners: MutableList<PluginEditorBanner> = mutableListOf(),
    val uiSlots: MutableList<PluginUiSlot> = mutableListOf(),
    val commands: MutableList<PluginRuntimeCommand> = mutableListOf(),
    val sidebars: MutableList<PluginRuntimeSidebar> = mutableListOf(),
    val statusBarItems: MutableList<PluginStatusBarItem> = mutableListOf(),
    val symbolKeys: MutableList<PluginSymbolKey> = mutableListOf(),
    val fabActions: MutableList<PluginFabAction> = mutableListOf(),
    val breadcrumbBadges: MutableList<PluginBreadcrumbBadge> = mutableListOf(),
    val editorNotices: MutableList<PluginEditorNotice> = mutableListOf(),
    val contextActions: MutableList<PluginContextAction> = mutableListOf(),
    val quickTasks: MutableList<PluginQuickTask> = mutableListOf(),
    val contributions: MutableList<PluginContribution> = mutableListOf()
)

data class PluginInstallResult(
    val success: Boolean,
    val message: String,
    val pluginId: String? = null
)

object PluginManager {
    private val runtimes = linkedMapOf<String, PluginRuntime>()

    val loadedPlugins = mutableStateListOf<PluginLoadedState>()
    val commands = mutableStateListOf<PluginRuntimeCommand>()
    val sidebars = mutableStateListOf<PluginRuntimeSidebar>()
    val topBarActions = mutableStateListOf<PluginTopBarAction>()
    val overflowMenuItems = mutableStateListOf<PluginOverflowMenuItem>()
    val editorBanners = mutableStateListOf<PluginEditorBanner>()
    val uiSlots = mutableStateListOf<PluginUiSlot>()
    val statusBarItems = mutableStateListOf<PluginStatusBarItem>()
    val symbolKeys = mutableStateListOf<PluginSymbolKey>()
    val fabActions = mutableStateListOf<PluginFabAction>()
    val breadcrumbBadges = mutableStateListOf<PluginBreadcrumbBadge>()
    val editorNotices = mutableStateListOf<PluginEditorNotice>()
    val contextActions = mutableStateListOf<PluginContextAction>()
    val quickTasks = mutableStateListOf<PluginQuickTask>()
    val contributions = mutableStateListOf<PluginContribution>()
    val loadErrors = mutableStateListOf<String>()

    @Volatile private var appContext: Context? = null
    @Volatile private var currentProjectDir: File? = null

    /** 当前项目根目录，插件中心据此安装官方插件。 */
    val projectDir: File? get() = currentProjectDir

    /** 由编辑器页面注册；插件 API 通过它读写当前文档。 */
    @Volatile
    var editorHost: PluginEditorHost? = null

    /**
     * 全局插件目录：放在应用私有目录而不是项目里，因此在任何项目打开时都能加载。
     */
    fun globalPluginRoot(context: Context): File =
        File(context.applicationContext.filesDir, PLUGIN_ROOT_DIR_NAME)

    suspend fun loadProject(context: Context, projectDir: File) {
        appContext = context.applicationContext
        currentProjectDir = projectDir
        val snapshot = withContext(Dispatchers.IO) {
            scanProjectPlugins(projectDir)
        }
        applySnapshot(snapshot)
    }

    suspend fun refreshCurrentProject() {
        val ctx = appContext ?: return
        val projectDir = currentProjectDir ?: return
        loadProject(ctx, projectDir)
    }

    /**
     * 安装随 APK 打包的官方插件：把 assets/plugins/<id>/ 完整复制到目标作用域目录。
     * 默认装到全局目录，装一次所有项目都能用；也可以指定只装到当前项目。
     */
    suspend fun installBundledPlugin(
        context: Context,
        projectDir: File,
        pluginId: String,
        scope: PluginScope = PluginScope.GLOBAL
    ): PluginInstallResult =
        withContext(Dispatchers.IO) {
            val assetRoot = "plugins/$pluginId"
            val assets = context.assets
            val assetPaths = runCatching { collectAssetFiles(assets, assetRoot) }.getOrNull()
            if (assetPaths.isNullOrEmpty()) {
                return@withContext PluginInstallResult(false, "未找到内置插件：$pluginId")
            }
            val stagingDir = createTempInstallDir(context, "bundled")
            try {
                assetPaths.forEach { relative ->
                    val target = File(stagingDir, relative)
                    target.parentFile?.mkdirs()
                    assets.open("$assetRoot/$relative").use { input ->
                        FileOutputStream(target).use(input::copyTo)
                    }
                }
                val manifestFile = File(stagingDir, "plugin.json")
                if (!manifestFile.isFile) {
                    return@withContext PluginInstallResult(false, "内置插件缺少 plugin.json")
                }
                val manifest = parseManifest(manifestFile)
                installPluginRoot(context, projectDir, stagingDir, manifest, scope)
            } catch (e: Exception) {
                Log.e(TAG, "安装内置插件失败: $pluginId", e)
                PluginInstallResult(false, "安装失败：${e.message ?: e.javaClass.simpleName}")
            } finally {
                stagingDir.deleteRecursively()
            }
        }

    private fun collectAssetFiles(assets: AssetManager, root: String): List<String> {
        val result = mutableListOf<String>()
        fun walk(prefix: String, relative: String) {
            val children = assets.list(prefix).orEmpty()
            if (children.isEmpty()) {
                if (relative.isNotBlank()) result += relative
                return
            }
            children.forEach { child ->
                val childRelative = if (relative.isBlank()) child else "$relative/$child"
                walk("$prefix/$child", childRelative)
            }
        }
        walk(root, "")
        return result
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        val ctx = appContext ?: return
        withContext(Dispatchers.IO) {
            val prefs = ctx.getSharedPreferences(PLUGIN_PREFS_NAME, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_DISABLED_PLUGINS, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (enabled) {
                current.remove(pluginId)
            } else {
                current.add(pluginId)
            }
            prefs.edit().putStringSet(KEY_DISABLED_PLUGINS, current).apply()
        }
        refreshCurrentProject()
    }

    suspend fun importPluginZip(
        context: Context,
        projectDir: File,
        archiveUri: Uri,
        scope: PluginScope = PluginScope.GLOBAL
    ): PluginInstallResult =
        withContext(Dispatchers.IO) {
            val stagingDir = createTempInstallDir(context, "zip")
            try {
                val extractDir = File(stagingDir, "extract").apply { mkdirs() }
                extractZip(context, archiveUri, extractDir)
                val pluginRoot = findPluginRoot(extractDir)
                    ?: return@withContext PluginInstallResult(false, "压缩包里没有找到 plugin.json，请确认导出的插件目录结构正确。")
                val manifest = parseManifest(File(pluginRoot, "plugin.json"))
                installPluginRoot(context, projectDir, pluginRoot, manifest, scope)
            } catch (e: Exception) {
                Log.e(TAG, "导入插件压缩包失败", e)
                PluginInstallResult(false, "导入失败: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                stagingDir.deleteRecursively()
            }
        }

    suspend fun importPluginFolder(
        context: Context,
        projectDir: File,
        treeUri: Uri,
        scope: PluginScope = PluginScope.GLOBAL
    ): PluginInstallResult =
        withContext(Dispatchers.IO) {
            val stagingDir = createTempInstallDir(context, "folder")
            try {
                val copiedRoot = File(stagingDir, "tree").apply { mkdirs() }
                if (!copyDocumentTree(context, treeUri, copiedRoot)) {
                    return@withContext PluginInstallResult(false, "无法读取所选文件夹。")
                }
                val pluginRoot = findPluginRoot(copiedRoot)
                    ?: return@withContext PluginInstallResult(false, "所选文件夹里没有找到 plugin.json，请选择插件根目录。")
                val manifest = parseManifest(File(pluginRoot, "plugin.json"))
                installPluginRoot(context, projectDir, pluginRoot, manifest, scope)
            } catch (e: Exception) {
                Log.e(TAG, "导入插件文件夹失败", e)
                PluginInstallResult(false, "导入失败: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                stagingDir.deleteRecursively()
            }
        }

    suspend fun invokeTopBarAction(action: PluginTopBarAction) {
        invokeCallback(action.pluginId, action.callbackName)
    }

    suspend fun invokeOverflowMenuItem(item: PluginOverflowMenuItem) {
        invokeCallback(item.pluginId, item.callbackName)
    }

    suspend fun invokeBannerAction(banner: PluginEditorBanner) {
        invokeCallback(banner.pluginId, banner.callbackName)
    }

    suspend fun invokeUiSlot(slot: PluginUiSlot) {
        invokeCallback(slot.pluginId, slot.callbackName)
    }

    suspend fun invokeStatusBarItem(item: PluginStatusBarItem) {
        invokeCallback(item.pluginId, item.callbackName)
    }

    suspend fun invokeFabAction(action: PluginFabAction) {
        invokeCallback(action.pluginId, action.callbackName)
    }

    suspend fun invokeBreadcrumbBadge(badge: PluginBreadcrumbBadge) {
        invokeCallback(badge.pluginId, badge.callbackName)
    }

    suspend fun invokeSidebar(sidebar: PluginRuntimeSidebar) {
        invokeCallback(sidebar.pluginId, sidebar.callbackName)
    }

    suspend fun executeCommand(command: PluginRuntimeCommand) {
        invokeCallback(command.pluginId, command.callbackName)
    }

    suspend fun executeCommand(pluginId: String, commandId: String) {
        val runtime = runtimes[pluginId] ?: return
        val command = runtime.commands.firstOrNull { it.id == commandId } ?: return
        invokeCallback(runtime.manifest.id, command.callbackName)
    }

    suspend fun invokeEditorNotice(notice: PluginEditorNotice) = invokeCallback(notice.pluginId, notice.callbackName)

    suspend fun invokeContextAction(action: PluginContextAction) = invokeCallback(action.pluginId, action.callbackName)

    suspend fun invokeQuickTask(task: PluginQuickTask) = invokeCallback(task.pluginId, task.callbackName)

    suspend fun invokeContribution(item: PluginContribution) = invokeCallback(item.pluginId, item.callbackName)

    fun clear() {
        runtimes.clear()
        loadedPlugins.clear()
        commands.clear()
        sidebars.clear()
        topBarActions.clear()
        overflowMenuItems.clear()
        editorBanners.clear()
        uiSlots.clear()
        statusBarItems.clear()
        symbolKeys.clear()
        fabActions.clear()
        breadcrumbBadges.clear()
        editorNotices.clear()
        contextActions.clear()
        quickTasks.clear()
        contributions.clear()
        loadErrors.clear()
    }

    private fun applySnapshot(snapshot: PluginSnapshot) {
        runtimes.clear()
        runtimes.putAll(snapshot.runtimes.associateBy { it.manifest.id })

        loadedPlugins.clear()
        loadedPlugins.addAll(snapshot.loadedPlugins)

        commands.clear()
        commands.addAll(snapshot.commands)

        sidebars.clear()
        sidebars.addAll(snapshot.sidebars)

        topBarActions.clear()
        topBarActions.addAll(snapshot.topBarActions)

        overflowMenuItems.clear()
        overflowMenuItems.addAll(snapshot.overflowMenuItems)

        editorBanners.clear()
        editorBanners.addAll(snapshot.editorBanners)

        uiSlots.clear()
        uiSlots.addAll(snapshot.uiSlots)

        statusBarItems.clear()
        statusBarItems.addAll(snapshot.statusBarItems)

        symbolKeys.clear()
        symbolKeys.addAll(snapshot.symbolKeys)

        fabActions.clear()
        fabActions.addAll(snapshot.fabActions)

        breadcrumbBadges.clear()
        breadcrumbBadges.addAll(snapshot.breadcrumbBadges)

        editorNotices.clear()
        editorNotices.addAll(snapshot.editorNotices)

        contextActions.clear()
        contextActions.addAll(snapshot.contextActions)

        quickTasks.clear()
        quickTasks.addAll(snapshot.quickTasks)

        contributions.clear()
        contributions.addAll(snapshot.contributions.sortedWith(compareBy<PluginContribution> { it.order }.thenBy { it.pluginName }.thenBy { it.id }))

        loadErrors.clear()
        loadErrors.addAll(snapshot.errors)
    }

    private fun disabledPluginIds(): Set<String> {
        val ctx = appContext ?: return emptySet()
        val prefs = ctx.getSharedPreferences(PLUGIN_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_DISABLED_PLUGINS, emptySet())?.toSet() ?: emptySet()
    }

    private fun scanProjectPlugins(projectDir: File): PluginSnapshot {
        val globalRoot = appContext?.let { globalPluginRoot(it) }
        val projectRoot = File(projectDir, PLUGIN_ROOT_DIR_NAME)
        val roots = buildList {
            // 全局插件优先扫描，同 id 冲突时保留全局版本。
            if (globalRoot != null) add(globalRoot to PluginScope.GLOBAL)
            add(projectRoot to PluginScope.PROJECT)
        }.filter { it.first.exists() && it.first.isDirectory }
        if (roots.isEmpty()) {
            return PluginSnapshot.empty()
        }

        val errors = mutableListOf<String>()
        val runtimes = mutableListOf<PluginRuntime>()
        val loadedPlugins = mutableListOf<PluginLoadedState>()
        val commands = mutableListOf<PluginRuntimeCommand>()
        val sidebars = mutableListOf<PluginRuntimeSidebar>()
        val topBarActions = mutableListOf<PluginTopBarAction>()
        val overflowMenuItems = mutableListOf<PluginOverflowMenuItem>()
        val editorBanners = mutableListOf<PluginEditorBanner>()
        val uiSlots = mutableListOf<PluginUiSlot>()
        val statusBarItems = mutableListOf<PluginStatusBarItem>()
        val symbolKeys = mutableListOf<PluginSymbolKey>()
        val fabActions = mutableListOf<PluginFabAction>()
        val breadcrumbBadges = mutableListOf<PluginBreadcrumbBadge>()
        val editorNotices = mutableListOf<PluginEditorNotice>()
        val contextActions = mutableListOf<PluginContextAction>()
        val quickTasks = mutableListOf<PluginQuickTask>()
        val contributions = mutableListOf<PluginContribution>()

        val disabledIds = disabledPluginIds()
        val seenIds = mutableSetOf<String>()
        val pluginDirs = roots.flatMap { (root, scope) ->
            root.listFiles()
                ?.filter { it.isDirectory }
                ?.sortedBy { it.name.lowercase() }
                ?.map { it to scope }
                .orEmpty()
        }

        pluginDirs.forEach { (pluginDir, scope) ->
            runCatching {
                val manifestFile = File(pluginDir, "plugin.json")
                if (!manifestFile.exists()) {
                    val error = "${pluginDir.name}: 缺少 plugin.json"
                    errors += error
                    loadedPlugins += PluginLoadedState(
                        manifest = PluginManifest(id = pluginDir.name, name = pluginDir.name),
                        enabled = false,
                        error = error,
                        scope = scope,
                        installDir = pluginDir
                    )
                    return@runCatching
                }

                val manifest = parseManifest(manifestFile)
                if (!seenIds.add(manifest.id)) {
                    val error = "${manifest.id}: 插件 id 重复，请修改 plugin.json 里的 id。"
                    errors += error
                    loadedPlugins += PluginLoadedState(manifest = manifest, enabled = false, error = error, scope = scope, installDir = pluginDir)
                    return@runCatching
                }

                val isDisabled = manifest.id in disabledIds
                if (isDisabled) {
                    loadedPlugins += PluginLoadedState(manifest = manifest, enabled = false, error = null, scope = scope, installDir = pluginDir)
                    Log.d(TAG, "插件已禁用: ${manifest.id}")
                    return@runCatching
                }

                val mainFile = File(pluginDir, manifest.main)
                if (!mainFile.exists()) {
                    val error = "${manifest.id}: 找不到入口文件 ${manifest.main}"
                    errors += error
                    loadedPlugins += PluginLoadedState(manifest = manifest, enabled = false, error = error, scope = scope, installDir = pluginDir)
                    return@runCatching
                }

                val runtime = PluginRuntime(
                    manifest = manifest,
                    projectDir = projectDir,
                    session = RhinoSession()
                )
                val api = PluginAPI(runtime, appContext ?: return@runCatching)
                runtime.session.set("PluginAPI", api)
                runtime.session.set("pluginManifest", manifest)
                runtime.session.set("projectPath", projectDir.absolutePath)
                runtime.session.set("pluginId", manifest.id)
                runtime.session.set("pluginName", manifest.name)

                val result = runtime.session.eval(mainFile.readText(Charsets.UTF_8))
                if (!result.success) {
                    val error = "${manifest.id}: ${(result.error ?: "").ifBlank { "脚本执行失败" }}"
                    errors += error
                    loadedPlugins += PluginLoadedState(manifest = manifest, enabled = false, error = error, scope = scope, installDir = pluginDir)
                } else {
                    loadedPlugins += PluginLoadedState(manifest = manifest, enabled = true, error = null, scope = scope, installDir = pluginDir)
                }

                runtimes += runtime
                commands += runtime.commands
                sidebars += runtime.sidebars
                topBarActions += runtime.topBarActions
                overflowMenuItems += runtime.overflowMenuItems
                editorBanners += runtime.editorBanners
                uiSlots += runtime.uiSlots
                statusBarItems += runtime.statusBarItems
                symbolKeys += runtime.symbolKeys
                fabActions += runtime.fabActions
                breadcrumbBadges += runtime.breadcrumbBadges
                editorNotices += runtime.editorNotices
                contextActions += runtime.contextActions
                quickTasks += runtime.quickTasks
                contributions += runtime.contributions

                Log.d(TAG, "插件加载完成: ${manifest.id}")
            }.onFailure { e ->
                val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                val error = "${pluginDir.name}: $message"
                errors += error
                loadedPlugins += PluginLoadedState(
                    manifest = PluginManifest(id = pluginDir.name, name = pluginDir.name),
                    enabled = false,
                    error = error,
                    scope = scope,
                    installDir = pluginDir
                )
                Log.e(TAG, "插件加载失败: ${pluginDir.absolutePath}", e)
            }
        }

        return PluginSnapshot(
            runtimes = runtimes,
            loadedPlugins = loadedPlugins,
            commands = commands,
            sidebars = sidebars,
            topBarActions = topBarActions,
            overflowMenuItems = overflowMenuItems,
            editorBanners = editorBanners,
            uiSlots = uiSlots,
            statusBarItems = statusBarItems,
            symbolKeys = symbolKeys,
            fabActions = fabActions,
            breadcrumbBadges = breadcrumbBadges,
            editorNotices = editorNotices,
            contextActions = contextActions,
            quickTasks = quickTasks,
            contributions = contributions,
            errors = errors
        )
    }

    private suspend fun invokeCallback(pluginId: String, callbackName: String?) {
        if (callbackName.isNullOrBlank()) return
        val runtime = runtimes[pluginId] ?: return
        val errorMessage = withContext(Dispatchers.IO) {
            runCatching {
                runtime.session.eval("$callbackName();")
            }.exceptionOrNull()?.let { e ->
                Log.e(TAG, "执行插件回调失败: $pluginId#$callbackName", e)
                e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            }
        }
        if (errorMessage != null) {
            withContext(Dispatchers.Main) {
                val ctx = appContext ?: return@withContext
                Toast.makeText(ctx, "插件回调失败: $errorMessage", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun parseManifest(file: File): PluginManifest {
        val json = JSONObject(file.readText(Charsets.UTF_8))
        val permissions = mutableListOf<String>()
        json.optJSONArray("permissions")?.let { array ->
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let(permissions::add)
            }
        }
        return PluginManifest(
            id = json.optString("id").ifBlank { file.parentFile?.name ?: "unknown" },
            name = json.optString("name").ifBlank { file.parentFile?.name ?: "未命名插件" },
            version = json.optString("version", "1.0.0"),
            author = json.optString("author", ""),
            description = json.optString("description", ""),
            main = json.optString("main", "main.js"),
            permissions = permissions
        )
    }

    private fun createTempInstallDir(context: Context, prefix: String): File {
        return File(context.cacheDir, "plugin_install_${prefix}_${System.currentTimeMillis()}").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    private fun installPluginRoot(
        context: Context,
        projectDir: File,
        pluginRoot: File,
        manifest: PluginManifest,
        scope: PluginScope
    ): PluginInstallResult {
        val targetRoot = when (scope) {
            PluginScope.GLOBAL -> globalPluginRoot(context)
            PluginScope.PROJECT -> File(projectDir, PLUGIN_ROOT_DIR_NAME)
        }.apply { mkdirs() }
        val existingIds = collectInstalledPluginIds(targetRoot)
        if (manifest.id in existingIds) {
            val where = if (scope == PluginScope.GLOBAL) "全局" else "当前项目"
            return PluginInstallResult(
                success = false,
                message = "${where}已存在同 id 插件：${manifest.id}。如需重装请先在插件中心删除。",
                pluginId = manifest.id
            )
        }

        val targetName = uniqueFolderName(targetRoot, sanitizeFileName(manifest.id.ifBlank { pluginRoot.name }))
        val targetDir = File(targetRoot, targetName)
        if (!copyDirectory(pluginRoot, targetDir)) {
            targetDir.deleteRecursively()
            return PluginInstallResult(false, "复制插件文件失败。", manifest.id)
        }
        val where = if (scope == PluginScope.GLOBAL) "全局" else "当前项目"
        return PluginInstallResult(
            success = true,
            message = "插件 ${manifest.name.ifBlank { manifest.id }} 已安装到${where}。",
            pluginId = manifest.id
        )
    }

    /** 在插件中心直接删除插件目录，不需要再进文件管理器。 */
    suspend fun deletePlugin(plugin: PluginLoadedState): PluginInstallResult =
        withContext(Dispatchers.IO) {
            val dir = plugin.installDir
                ?: return@withContext PluginInstallResult(false, "找不到插件安装目录", plugin.manifest.id)
            val deleted = runCatching { dir.deleteRecursively() }.getOrDefault(false)
            if (!deleted && dir.exists()) {
                return@withContext PluginInstallResult(false, "删除失败：目录不可写", plugin.manifest.id)
            }
            PluginInstallResult(true, "已删除插件 ${plugin.manifest.name}", plugin.manifest.id)
        }.also { refreshCurrentProject() }

    /**
     * 切换插件作用域：在全局目录与本项目目录之间移动插件文件夹。
     * 目标作用域已有同 id 插件时拒绝，避免覆盖用户已有安装。
     */
    suspend fun movePluginToScope(plugin: PluginLoadedState, target: PluginScope): PluginInstallResult {
        if (plugin.scope == target) {
            return PluginInstallResult(true, "插件已在${target.label}作用域", plugin.manifest.id)
        }
        val ctx = appContext ?: return PluginInstallResult(false, "应用上下文不可用", plugin.manifest.id)
        val projectDir = currentProjectDir
        if (target == PluginScope.PROJECT && projectDir == null) {
            return PluginInstallResult(false, "请先打开一个项目", plugin.manifest.id)
        }
        return withContext(Dispatchers.IO) {
            val sourceDir = plugin.installDir
                ?: return@withContext PluginInstallResult(false, "找不到插件安装目录", plugin.manifest.id)
            val targetRoot = when (target) {
                PluginScope.GLOBAL -> globalPluginRoot(ctx)
                PluginScope.PROJECT -> File(projectDir!!, PLUGIN_ROOT_DIR_NAME)
            }.apply { mkdirs() }
            if (plugin.manifest.id in collectInstalledPluginIds(targetRoot)) {
                return@withContext PluginInstallResult(
                    false,
                    "${target.label}已存在同 id 插件，请先删除后再移动",
                    plugin.manifest.id
                )
            }
            val destDir = File(targetRoot, uniqueFolderName(targetRoot, sanitizeFileName(plugin.manifest.id)))
            val moved = runCatching { sourceDir.renameTo(destDir) }.getOrDefault(false) ||
                runCatching {
                    // 夸分区 rename 会失败，退化为复制后删除。
                    copyDirectory(sourceDir, destDir) && sourceDir.deleteRecursively()
                }.getOrDefault(false)
            if (!moved) {
                destDir.deleteRecursively()
                return@withContext PluginInstallResult(false, "移动插件失败", plugin.manifest.id)
            }
            PluginInstallResult(true, "已移动到${target.label}", plugin.manifest.id)
        }.also { refreshCurrentProject() }
    }

    private fun collectInstalledPluginIds(pluginRoot: File): Set<String> {
        if (!pluginRoot.exists() || !pluginRoot.isDirectory) return emptySet()
        val result = linkedSetOf<String>()
        pluginRoot.listFiles()?.forEach { pluginDir ->
            if (!pluginDir.isDirectory) return@forEach
            val manifestFile = File(pluginDir, "plugin.json")
            if (!manifestFile.exists()) return@forEach
            runCatching {
                val json = JSONObject(manifestFile.readText(Charsets.UTF_8))
                val id = json.optString("id").ifBlank { pluginDir.name }
                result += id
            }
        }
        return result
    }

    private fun uniqueFolderName(parent: File, preferredName: String): String {
        val base = sanitizeFileName(preferredName).ifBlank { "plugin" }
        var candidate = base
        var index = 2
        while (File(parent, candidate).exists()) {
            candidate = "${base}_$index"
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(name: String): String {
        return name.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .ifBlank { "plugin" }
    }

    private fun copyDirectory(source: File, target: File): Boolean {
        if (!source.exists()) return false
        if (source.isDirectory) {
            if (!target.exists() && !target.mkdirs()) return false
            source.listFiles()?.forEach { child ->
                val childTarget = File(target, child.name)
                if (!copyDirectory(child, childTarget)) return false
            }
            return true
        }
        target.parentFile?.mkdirs()
        return runCatching {
            source.inputStream().use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun findPluginRoot(root: File): File? {
        if (!root.exists()) return null
        if (File(root, "plugin.json").exists()) return root
        root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }?.forEach { child ->
            val found = findPluginRoot(child)
            if (found != null) return found
        }
        return null
    }

    private fun extractZip(context: Context, uri: Uri, outDir: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("无法打开压缩包")
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val targetFile = safeFile(outDir, entry.name)
                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { output ->
                        zip.copyTo(output)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun safeFile(baseDir: File, entryName: String): File {
        val target = File(baseDir, entryName)
        val basePath = baseDir.canonicalFile
        val targetPath = target.canonicalFile
        if (!targetPath.path.startsWith(basePath.path + File.separator) && targetPath != basePath) {
            throw SecurityException("压缩包包含非法路径: $entryName")
        }
        return target
    }

    private fun copyDocumentTree(context: Context, treeUri: Uri, targetDir: File): Boolean {
        if (!targetDir.exists() && !targetDir.mkdirs()) return false
        val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocumentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId)
        val rootName = queryDocumentName(context, rootDocumentUri) ?: "plugin"
        val destRoot = File(targetDir, sanitizeFileName(rootName))
        return copyDocumentUriTree(context, treeUri, rootDocumentUri, destRoot)
    }

    private fun copyDocumentUriTree(context: Context, treeUri: Uri, documentUri: Uri, target: File): Boolean {
        val mimeType = queryDocumentMimeType(context, documentUri)
        return if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
            if (!target.exists() && !target.mkdirs()) return false
            val docId = DocumentsContract.getDocumentId(documentUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val children = queryChildDocumentUris(context, treeUri, childrenUri)
            for ((childName, childUri) in children) {
                if (!copyDocumentUriTree(context, treeUri, childUri, File(target, childName))) return false
            }
            true
        } else {
            target.parentFile?.mkdirs()
            copyDocumentFile(context, documentUri, target)
        }
    }

    private fun copyDocumentFile(context: Context, documentUri: Uri, target: File): Boolean {
        val input = context.contentResolver.openInputStream(documentUri) ?: return false
        return runCatching {
            input.use { ins ->
                FileOutputStream(target).use { out ->
                    ins.copyTo(out)
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun queryChildDocumentUris(context: Context, treeUri: Uri, childrenUri: Uri): List<Pair<String, Uri>> {
        val result = mutableListOf<Pair<String, Uri>>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            OpenableColumns.DISPLAY_NAME
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idIndex < 0) return result
            while (cursor.moveToNext()) {
                val childId = cursor.getString(idIndex) ?: continue
                val childName = (if (nameIndex >= 0) cursor.getString(nameIndex) else null)
                    ?.takeIf { it.isNotBlank() } ?: childId
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                result += childName to childUri
            }
        }
        return result
    }

    private fun queryDocumentName(context: Context, documentUri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        context.contentResolver.query(documentUri, projection, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) {
                return cursor.getString(index)
            }
        }
        return null
    }

    private fun queryDocumentMimeType(context: Context, documentUri: Uri): String? {
        val projection = arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(documentUri, projection, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            if (index >= 0 && cursor.moveToFirst()) {
                return cursor.getString(index)
            }
        }
        return null
    }

    private data class PluginSnapshot(
        val runtimes: List<PluginRuntime>,
        val loadedPlugins: List<PluginLoadedState>,
        val commands: List<PluginRuntimeCommand>,
        val sidebars: List<PluginRuntimeSidebar>,
        val topBarActions: List<PluginTopBarAction>,
        val overflowMenuItems: List<PluginOverflowMenuItem>,
        val editorBanners: List<PluginEditorBanner>,
        val uiSlots: List<PluginUiSlot>,
        val statusBarItems: List<PluginStatusBarItem>,
        val symbolKeys: List<PluginSymbolKey>,
        val fabActions: List<PluginFabAction>,
        val breadcrumbBadges: List<PluginBreadcrumbBadge>,
        val editorNotices: List<PluginEditorNotice>,
        val contextActions: List<PluginContextAction>,
        val quickTasks: List<PluginQuickTask>,
        val contributions: List<PluginContribution>,
        val errors: List<String>
    ) {
        companion object {
            fun empty() = PluginSnapshot(
                runtimes = emptyList(),
                loadedPlugins = emptyList(),
                commands = emptyList(),
                sidebars = emptyList(),
                topBarActions = emptyList(),
                overflowMenuItems = emptyList(),
                editorBanners = emptyList(),
                uiSlots = emptyList(),
                statusBarItems = emptyList(),
                symbolKeys = emptyList(),
                fabActions = emptyList(),
                breadcrumbBadges = emptyList(),
                editorNotices = emptyList(),
                contextActions = emptyList(),
                quickTasks = emptyList(),
                contributions = emptyList(),
                errors = emptyList()
            )
        }
    }
}
