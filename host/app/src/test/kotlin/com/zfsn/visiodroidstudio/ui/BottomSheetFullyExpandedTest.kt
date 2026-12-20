package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底部弹窗必须默认完全展开。
 *
 * 真实反馈：打开「下载线路」「Node.js 运行时」等弹窗时只显示半屏，
 * 用户必须先上滑才能看到剩余字段和按钮，容易误以为内容缺失。
 *
 * Material3 的 ModalBottomSheet 默认允许 HALF_EXPANDED，
 * 必须显式 `skipPartiallyExpanded = true` 才会直接展开到全屏。
 */
class BottomSheetFullyExpandedTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relative: String): String = File(appRoot, relative).readText()

    /** 统计 `ModalBottomSheet(` 出现次数与其是否带 sheetState。 */
    private fun checkAllSheetsSkipPartiallyExpanded(path: String, label: String) {
        val text = source(path)
        val matches = Regex("ModalBottomSheet\\(").findAll(text).toList()
        assertTrue("$label 中应存在底部弹窗", matches.isNotEmpty())
        var withState = 0
        matches.forEach { m ->
            // 取本次调用到语句结束（sheetState 参数通常紧跟 onDismissRequest）
            val window = text.substring(m.range.last, minOf(text.length, m.range.last + 200))
            if (window.contains("sheetState = sheetState")) withState++
        }
        assertEquals(
            "$label 中所有 ModalBottomSheet 都要传 sheetState = sheetState",
            matches.size, withState
        )
    }

    @Test
    fun terminalEnvironmentSheetsExpandFully() {
        val path = "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt"
        checkAllSheetsSkipPartiallyExpanded(path, "TerminalEnvironmentScreen")

        val text = source(path)
        // 每个 sheetState 都必须跳过半展开。
        val states = Regex("rememberModalBottomSheetState\\s*\\(([^)]*)\\)").findAll(text).toList()
        assertTrue("应显式创建弹窗状态", states.isNotEmpty())
        states.forEach { s ->
            assertTrue(
                "rememberModalBottomSheetState 必须 skipPartiallyExpanded = true（否则默认半屏）",
                s.groupValues[1].contains("skipPartiallyExpanded = true")
            )
        }
    }

    @Test
    fun cloudBackupSheetsExpandFully() {
        val path = "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/CloudBackupScreen.kt"
        checkAllSheetsSkipPartiallyExpanded(path, "CloudBackupScreen")

        val text = source(path)
        val states = Regex("rememberModalBottomSheetState\\s*\\(([^)]*)\\)").findAll(text).toList()
        assertTrue("应显式创建弹窗状态", states.isNotEmpty())
        states.forEach { s ->
            assertTrue(
                "云备份弹窗必须跳过半展开，否则确认按钮会被遮住",
                s.groupValues[1].contains("skipPartiallyExpanded = true")
            )
        }
    }

    @Test
    fun downloadSourceSheetShowsAllCustomFieldsWithoutScrollingFirst() {
        // 自定义线路有 5 个字段；弹窗必须先全展开，字段区再自行滚动。
        val text = source("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val sheet = text.substringAfter("private fun DownloadSourceSheet(")
            .substringBefore("private fun ")
        assertTrue("下载线路弹窗未跳过半展开", sheet.contains("skipPartiallyExpanded = true"))
        assertTrue("自定义字段区应可滚动", sheet.contains("verticalScroll"))
    }
}
