/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.isVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 15 ①: the ID-photo spec badge covered the top of the crop frame.
 * Split (two-column): a one-line caption at the top of the tools column.
 * Full screen (single column): the floating badge stays and the crop view
 * starts below it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IdPhotoSpecBadgeTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    @Test
    fun compactTextIsNameAndMillimetres() {
        assertEquals("1寸 · 25×35mm", IdPhotoSpecBadge.compactText("1寸", 25, 35))
        assertEquals("Passport · 35×45mm", IdPhotoSpecBadge.compactText("Passport", 35, 45))
    }

    private class Tree(context: android.content.Context) {
        val canvas = FrameLayout(context)
        val crop = View(context)
        val badge = TextView(context).apply { text = "1寸 · 295×413 px · 300 DPI (25×35mm)"; textSize = 12f }
        val caption = TextView(context)

        init {
            canvas.addView(crop, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            canvas.addView(badge, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 12 })
        }

        fun layout() {
            canvas.forceLayout(); crop.forceLayout(); badge.forceLayout()
            canvas.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY))
            canvas.layout(0, 0, 400, 700)
        }
    }

    @Test
    fun singleColumnKeepsTheBadgeAndStartsTheCropBelowIt() {
        val t = Tree(context)
        t.layout()
        IdPhotoSpecBadge.place(twoColumn = false, badge = t.badge, crop = t.crop, caption = t.caption)
        t.layout()
        assertTrue(t.badge.isVisible)
        assertFalse(t.caption.isVisible)
        assertTrue("badge has a height", t.badge.height > 0)
        assertTrue("crop top ${t.crop.top} under badge bottom ${t.badge.bottom}", t.crop.top >= t.badge.bottom)
        assertEquals(700, t.crop.bottom)
    }

    @Test
    fun twoColumnMovesTheSpecToAOneLineCaption() {
        val t = Tree(context)
        IdPhotoSpecBadge.place(twoColumn = false, badge = t.badge, crop = t.crop, caption = t.caption)
        IdPhotoSpecBadge.place(twoColumn = true, badge = t.badge, crop = t.crop, caption = t.caption)
        t.layout()
        assertFalse(t.badge.isVisible)
        assertTrue(t.caption.isVisible)
        assertEquals(1, t.caption.maxLines)
        assertEquals(android.text.TextUtils.TruncateAt.END, t.caption.ellipsize)
        assertEquals("crop fills the canvas again", 0, t.crop.top)
    }
}
