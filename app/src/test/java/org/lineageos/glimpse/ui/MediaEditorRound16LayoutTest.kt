/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.chip.ChipGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ui.views.AngleRulerView
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 16: the video / GIF editor shell laid out like the Google Photos
 * video editor: canvas, the ▷ 0:00 ──●── 1:21 playback bar, the current
 * tab's tools, a divider, the tab pills, then 取消 / 保存副本. No grey sheet.
 * The 裁剪 page is the image editor's crop row: 0° angle ruler, then
 * 比例 / 旋转 / 自由 and 重置 (no chips).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaEditorRound16LayoutTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private fun inflate(layout: Int): View = LayoutInflater.from(context).inflate(layout, null)

    @Test
    fun tabsSitAtTheBottomAboveCancelAndSaveCopy() {
        val root = inflate(R.layout.activity_media_editor)
        val content = root.findViewById<LinearLayout>(R.id.mediaEditorContent)
        fun index(id: Int): Int {
            val v = requireNotNull(root.findViewById<View>(id)) { "missing ${context.resources.getResourceEntryName(id)}" }
            var child = v
            while (child.parent !== content) child = child.parent as View
            return content.indexOfChild(child)
        }
        val playbar = index(R.id.mediaEditorPlaybar)
        val pages = index(R.id.mediaEditorPages)
        val divider = index(R.id.mediaEditorTabsDivider)
        val tabs = index(R.id.mediaEditorTabsScroll)
        assertEquals("the playback bar comes first, under the canvas", 0, playbar)
        assertTrue("order playbar $playbar < pages $pages < divider $divider < tabs $tabs",
            playbar < pages && pages < divider && divider < tabs)
        assertEquals("the tab pills are the last row of the panel", content.childCount - 1, tabs)

        val save = root.findViewById<TextView>(R.id.mediaEditorSave)
        assertEquals(context.getString(R.string.media_editor_save_copy), save.text.toString())
        assertFalse("保存副本 starts disabled", save.isEnabled)

        val panel = root.findViewById<View>(R.id.mediaEditorPanel)
        val bg = panel.background
        assertTrue("no grey sheet behind the tools: $bg",
            bg == null || (bg is ColorDrawable && bg.color == Color.BLACK))
    }

    @Test
    fun thePlaybackBarShowsTimesAndState() {
        assertEquals("0:00", MediaEditorPlaybar.formatTime(0))
        assertEquals("0:05", MediaEditorPlaybar.formatTime(5_400))
        assertEquals("1:21", MediaEditorPlaybar.formatTime(81_000))
        assertEquals("1:02:03", MediaEditorPlaybar.formatTime(3_723_000))

        val root = inflate(R.layout.activity_media_editor)
        val bar = MediaEditorPlaybar(root.findViewById(R.id.mediaEditorPlaybar))
        bar.setLength(81_000)
        bar.setPosition(5_000)
        assertEquals("1:21", root.findViewById<TextView>(R.id.mediaEditorDuration).text.toString())
        assertEquals("0:05", root.findViewById<TextView>(R.id.mediaEditorPosition).text.toString())
        val seek = root.findViewById<SeekBar>(R.id.mediaEditorSeek)
        assertEquals(81_000, seek.max)
        assertEquals(5_000, seek.progress)
        val play = root.findViewById<View>(R.id.mediaEditorPlay)
        bar.setPlaying(true)
        assertEquals(context.getString(R.string.media_editor_pause), play.contentDescription)
        bar.setPlaying(false)
        assertEquals(context.getString(R.string.media_editor_play), play.contentDescription)
        var toggled = 0
        bar.onTogglePlay = { toggled++ }
        assertTrue(play.performClick())
        assertEquals(1, toggled)
    }

    private fun findChipGroup(v: View): ChipGroup? {
        if (v is ChipGroup) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findChipGroup(v.getChildAt(i))?.let { return it }
        return null
    }

    @Test
    fun theCropPageIsTheImageEditorCropRow() {
        val page = inflate(R.layout.layout_media_editor_crop_page)
        val ruler = page.findViewById<AngleRulerView>(R.id.mediaEditorAngleRuler)
        assertNotNull("0° angle ruler", ruler)
        assertEquals("0°", page.findViewById<TextView>(R.id.mediaEditorAngleText).text.toString())
        val scroll = page.findViewById<HorizontalScrollView>(R.id.mediaEditorCropToolsScroll)
        val row = page.findViewById<LinearLayout>(R.id.mediaEditorCropToolsRow)
        assertNotNull(scroll)
        assertTrue(row.parent === scroll)
        assertEquals(
            listOf(R.id.mediaEditorRatioItem, R.id.rotateButton, R.id.mediaEditorFreeItem, R.id.mediaEditorCropReset),
            (0 until row.childCount).map { row.getChildAt(it).id },
        )
        assertEquals(
            context.getString(R.string.editor_adjust_reset),
            page.findViewById<TextView>(R.id.mediaEditorCropReset).text.toString(),
        )
        assertNull("no ratio chips any more", findChipGroup(page))
    }
}
