/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.constraintlayout.widget.ConstraintLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 12 (OnePlus 7T Pro, 385dp split pane): the markup panel in the tools
 * column. Drives [MarkupPanelLayout] on the real w800dp layout tree.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp")
class MarkupPanelLayoutTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private fun inflate(): ConstraintLayout = LayoutInflater.from(context)
        .inflate(R.layout.activity_image_editor, null) as ConstraintLayout

    private fun views(root: View) = MarkupPanelLayout.Views(
        strip = root.findViewById(R.id.stripMarkup),
        toolsScroll = root.findViewById(R.id.markupToolsScroll),
        toolsRow = root.findViewById(R.id.markupToolsRow),
        verticalScroll = root.findViewById(R.id.markupVerticalScroll),
        subtoolsScroll = root.findViewById(R.id.markupSubtoolsScroll),
        optionsScroll = root.findViewById(R.id.markupOptionsScroll),
        historyBar = root.findViewById(R.id.markupHistoryBar),
    )

    @Test
    fun mainPanelIsATwoByThreeGridWithTheLastToolUnderTheFirstColumn() {
        // 涂鸦 图形 / 文本 马赛克 / 贴纸 — 贴纸 stays under 涂鸦 and 文本.
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tools = List(5) { View(context).apply { minimumHeight = 64 } }
        MarkupPanelLayout.fillGrid(container, tools)

        assertEquals(3, container.childCount)
        val rows = (0 until 3).map { container.getChildAt(it) as LinearLayout }
        assertSame(tools[0], rows[0].getChildAt(0))
        assertSame(tools[1], rows[0].getChildAt(1))
        assertSame(tools[2], rows[1].getChildAt(0))
        assertSame(tools[3], rows[1].getChildAt(1))
        assertSame(tools[4], rows[2].getChildAt(0))

        // A 200dp tools column minus the 16dp strip padding on each side.
        val width = 168
        container.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        container.layout(0, 0, width, container.measuredHeight)
        assertEquals(tools[0].left, tools[4].left)
        assertEquals(tools[0].width, tools[4].width)
        assertEquals(tools[2].left, tools[4].left)
        // Every cell leaves room for the 48dp circle plus 2 x 4dp cell padding.
        tools.forEach { assertTrue("cell ${it.width}", it.width >= 48 + 8) }
    }

    @Test
    fun refillingTheGridReplacesThePreviousCells() {
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        MarkupPanelLayout.fillGrid(container, List(5) { View(context) })
        val again = List(5) { View(context) }
        MarkupPanelLayout.fillGrid(container, again)
        assertEquals(3, container.childCount)
        assertSame(again[0], (container.getChildAt(0) as LinearLayout).getChildAt(0))
    }

    @Test
    fun anOpenToolSwitchesInOneRowAboveThePillAndTheOptions() {
        val root = inflate()
        val v = views(root)
        MarkupPanelLayout.applyOrder(v, twoColumn = true, subEditing = true, fixedOptionsHeightPx = 96, subtoolsHeightPx = 48)

        // One horizontally scrolling row of tools, not the grid.
        assertSame(v.toolsScroll, v.toolsRow.parent)
        assertEquals(LinearLayout.HORIZONTAL, v.toolsRow.orientation)
        assertEquals(View.VISIBLE, v.toolsScroll.visibility)
        assertEquals(View.GONE, v.verticalScroll.visibility)

        // Switcher -> tool option pill -> options, inside the scrolling strip.
        assertSame(v.strip, v.subtoolsScroll.parent)
        val switcher = v.strip.indexOfChild(v.toolsScroll)
        val pill = v.strip.indexOfChild(v.subtoolsScroll)
        val options = v.strip.indexOfChild(v.optionsScroll)
        assertTrue("order switcher=$switcher pill=$pill options=$options", switcher < pill && pill < options)
        assertEquals(48, v.subtoolsScroll.layoutParams.height)
        assertEquals(View.GONE, v.historyBar.visibility)

        // No nested fixed-height viewport: the options take the rest of the
        // column (and grow with it when the column scrolls).
        val optionsLp = v.optionsScroll.layoutParams as LinearLayout.LayoutParams
        assertEquals(0, optionsLp.height)
        assertEquals(1f, optionsLp.weight)
    }

    @Test
    fun theMainPanelKeepsTheGridHost() {
        val root = inflate()
        val v = views(root)
        MarkupPanelLayout.applyOrder(v, twoColumn = true, subEditing = true, fixedOptionsHeightPx = 96, subtoolsHeightPx = 48)
        MarkupPanelLayout.applyOrder(v, twoColumn = true, subEditing = false, fixedOptionsHeightPx = 96, subtoolsHeightPx = 48)

        assertSame(v.verticalScroll, v.toolsRow.parent)
        assertEquals(LinearLayout.VERTICAL, v.toolsRow.orientation)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, v.toolsRow.layoutParams.width)
        assertEquals(View.VISIBLE, v.verticalScroll.visibility)
        assertEquals(View.GONE, v.toolsScroll.visibility)
    }

    @Test
    fun singleColumnKeepsThePillInTheHistoryBarAndAFixedOptionsViewport() {
        val root = inflate()
        val v = views(root)
        MarkupPanelLayout.applyOrder(v, twoColumn = true, subEditing = true, fixedOptionsHeightPx = 96, subtoolsHeightPx = 48)
        MarkupPanelLayout.applyOrder(v, twoColumn = false, subEditing = true, fixedOptionsHeightPx = 96, subtoolsHeightPx = 48)

        assertSame(v.toolsScroll, v.toolsRow.parent)
        assertSame(v.historyBar, v.subtoolsScroll.parent)
        assertEquals(View.VISIBLE, v.historyBar.visibility)
        val optionsLp = v.optionsScroll.layoutParams as LinearLayout.LayoutParams
        assertEquals(96, optionsLp.height)
        assertEquals(0f, optionsLp.weight)
    }

    @Test
    fun twoColumnToolsColumnStartsBelowTheStatusBarWithTheIconRowHidden() {
        // The reported defect: an open markup tool hides the category icon
        // row, which alone carried the status-bar inset.
        val deck = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val iconRow = View(context)
        val content = View(context)
        deck.addView(iconRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 48))
        deck.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 100))

        MarkupPanelLayout.applyStatusInset(deck, iconRow, statusTopPx = 30, basePaddingPx = 4, twoColumn = true)
        iconRow.visibility = View.GONE
        deck.measure(
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
        )
        deck.layout(0, 0, 200, 400)
        assertTrue("content top ${content.top}", content.top >= 30)
        assertEquals(4, iconRow.paddingTop)

        // Single-column: the deck sits at the bottom and needs no inset.
        MarkupPanelLayout.applyStatusInset(deck, iconRow, statusTopPx = 30, basePaddingPx = 4, twoColumn = false)
        assertEquals(0, deck.paddingTop)
    }

    @Test
    fun aShortSplitPaneGetsCompactCellsThatFitAllThreeRows() {
        // Regular cell: 48dp circle + 4dp + an 11sp label line, ~71dp at the
        // emulator's 1.3 font scale; 3 rows = 213dp.
        val regular = 71
        // OnePlus 7T Pro top pane (~385x253dp): about 120dp between the icon
        // row and the bottom bar once the status bar is inset (148dp on the
        // CI emulator, whose pane sits below the status bar). 贴纸 needed a
        // scroll there.
        for (available in listOf(120, 148)) {
            assertEquals(MarkupPanelLayout.GridCell.COMPACT, MarkupPanelLayout.gridCell(available, 5, regular))
            assertTrue(3 * MarkupPanelLayout.COMPACT_CELL_HEIGHT_DP <= available)
        }
        // A half-height pane (~297dp left) keeps the regular cells.
        assertEquals(MarkupPanelLayout.GridCell.REGULAR, MarkupPanelLayout.gridCell(297, 5, regular))
        assertEquals(MarkupPanelLayout.GridCell.REGULAR, MarkupPanelLayout.gridCell(213, 5, regular))
        assertEquals(MarkupPanelLayout.GridCell.COMPACT, MarkupPanelLayout.gridCell(212, 5, regular))
        // Unmeasured: no change.
        assertEquals(MarkupPanelLayout.GridCell.REGULAR, MarkupPanelLayout.gridCell(0, 5, regular))
    }

    @Test
    fun theGridOnlyAppliesToTheMainPanelOfTheToolsColumn() {
        assertTrue(MarkupPanelLayout.usesGrid(twoColumn = true, subEditing = false))
        assertEquals(false, MarkupPanelLayout.usesGrid(twoColumn = true, subEditing = true))
        assertEquals(false, MarkupPanelLayout.usesGrid(twoColumn = false, subEditing = false))
        assertEquals(2, MarkupPanelLayout.GRID_COLUMNS)
    }
}
