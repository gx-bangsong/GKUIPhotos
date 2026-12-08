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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * Round 16 ②: in the image editor's 【工具】 strip, 证件照 and 水印 sat 48dp
 * apart (24dp margin on each side of each item) while the 调整 and 标记
 * icons sit side by side in cells of one shared width. In a single column
 * the two tools must use the same cells: no extra margin, one item width,
 * centred. The two-column (vertical) strip keeps its original layout.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolsStripSpacingTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private fun strip(): LinearLayout {
        val root = LayoutInflater.from(context).inflate(R.layout.activity_image_editor, null)
        val strip = root.findViewById<LinearLayout>(R.id.stripTools)
        (strip.parent as ViewGroup).removeView(strip)
        strip.visibility = View.VISIBLE
        return strip
    }

    private fun layout(strip: LinearLayout, width: Int) {
        strip.forceLayout()
        for (i in 0 until strip.childCount) strip.getChildAt(i).forceLayout()
        strip.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        strip.layout(0, 0, width, strip.measuredHeight)
    }

    private fun centreX(v: View) = (v.left + v.right) / 2f

    @Test
    fun singleColumnToolsUseTheAdjustRowCells() {
        val strip = strip()
        val itemWidth = (72 * context.resources.displayMetrics.density).toInt()
        ToolsStripSpacing.apply(strip, itemWidth, twoColumn = false)
        layout(strip, 1080)
        val idPhoto = strip.findViewById<View>(R.id.toolIdPhotoItem)
        val watermark = strip.findViewById<View>(R.id.toolWatermarkItem)
        listOf(idPhoto, watermark).forEach { item ->
            val lp = item.layoutParams as LinearLayout.LayoutParams
            assertEquals("no extra side margin", 0, lp.marginStart + lp.marginEnd + lp.leftMargin + lp.rightMargin)
            assertEquals("same cell width as the adjust row", itemWidth, item.width)
        }
        // Neighbouring icons are exactly one cell apart, like 调整 / 标记.
        assertEquals(itemWidth.toFloat(), centreX(watermark) - centreX(idPhoto), 1f)
        // And the pair is centred.
        val leftGap = idPhoto.left
        val rightGap = strip.width - watermark.right
        assertTrue("tools not centred: $leftGap / $rightGap", abs(leftGap - rightGap) <= 1)
    }

    @Test
    fun twoColumnRestoresTheVerticalList() {
        val strip = strip()
        val idPhoto = strip.findViewById<View>(R.id.toolIdPhotoItem)
        val before = (idPhoto.layoutParams as LinearLayout.LayoutParams).let { Triple(it.width, it.marginStart, it.marginEnd) }
        ToolsStripSpacing.apply(strip, 200, twoColumn = false)
        ToolsStripSpacing.apply(strip, 200, twoColumn = true)
        val after = (idPhoto.layoutParams as LinearLayout.LayoutParams).let { Triple(it.width, it.marginStart, it.marginEnd) }
        assertEquals(before, after)
    }
}
