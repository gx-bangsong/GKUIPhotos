/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.HorizontalScrollView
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
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Round 15 ⑥ (normal window): every editor category's row of round tools
 * (裁剪 / 调整 / 标记) is centred when it fits; when it does not, it still
 * scrolls, with equal padding on both sides, starting at the left edge (no
 * auto-scroll to the middle).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CenteredStripRowTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)
    private val density get() = context.resources.displayMetrics.density
    private val pad get() = (CenteredStripRow.SIDE_PADDING_DP * density).roundToInt()

    private fun fill(row: LinearLayout, count: Int) {
        row.removeAllViews()
        repeat(count) { row.addView(View(context), LinearLayout.LayoutParams(72, 60)) }
    }

    private fun layout(scroll: HorizontalScrollView, width: Int) {
        scroll.forceLayout()
        (scroll.getChildAt(0)).forceLayout()
        scroll.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        scroll.layout(0, 0, width, scroll.measuredHeight)
    }

    /** Gap between the scroll's left edge and the first tool, and last tool and right edge. */
    private fun gaps(scroll: HorizontalScrollView, row: LinearLayout): Pair<Int, Int> {
        val first = row.getChildAt(0)
        val last = row.getChildAt(row.childCount - 1)
        val left = row.left + first.left - scroll.scrollX
        val right = scroll.width - (row.left + last.right - scroll.scrollX)
        return left to right
    }

    private fun assertCentredAndOverflowing(name: String, scroll: HorizontalScrollView, row: LinearLayout) {
        CenteredStripRow.apply(scroll, row, centred = true)

        fill(row, 3)
        layout(scroll, 600)
        val (l, r) = gaps(scroll, row)
        assertTrue("$name: 3 tools not centred, gaps $l / $r", abs(l - r) <= 1 && l > pad)

        fill(row, 12)
        layout(scroll, 600)
        assertEquals("$name: left padding", pad, row.paddingLeft)
        assertEquals("$name: right padding", pad, row.paddingRight)
        assertTrue("$name: row must still scroll", row.width > scroll.width)
        assertEquals("$name: no auto-scroll", 0, scroll.scrollX)
        assertEquals("$name: starts at the left padding", pad, gaps(scroll, row).first)
        // Scrolled to the end, the last tool keeps the same padding.
        scroll.scrollTo(row.width - scroll.width, 0)
        assertEquals("$name: symmetric end padding", pad, gaps(scroll, row).second)
    }

    @Test
    fun aPlainRowIsCentredOrScrollsWithSymmetricPadding() {
        val scroll = HorizontalScrollView(context)
        val row = LinearLayout(context)
        scroll.addView(row)
        assertCentredAndOverflowing("plain", scroll, row)
    }

    @Test
    fun theRealSingleColumnStripsAreCentred() {
        val root = LayoutInflater.from(context).inflate(R.layout.activity_image_editor, null)
        listOf(
            "crop" to (R.id.cropToolsScroll to R.id.cropToolsRow),
            "adjust" to (R.id.adjustCarouselScroll to R.id.adjustToolItemsLayout),
            "markup" to (R.id.markupToolsScroll to R.id.markupToolsRow),
        ).forEach { (name, ids) ->
            val scroll = root.findViewById<HorizontalScrollView>(ids.first)
            val row = root.findViewById<LinearLayout>(ids.second)
            // Measure the strip on its own.
            (scroll.parent as? android.view.ViewGroup)?.removeView(scroll)
            assertCentredAndOverflowing(name, scroll, row)
        }
    }

    @Test
    fun turningCentringOffRestoresTheOriginalRow() {
        val scroll = HorizontalScrollView(context).apply { isFillViewport = false }
        val row = LinearLayout(context).apply { setPadding(3, 4, 5, 6) }
        scroll.addView(row)
        val gravity = row.gravity
        CenteredStripRow.apply(scroll, row, centred = true)
        CenteredStripRow.apply(scroll, row, centred = false)
        assertEquals(listOf(3, 4, 5, 6), listOf(row.paddingLeft, row.paddingTop, row.paddingRight, row.paddingBottom))
        assertEquals(gravity, row.gravity)
        assertEquals(false, scroll.isFillViewport)
    }
}
