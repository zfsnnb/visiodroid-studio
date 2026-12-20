package com.zfsn.visiodroidstudio

import java.io.File

/**
 * 测试期统一仓库布局解析。
 *
 * 历史测试大量硬编码旧仓库结构：
 * - `main/VisioDroidStudio`（主工程）
 * - `standalone-shell/shell-source-standalone/shell`（普通套壳端）
 *
 * 当前仓库结构为：
 * - `VisioDroidStudio`（主工程）
 * - `../VisioDroidStudio-shell-source-*`（普通套壳端，独立目录）
 *
 * 本对象同时兼容两种写法，避免测试因目录调整整体失效。
 */
object TestLayout {

    private val workDir: File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    /** app 模块目录（含 `src/main/kotlin/com/zfsn/visiodroidstudio`）。 */
    val appModule: File = generateSequence(workDir) { it.parentFile }
        .firstOrNull { File(it, "src/main/kotlin/com/zfsn/visiodroidstudio").isDirectory }
        ?: workDir

    /** 主工程目录 `VisioDroidStudio`。 */
    val mainApp: File = appModule.parentFile ?: appModule

    /** 源码仓库根目录。 */
    val repoRoot: File = mainApp.parentFile ?: mainApp

    /** 编译端内置壳模板根目录（Gradle 工程）。 */
    val embeddedShellRoot: File = File(appModule, "src/main/assets/shell-source")

    /** 编译端内置壳 Kotlin 源码目录。 */
    val embeddedShell: File = File(embeddedShellRoot, "app/src/main/kotlin/com/example/mycompose/shell")

    /** 普通套壳端工程根目录（缺失时为 null）。 */
    val plainShellRoot: File? = locatePlainShell()

    /** 普通套壳端 Kotlin 源码目录（缺失时为 null）。 */
    val plainShell: File? = plainShellRoot?.let { File(it, "app/src/main/kotlin/com/example/mycompose/shell") }

    /** 后端 PHP 目录（本地未随仓库分发时为 null）。 */
    val backendRoot: File? = locateBackend()

    private fun isShellProject(dir: File): Boolean =
        File(dir, "app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt").isFile

    private fun locatePlainShell(): File? {
        System.getenv("VDS_PLAIN_SHELL_ROOT")?.let { configured ->
            val dir = File(configured)
            if (isShellProject(dir)) return dir
        }
        val candidates = buildList {
            add(File(repoRoot, "standalone-shell/shell-source-standalone/shell"))
            repoRoot.parentFile?.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name }
                ?.forEach { add(it) }
        }
        return candidates.firstOrNull { isShellProject(it) && !it.absolutePath.contains("assets") }
    }

    private fun locateBackend(): File? {
        val candidates = buildList {
            add(File(repoRoot, "backend/VisioDroidStudio"))
            repoRoot.parentFile?.let { parent -> add(File(parent, "backend/VisioDroidStudio")) }
            add(File("E:/backend/VisioDroidStudio"))
            File("D:/VDS").listFiles()?.forEach { add(it) }
        }
        return candidates.firstOrNull { File(it, "leaderboard_handler.php").isFile }
    }

    fun requirePlainShellRoot(): File = requireNotNull(plainShellRoot) {
        "未找到普通套壳端工程；可设置环境变量 VDS_PLAIN_SHELL_ROOT 指向其根目录"
    }

    /**
     * 将旧布局相对路径映射到当前真实路径。
     * 支持 `main/VisioDroidStudio/...`、`standalone-shell/shell-source-standalone/shell/...`
     * 以及 `../../../standalone-shell/...` 写法。
     */
    fun resolve(legacyPath: String): File {
        val normalized = legacyPath.replace('\\', '/').removePrefix("./")
        val cleaned = normalized.removePrefix("../../../").removePrefix("../../").removePrefix("../")
        return when {
            cleaned.startsWith("main/VisioDroidStudio") -> {
                val rest = cleaned.removePrefix("main/VisioDroidStudio").trimStart('/')
                if (rest.isEmpty()) mainApp else File(mainApp, rest)
            }
            cleaned.startsWith("standalone-shell/shell-source-standalone/shell") -> {
                val rest = cleaned.removePrefix("standalone-shell/shell-source-standalone/shell").trimStart('/')
                val base = plainShellRoot ?: File(repoRoot, "standalone-shell/shell-source-standalone/shell")
                if (rest.isEmpty()) base else File(base, rest)
            }
            cleaned.startsWith("shell-source-standalone/shell") -> {
                val rest = cleaned.removePrefix("shell-source-standalone/shell").trimStart('/')
                val base = plainShellRoot ?: File(repoRoot, "standalone-shell/shell-source-standalone/shell")
                if (rest.isEmpty()) base else File(base, rest)
            }
            cleaned.startsWith("backend/") -> {
                val rest = cleaned.removePrefix("backend/")
                File(backendRoot ?: File(repoRoot, "backend"), rest)
            }
            else -> File(repoRoot, cleaned)
        }
    }

    /** 后端脚本路径；后端目录缺失时返回仓库内占位路径，调用方应先检查 [hasBackend]。 */
    fun backendFile(name: String): File = File(backendRoot ?: File(repoRoot, "backend/VisioDroidStudio"), name)

    val hasBackend: Boolean get() = backendRoot != null
}
