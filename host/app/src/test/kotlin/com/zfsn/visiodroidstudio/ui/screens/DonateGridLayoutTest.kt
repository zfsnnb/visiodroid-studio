package com.zfsn.visiodroidstudio.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class DonateGridLayoutTest {
    @Test
    fun emptyGridHasNoRowsOrHeight() {
        val layout = calculateDonorGridLayout(itemCount = 0, fontScale = 1f)

        assertEquals(0, layout.rowCount)
        assertEquals(0f, layout.gridHeightDp, 0.001f)
        assertEquals(128f, layout.cardHeightDp, 0.001f)
        assertEquals(20f, layout.nameSlotHeightDp, 0.001f)
        assertEquals(18f, layout.amountSlotHeightDp, 0.001f)
    }

    @Test
    fun oddAndEvenItemCountsUseCeilingRows() {
        val odd = calculateDonorGridLayout(itemCount = 5, fontScale = 1f)
        val even = calculateDonorGridLayout(itemCount = 6, fontScale = 1f)

        assertEquals(2, odd.rowCount)
        assertEquals(268f, odd.gridHeightDp, 0.001f)
        assertEquals(2, even.rowCount)
        assertEquals(268f, even.gridHeightDp, 0.001f)
    }

    @Test
    fun enlargedFontScaleGrowsCardsSlotsAndTotalHeight() {
        val layout = calculateDonorGridLayout(itemCount = 5, fontScale = 1.3f)

        assertEquals(2, layout.rowCount)
        assertEquals(166.4f, layout.cardHeightDp, 0.001f)
        assertEquals(26f, layout.nameSlotHeightDp, 0.001f)
        assertEquals(23.4f, layout.amountSlotHeightDp, 0.001f)
        assertEquals(344.8f, layout.gridHeightDp, 0.001f)
    }
}
