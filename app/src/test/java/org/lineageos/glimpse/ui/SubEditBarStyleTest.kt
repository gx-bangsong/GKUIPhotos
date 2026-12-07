/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 12: the bottom row of an open markup tool in the 200dp tools column
 * of a 385dp split pane. "关闭" + undo + redo + clear + "完成" did not fit;
 * the row must become ✕ | undo | redo | clear | ✓ in five equal cells.
 * Uses the real w800dp layout and mirrors `swapMarkupToolbarGroups`
 * (undo/redo/clear moved into a history group in the bottom row).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp-mdpi")
class SubEditBarStyleTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private class Bar(root: View, val history: LinearLayout) {
        val container: ViewGroup = root.findViewById(R.id.actionBarContainer)
        val bar: LinearLayout = root.findViewById(R.id.subEditActionBar)
        val closeText: View = root.findViewById(R.id.subEditCancelButton)
        val closeIcon: View = root.findViewById(R.id.subEditCloseIcon)
        val doneText: View = root.findViewById(R.id.subEditDoneButton)
        val doneIcon: View = root.findViewById(R.id.subEditDoneIcon)
    }

    private fun openMarkupToolBar(): Bar {
        val root = LayoutInflater.from(context).inflate(R.layout.activity_image_editor, null)
        val bar = root.findViewById<LinearLayout>(R.id.subEditActionBar)
        val top = root.findViewById<LinearLayout>(R.id.markupHistoryBar)
        val controls = root.findViewById<View>(R.id.markupSubtoolsScroll)
        val index = bar.indexOfChild(controls)
        bar.removeView(controls)
        top.addView(controls)
        val history = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(R.id.subEditUndoButton, R.id.subEditRedoButton, R.id.subEditClearButton).forEach { id ->
            val button = root.findViewById<View>(id)
            top.removeView(button)
            button.visibility = View.VISIBLE
            history.addView(button)
        }
        bar.addView(history, index, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        bar.visibility = View.VISIBLE
        root.findViewById<View>(R.id.regularActionBar).visibility = View.GONE
        root.findViewById<View>(R.id.subEditSpacer).visibility = View.GONE
        return Bar(root, history)
    }

    private fun Bar.apply(compact: Boolean) = SubEditBarStyle.apply(
        container = container,
        closeText = closeText,
        closeIcon = closeIcon,
        history = history,
        doneText = doneText,
        doneIcon = doneIcon,
        compact = compact,
        density = 1f,
    )

    private fun Bar.layoutAt(widthPx: Int) {
        container.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(56, View.MeasureSpec.EXACTLY),
        )
        container.layout(0, 0, widthPx, 56)
    }

    private fun View.rectIn(ancestor: View): Rect {
        var x = left
        var y = top
        var p = parent as? View
        while (p != null && p !== ancestor) {
            x += p.left
            y += p.top
            p = p.parent as? View
        }
        return Rect(x, y, x + width, y + height)
    }

    @Test
    fun narrowToolsColumnShowsFiveEqualIconCells() {
        val b = openMarkupToolBar()
        b.apply(compact = true)
        b.layoutAt(200)

        assertEquals(View.GONE, b.closeText.visibility)
        assertEquals(View.GONE, b.doneText.visibility)
        assertEquals(View.VISIBLE, b.closeIcon.visibility)
        assertEquals(View.VISIBLE, b.doneIcon.visibility)

        val cells = listOf(b.closeIcon) + (0 until b.history.childCount).map { b.history.getChildAt(it) } +
            listOf(b.doneIcon)
        assertEquals(5, cells.size)
        val rects = cells.map { it.rectIn(b.container) }
        val widths = rects.map { it.width() }
        assertTrue("widths $widths", widths.max() - widths.min() <= 1)
        assertTrue("widths $widths", widths.min() >= 36)
        rects.zipWithNext().forEach { (a, c) -> assertTrue("$a then $c", a.right <= c.left + 1) }
        assertTrue("first ${rects.first()}", rects.first().left >= 0)
        assertTrue("last ${rects.last()}", rects.last().right <= 200)
    }

    @Test
    fun wideColumnKeepsTheCloseAndDoneTextButtons() {
        val b = openMarkupToolBar()
        b.apply(compact = true)
        b.apply(compact = false)
        b.layoutAt(400)

        assertEquals(View.VISIBLE, b.closeText.visibility)
        assertEquals(View.VISIBLE, b.doneText.visibility)
        assertEquals(View.GONE, b.closeIcon.visibility)
        assertEquals(View.GONE, b.doneIcon.visibility)
        (0 until b.history.childCount).map { b.history.getChildAt(it) }.forEach {
            assertEquals(48, it.width)
        }
        assertEquals(16, b.container.paddingLeft)
    }
}
