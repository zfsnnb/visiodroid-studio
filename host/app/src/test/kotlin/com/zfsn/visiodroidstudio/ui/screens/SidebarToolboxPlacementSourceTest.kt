package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarToolboxPlacementSourceTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt",
    ).readText()

    private val accountSection: String
        get() = source.substringAfter("SidebarSectionHeader(title = \"账户信息\")")
            .substringBefore("SidebarSectionHeader(title = \"更多功能\")")

    private val moreSection: String
        get() = source.substringAfter("SidebarSectionHeader(title = \"更多功能\")")

    @Test
    fun developerToolboxIsNotInsideAccountSection() {
        assertFalse(accountSection.contains("title = \"开发者工具箱\""))
    }

    @Test
    fun developerToolboxSitsInsideMoreFeaturesSection() {
        assertTrue(moreSection.contains("title = \"开发者工具箱\""))
    }

    @Test
    fun developerToolboxAppearsBeforeCommunityEntryInMoreFeatures() {
        val toolboxIndex = moreSection.indexOf("title = \"开发者工具箱\"")
        val communityIndex = moreSection.indexOf("title = \"社区交流\"")
        assertTrue(toolboxIndex >= 0)
        assertTrue(communityIndex >= 0)
        assertTrue(toolboxIndex < communityIndex)
    }
}
