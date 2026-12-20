package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class VisualPolishSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun gridCustomIconUsesTheSameRoundedClipAsListIcon() {
        val source = root.resolve("ui/screens/ProjectListScreen.kt").readText()
        val gridCard = source.substringAfter("fun ProjectGridCard(").substringBefore("fun ProjectListCard(")
        val customIcon = gridCard.substringAfter("AsyncImage(").substringBefore("ProjectTypeIcon(")
        assertTrue(customIcon.contains("clip(RoundedCornerShape(10.dp))"))
    }

    @Test
    fun aboutPageOmitsRemovedApkProtectorPartner() {
        val source = root.resolve("AboutUsScreen.kt").readText()
        assertFalse(source.contains("APK加固器"))
        assertFalse(source.contains("APK 安全加固"))
        assertFalse(source.contains("https://t.me/ADFXCBNM"))
    }
}
