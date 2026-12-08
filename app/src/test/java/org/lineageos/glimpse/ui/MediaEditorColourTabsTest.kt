/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.slider.Slider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.lineageos.glimpse.utils.media.AdjustParameters
import org.lineageos.glimpse.utils.media.ImageFilter
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 16: 【调整】 (对比度 / 饱和度 / 色温, no 锐化 for video) and 【滤镜】
 * (the image editor's filters) pages of the video and GIF editors.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaEditorColourTabsTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    @Test
    fun adjustOffersContrastSaturationAndWarmth() {
        val page = LayoutInflater.from(context).inflate(R.layout.layout_media_editor_adjust_page, null)
        var last: AdjustParameters? = null
        val tab = MediaEditorAdjustTab(page) { last = it }
        val row = page.findViewById<LinearLayout>(R.id.mediaEditorAdjustRow)
        assertEquals(
            listOf(R.string.editor_adjust_contrast, R.string.editor_adjust_saturation, R.string.editor_adjust_temperature)
                .map { context.getString(it) },
            (0 until row.childCount).map { row.getChildAt(it).contentDescription?.toString() },
        )
        val slider = page.findViewById<Slider>(R.id.mediaEditorAdjustSlider)
        assertFalse("no slider before a tool is picked", slider.isShown)

        assertTrue(row.getChildAt(0).performClick())
        assertTrue(slider.visibility == View.VISIBLE)
        assertTrue(row.getChildAt(0).isSelected)
        slider.value = 40f
        assertEquals(AdjustParameters(contrast = 40), last)
        assertEquals(AdjustParameters(contrast = 40), tab.params)
        assertEquals("40", page.findViewById<TextView>(R.id.mediaEditorAdjustValue).text.toString())

        assertTrue(row.getChildAt(2).performClick())
        assertEquals("the slider follows the picked tool", 0f, slider.value, 0f)
        slider.value = -25f
        assertEquals(AdjustParameters(contrast = 40, temperature = -25), last)
    }

    @Test
    fun filtersAreTheImageEditorFilters() {
        val page = LayoutInflater.from(context).inflate(R.layout.layout_media_editor_filter_page, null)
        var last: ImageFilter? = null
        val tab = MediaEditorFilterTab(page) { last = it }
        tab.setSample(Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888))
        val row = page.findViewById<LinearLayout>(R.id.mediaEditorFilterRow)
        assertEquals(ImageFilter.entries.size, row.childCount)
        assertTrue(row.getChildAt(0).isSelected)
        val gray = row.getChildAt(ImageFilter.GRAYSCALE.ordinal)
        assertEquals(context.getString(R.string.editor_filter_grayscale), gray.contentDescription?.toString())
        assertTrue(gray.performClick())
        assertEquals(ImageFilter.GRAYSCALE, last)
        assertEquals(ImageFilter.GRAYSCALE, tab.filter)
        assertTrue(gray.isSelected)
        assertFalse(row.getChildAt(0).isSelected)
    }
}
