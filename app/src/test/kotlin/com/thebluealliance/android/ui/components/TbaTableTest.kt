package com.thebluealliance.android.ui.components

import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.domain.NO_VALUE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TbaTableTest {
    private val weights = listOf(1f, 1f, 2f)

    @Test
    fun `ranks read with a hash`() {
        assertEquals("#1", tableRankLabel(1))
        assertEquals("#42", tableRankLabel(42))
    }

    @Test
    fun `a missing value shows the no-value mark`() {
        assertEquals(NO_VALUE, tableValue(null))
        assertEquals("12.50", tableValue("12.50"))
    }

    @Test
    fun `team click label names the team number, not the key`() {
        assertEquals("View team 254", viewTeamClickLabel("frc254"))
    }

    @Test
    fun `row dividers are Material's 1dp`() {
        assertEquals(1.dp, TableDividerThickness)
    }

    @Test
    fun `cell gutter plus row padding lands on the 16dp margin`() {
        assertEquals(16.dp, TableRowPadding + TableColumnGutter)
    }

    @Test
    fun `columns that fit their weights stay weighted across the reading column`() {
        val layout = tableColumnLayout(1024.dp, weights, List(3) { 40.dp }, frozenCount = 1)
        assertNull(layout.columnWidths)
        assertNull(layout.rowWidth)
    }

    @Test
    fun `a narrow window gives short columns their minimum`() {
        val layout = tableColumnLayout(360.dp, weights, listOf(120.dp, 40.dp, 40.dp), 1)
        assertEquals(listOf(120.dp, 72.dp, 144.dp), layout.columnWidths)
        assertNull(layout.rowWidth)
    }

    @Test
    fun `columns too wide for the window scroll all but the frozen ones`() {
        val minWidths = listOf(100.dp, 200.dp, 200.dp)
        val layout = tableColumnLayout(360.dp, weights, minWidths, frozenCount = 1)
        assertEquals(minWidths, layout.columnWidths)
        assertEquals(200.dp + 200.dp + TableRowPadding, layout.rowWidth)
    }

    @Test
    fun `columns wider than the reading column scroll within it`() {
        val layout = tableColumnLayout(1024.dp, weights, List(3) { 300.dp }, 1)
        assertEquals(List(3) { 300.dp }, layout.columnWidths)
        // 840dp column: 300dp frozen + 12dp start padding leaves 528dp for 600dp + 12dp.
        assertEquals(612.dp, layout.rowWidth)
    }

    @Test
    fun `columns that fit the reading column share it without scrolling`() {
        val minWidths = listOf(100.dp, 300.dp, 300.dp)
        val layout = tableColumnLayout(1024.dp, weights, minWidths, 1)
        assertNull(layout.rowWidth)
        assertEquals(816f, layout.columnWidths!!.sumOf { it.value.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun `caret sits just left of a single-line label`() {
        assertEquals(40, numericHeaderCaretX(labelLeft = 64, labelInkLeft = 0f, caretWidth = 24))
    }

    @Test
    fun `caret sits beside a wrapped label's widest line, not the cell edge`() {
        assertEquals(30, numericHeaderCaretX(labelLeft = 24, labelInkLeft = 30.4f, caretWidth = 24))
    }

    @Test
    fun `caret never leaves the cell`() {
        assertEquals(0, numericHeaderCaretX(labelLeft = 10, labelInkLeft = 0f, caretWidth = 24))
    }

    @Test
    fun `expanded detail starts on the row's text margin`() {
        val padding = tableDetailPadding(trailingIcon = true)
        assertEquals(16.dp, padding.calculateStartPadding(LayoutDirection.Ltr))
        assertEquals(16.dp, padding.calculateLeftPadding(LayoutDirection.Ltr))
    }

    @Test
    fun `expanded detail beside a rank starts under the team`() {
        // 12dp row padding, the 48dp rank cell, then the team cell's 4dp gutter.
        assertEquals(
            64.dp,
            tableDetailPadding(trailingIcon = true, leadingCell = TableRankWidth)
                .calculateStartPadding(LayoutDirection.Ltr),
        )
    }

    @Test
    fun `expanded detail values end on the value before the chevron`() {
        // 12dp row padding, a 32dp chevron cell, then the value cell's 4dp gutter.
        assertEquals(
            48.dp,
            tableDetailPadding(trailingIcon = true).calculateEndPadding(LayoutDirection.Ltr),
        )
    }

    @Test
    fun `expanded detail without a chevron ends on the text margin`() {
        assertEquals(
            16.dp,
            tableDetailPadding(trailingIcon = false).calculateEndPadding(LayoutDirection.Ltr),
        )
    }

    @Test
    fun `expanded detail mirrors in right-to-left`() {
        val padding = tableDetailPadding(trailingIcon = true)
        assertEquals(48.dp, padding.calculateLeftPadding(LayoutDirection.Rtl))
        assertEquals(16.dp, padding.calculateRightPadding(LayoutDirection.Rtl))
    }
}
