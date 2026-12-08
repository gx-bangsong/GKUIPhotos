/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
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

/** Round 15 ④⑤: the shared tab row of the video and GIF editors. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaEditorTabsTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    @Test
    fun oneTabPerPageAndOnlyTheSelectedPageShows() {
        val row = LinearLayout(context)
        val pages = List(3) { View(context) }
        val picked = mutableListOf<Int>()
        val tabs = MediaEditorTabs(row, listOf("动图", "裁剪", "滤镜"), pages) { picked += it }

        assertEquals(3, row.childCount)
        assertEquals(listOf("动图", "裁剪", "滤镜"), tabs.tabs.map { it.text.toString() })
        assertEquals(Gravity.CENTER_HORIZONTAL, row.gravity and Gravity.HORIZONTAL_GRAVITY_MASK)
        assertEquals(0, tabs.selected)
        assertEquals(listOf(true, false, false), pages.map { it.isVisible })
        assertTrue(tabs.tabs[0].isSelected)
        // 48dp touch target.
        assertTrue(tabs.tabs.all { it.minHeight >= (48 * context.resources.displayMetrics.density).toInt() })

        tabs.tabs[2].performClick()
        assertEquals(2, tabs.selected)
        assertEquals(listOf(false, false, true), pages.map { it.isVisible })
        assertFalse(tabs.tabs[0].isSelected)
        assertTrue(tabs.tabs[2].isSelected)
        assertEquals(listOf(2), picked)

        // Re-selecting the current tab does not notify again.
        tabs.select(2)
        assertEquals(listOf(2), picked)
    }
}
