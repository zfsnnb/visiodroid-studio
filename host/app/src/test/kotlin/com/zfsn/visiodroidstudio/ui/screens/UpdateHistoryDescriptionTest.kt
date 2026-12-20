package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateHistoryDescriptionTest {
    private val moduleRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val source = File(
        moduleRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/UpdateScreen.kt"
    ).readText()

    @Test
    fun parsesEveryServerHistoryRecordWithStableIdentity() {
        val parser = source.substringAfter("suspend fun fetchHistory(").substringBefore("return list to")

        assertTrue(parser.contains("for (i in 0 until array.length())"))
        assertTrue(parser.contains("item.optString(\"id\")"))
        assertTrue(parser.contains("fallbackIdCounts.getOrDefault(fallbackId, 0)"))
        assertTrue(parser.contains("historyIdCounts.getOrDefault(candidateId, 0)"))
        assertTrue(parser.contains("if (idOccurrence == 0) candidateId else \"\$candidateId|\$idOccurrence\""))
        assertFalse(parser.contains("take("))
        assertFalse(parser.contains("drop("))
        assertFalse(parser.contains("last("))
    }
}
