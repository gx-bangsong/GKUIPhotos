/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.constraintlayout.widget.ConstraintLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 9: the two-column crop row (旋转/翻转/重置) must fit the right
 * column without a horizontal scroll on **both** layout trees — a
 * portrait-opened activity keeps the default tree after rotating to
 * landscape (configChanges, no re-inflation), where the single-column
 * spacing (14dp margins + 64dp floors) used to make the row 238dp
 * against a 176dp column, so the first visit needed a scroll to reach
 * 重置.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CropRowFitTest {

    @Test
    fun twoColumnCropRowFitsTheDefaultTreeKeptAcrossRotation() {
        assertCropRowFits(w800 = false)
    }

    @Test
    @Config(qualifiers = "w800dp")
    fun twoColumnCropRowFitsTheWideTree() {
        assertCropRowFits(w800 = true)
    }

    private fun assertCropRowFits(w800: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse_MediaViewer)
        val root = LayoutInflater.from(context)
            .inflate(R.layout.activity_image_editor, null) as ConstraintLayout

        EditorLayoutSwitcher.apply(root, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN)

        val strip = root.findViewById<ViewGroup>(R.id.stripCrop)
        val tools = root.findViewById<HorizontalScrollView>(R.id.cropToolsScroll)
        val angleText = root.findViewById<View>(R.id.cropAngleText)
        val ruler = root.findViewById<View>(R.id.cropAngleRuler)
        val anchor = root.findViewById<ViewGroup>(R.id.cropRulerAnchor)
        val ratioItem = root.findViewById<View>(R.id.cropRatioItem)
        val rotateItem = root.findViewById<View>(R.id.cropRotateItem)
        val density = context.resources.displayMetrics.density

        // Mirror applyDeckPresentation's two-column crop handling.
        strip.visibility = View.VISIBLE
        ratioItem.visibility = View.GONE
        DeckPanelOps.applyCropOrder(strip, tools, angleText, ruler, true, anchor)
        DeckPanelOps.applyCropRowSpacing(tools, true, density)

        root.measure(
            View.MeasureSpec.makeMeasureSpec(832, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(384, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 832, 384)

        assertTrue("crop tools row not laid out", tools.width > 0)
        val row = tools.getChildAt(0) as LinearLayout
        var content = 0
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as LinearLayout.LayoutParams
            content += lp.marginStart + child.width + lp.marginEnd
        }
        assertTrue(
            "crop row content ${content}dp exceeds viewport ${tools.width}dp",
            content <= tools.width,
        )

        // Single-column must round-trip to the tree's original spacing so
        // portrait stays pixel-identical (14dp margins on the default tree,
        // 0dp on the wide tree).
        DeckPanelOps.applyCropRowSpacing(tools, false, density)
        val restored = (rotateItem.layoutParams as LinearLayout.LayoutParams).marginStart
        val expected = if (w800) 0 else (14 * density).toInt()
        assertEquals("single-column margins must round-trip", expected, restored)
    }
}
