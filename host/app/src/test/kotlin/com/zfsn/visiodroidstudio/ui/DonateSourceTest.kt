package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DonateSourceTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt"
    ).readText()

    @Test
    fun donorListIncludesNewRecordsAndSubmissionTemplate() {
        assertTrue(source.contains("name = \"灵风\""))
        assertTrue(source.contains("name = \"房管吖\""))
        assertTrue(source.contains("name = \"天少\""))
        assertTrue(source.contains("name = \"FrontWhite\""))
        assertTrue(source.contains("qqUin = \"357250625\""))
        assertTrue(source.contains("qqUin = \"3432410579\""))
        assertTrue(source.contains("msg = \"1+1等于几？\""))
        assertTrue(source.contains("msg = \"追风520\""))
        assertTrue(Regex("qqUin = \\\"3925525187\\\"").findAll(source).count() == 1)
        assertTrue(source.contains("amount = \"¥4.00\""))
        assertTrue(source.contains("amount = \"¥9.00\""))
        assertTrue(source.contains("名称：\\nQQ号：\\n留言：\\n金额："))
        assertTrue(source.contains("赞助截图"))
    }

    @Test
    fun donorGridUsesFontScaleAwareDeterministicHeights() {
        assertTrue(source.contains("calculateDonorGridLayout(visibleDonors.size, density.fontScale)"))
        assertTrue(source.contains(".height(donorGridLayout.gridHeightDp.dp)"))
        assertTrue(source.contains(".height(cardHeight)"))
        assertTrue(source.contains(".height(nameSlotHeight)"))
        assertTrue(source.contains(".height(amountSlotHeight)"))
        assertTrue(source.contains("userScrollEnabled = false"))
        assertFalse(source.contains("visibleDonors.chunked(2)"))
    }

    @Test
    fun donateKeepsDeveloperContactAndUsesChineseLicensesEntry() {
        assertTrue(source.contains("QQ 联系开发者赞助"))
        assertTrue(source.contains("开源许可证"))
        assertFalse(source.contains("加入官方交流群"))
        assertFalse(source.contains("703978436"))
    }
}
