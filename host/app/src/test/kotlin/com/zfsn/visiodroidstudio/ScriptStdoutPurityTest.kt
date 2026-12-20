package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 真实故障回归：ACS 清单下载失败，curl 报
 *
 *     curl: (3) bad range in position 4:
 *        ACS 清单：https://fastly.jsdelivr.net/...
 *        ^
 *
 * 根因不是链接错了，而是 **stdout 被提示信息污染**：
 *
 *     info=$(acs_pkg_info "$pkg_id" "$abi" "$pkg_ver")
 *
 * `acs_pkg_info` 内部先 `vds_dim "ACS 清单：..."` 再下载清单。
 * 旧版 vds_dim / vds_info 都写 stdout，于是提示行被 $(...) 一起捕获。
 * 随后 `url=$(... | sed -n '1p')` 取到的"第一条 URL"其实是
 * "\033[2m   ACS 清单：https://..."，curl 把其中的 "[2m" 当成
 * URL 区间语法解析，于是报 bad range in position 4。
 *
 * 因此约定：**数据走 stdout，提示走 stderr**。
 */
class ScriptStdoutPurityTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val common = File(
        appRoot,
        "src/main/assets/acs-env/scripts/lib/common.sh"
    ).readText()
    private val install = File(
        appRoot,
        "src/main/assets/acs-env/scripts/vds-env-install.sh"
    ).readText()

    private fun fnBody(text: String, name: String): String {
        val start = text.indexOf("$name() {")
        require(start >= 0) { "找不到函数 $name" }
        var depth = 0
        var i = text.indexOf('{', start)
        while (i < text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
            i++
        }
        error("函数 $name 未闭合")
    }

    // ── 核心：提示函数不得写 stdout ────────────────────────────────────────

    @Test
    fun everyMessageHelperWritesToStderr() {
        // 这些函数会被 $(...) 间接捕获，任何一个泄漏到 stdout 都会重现故障。
        for (name in listOf("vds_step", "vds_info", "vds_ok", "vds_warn", "vds_dim", "vds_err")) {
            val line = common.lines().firstOrNull { it.startsWith("$name()") }
            requireNotNull(line) { "找不到 $name 定义" }
            assertTrue("$name 必须把输出重定向到 stderr，否则会被 \$(...) 当成数据", line.contains(">&2"))
        }
    }

    @Test
    fun capturedFunctionsEmitOnlyData() {
        // 这些函数的 stdout 会被赋值语句直接当作数据使用。
        //
        // 判据：函数内部**不得有会写到 stdout 的提示调用**。
        // vds_* 现在全部重定向到 stderr，所以「调用 vds_dim」是安全的；
        // 真正危险的是把提示文字用裸 printf/echo 打出去，或直接写中文说明。
        // 历史故障正是 vds_dim 当时写 stdout 导致的。
        val captured = listOf(
            "termux_base_candidates" to install,
            "acs_manifest_candidates" to install,
            "github_accelerator_candidates" to install,
            "pick_url_candidates" to install,
            "acs_pkg_info" to install
        )
        for ((name, text) in captured) {
            val body = fnBody(text, name)
            // 裸输出且内容是中文 => 一定是提示，不能进 stdout。
            val chineseToStdout = body.lines().filter { line ->
                val t = line.trim()
                val isBareOutput = (t.startsWith("printf ") || t.startsWith("echo ")) &&
                    !t.contains(">&2")
                isBareOutput && Regex("[\\u4e00-\\u9fff]").containsMatchIn(t)
            }
            assertTrue(
                "$name 会向 stdout 输出中文提示，导致 \$(...) 捕获到垃圾数据：$chineseToStdout",
                chineseToStdout.isEmpty()
            )
            // 数据输出同样不得夹带 ANSI 转义（bad range 的直接成因）。
            assertFalse(
                "$name 的 stdout 不得含 ANSI 转义",
                body.contains("\\033[") || body.contains("\\e[")
            )
        }
    }

    // ── 具体回归：bad range 的直接成因 ────────────────────────────────────

    @Test
    fun manifestUrlIsExtractedFromCleanStdout() {
        // acs_pkg_info 通过 awk 逐对象解析清单，输出 url/sha/filename 纯数据。
        // 关键约束：它内部所有提示必须走 stderr（vds_* 已保证），
        // 不得有裸 printf/echo 把中文说明写进 stdout。
        val body = fnBody(install, "acs_pkg_info")
        val chineseToStdout = body.lines().filter { line ->
            val t = line.trim()
            val isBareOutput = (t.startsWith("printf ") || t.startsWith("echo ")) &&
                !t.contains(">&2")
            isBareOutput && Regex("[\\u4e00-\\u9fff]").containsMatchIn(t)
        }
        assertTrue(
            "acs_pkg_info 不得向 stdout 输出提示文字：$chineseToStdout",
            chineseToStdout.isEmpty()
        )
        // 它必须确实产出数据（awk 解析结果）。
        assertTrue("acs_pkg_info 应有数据输出", body.contains("awk"))
    }

    @Test
    fun fieldsAreReadByLineFromCapturedOutput() {
        // 调用方按行取字段，因此每行必须是纯值而不是带 ANSI 的提示。
        val body = fnBody(install, "install_acs_native")
        assertTrue("应从捕获输出按行取 url", body.contains("sed -n '1p'"))
        assertTrue("应从捕获输出按行取 sha", body.contains("sed -n '2p'"))
        // 变异：如果谁把提示加回 acs_pkg_info，第一行就不再是 URL，
        // 这里断言取值前有非空校验，能尽早失败而不是把垃圾传给 curl。
        assertTrue("取到空 URL 时必须提前返回", body.contains("if [ -z \"\$url\" ]"))
    }

    // ── 进度与失败详情 ───────────────────────────────────────────────────

    @Test
    fun downloadReportsProgressAndFailureDetail() {
        // 用户无法区分「正在下载」和「卡死」，必须输出逐行进度。
        val body = fnBody(common, "vds_download_run")
        assertTrue("缺少百分比进度", body.contains("进度"))
        // App 侧用 readLine 读取，\r 刷新无效，必须逐行输出。
        assertFalse("进度不得用 \\r 回车刷新（App 不会刷新）", body.contains("\\r"))
        assertTrue("需要远端总大小", body.contains("vds_remote_size"))
        assertTrue("需要可读体积", body.contains("vds_human_size"))
        // 失败时必须给出 HTTP 码、curl 退出码与源地址。
        assertTrue("应报告 HTTP 状态", body.contains("HTTP\${") || body.contains("HTTP "))
        assertTrue("应报告 curl 退出码", body.contains("curl 退出码"))
        assertTrue("应报告源地址", body.contains("源地址"))
    }

    @Test
    fun remoteSizeAndHumanSizeExist() {
        assertTrue(common.contains("vds_remote_size()"))
        assertTrue(common.contains("vds_human_size()"))
        // Content-Length 取不到时返回 0，不能报错也不能输出空串。
        val size = fnBody(common, "vds_remote_size")
        assertTrue("取不到时应回退 0", size.contains("0 : n"))
    }

    @Test
    fun downloadDoesNotDeadlockOnBackgroundWait() {
        // 用完成标记文件判断结束，而不是 kill -0：
        // 子进程退出后未被回收仍是僵尸，kill -0 依旧返回成功，会死循环。
        val body = fnBody(common, "vds_download_run")
        assertTrue("应用标记文件判断完成", body.contains("dl_code_file"))
        assertTrue("等待具体 pid 而非 wait 所有子进程", body.contains("wait \"\$dl_pid\""))
        // 注释里提到 kill -0 是说明「为何不用」，只检查真正执行的代码行。
        val codeOnly = body.lines().filterNot { it.trim().startsWith("#") }.joinToString("\n")
        assertFalse("不得依赖 kill -0 轮询", codeOnly.contains("kill -0"))
    }

    @Test
    fun largeArchiveExtractionAnnouncesItself() {
        // NDK 解压数分钟无输出，与卡死无法区分。
        val body = fnBody(install, "install_acs_native")
        assertTrue("解压前应有提示", body.contains("正在解压"))
        assertTrue("解压失败应给出原因线索", body.contains("下载被截断") || body.contains("磁盘空间"))
    }
}
