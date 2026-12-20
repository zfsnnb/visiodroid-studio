package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSearchDonateSourceTest {
    private val root = File(System.getProperty("user.dir"))

    @Test
    fun homeSearchPreservesBaselineInputAndClosesWithoutExitFlash() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt").readText()
        val title = source.substringAfter("title = {").substringBefore("navigationIcon =")

        assertTrue(source.contains("BasicTextField("))
        assertTrue(source.contains("value = searchQuery"))
        assertTrue(source.contains("decorationBox = { inner ->"))
        assertTrue(source.contains("fontSize = 18.sp"))
        assertTrue(source.contains("isSearchActive -> {"))
        assertTrue(source.contains("Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = \"退出搜索\")"))
        assertTrue(source.contains("} else if (searchQuery.isNotEmpty()) {"))
        assertTrue(source.contains("Icon(Icons.Default.Close, contentDescription = \"清除\")"))
        assertTrue(title.contains("if (isSearchActive)"))
        assertFalse(title.contains("AnimatedVisibility("))
        assertFalse(source.contains("expandHorizontally("))
        assertFalse(source.contains("shrinkHorizontally("))
        assertFalse(source.contains("SearchBarDefaults.InputField("))
        assertFalse(source.contains("label = \"search_bar_transition\""))
    }

    @Test
    fun donorCatalogUsesStableThreeColumnGridAndIncludesLatestDonor() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt").readText()

        assertTrue(source.contains("LazyVerticalGrid("))
        assertTrue(source.contains("columns = GridCells.Fixed(3)"))
        assertTrue(source.contains("userScrollEnabled = false"))
        assertTrue(source.contains("itemsIndexed(visibleDonors, key = { index, donor -> donorStableKey(donor, index) })"))
        assertTrue(source.contains(".height(donorGridLayout.gridHeightDp.dp)"))
        assertFalse(source.contains("visibleDonors.chunked(2)"))
        assertTrue(source.contains("val visibleDonors = if (donorsExpanded) donors.take(30) else donors.take(6)"))
        assertTrue(source.contains("enter = VdsMotion.fadeEnter + expandVertically()"))
        assertTrue(source.contains("exit = VdsMotion.fadeExit + shrinkVertically()"))
        assertFalse(source.contains("donors.sortedByDescending"))
        assertTrue(source.contains("name = \"GET H₂O\""))
        assertTrue(source.contains("amount = \"¥18.8\""))
        assertTrue(source.contains("date = \"2026-07-16\""))
        assertTrue(source.contains("msg = \"扣一看腿\""))
        assertTrue(source.contains("qqUin = \"2687664698\""))
    }
}
