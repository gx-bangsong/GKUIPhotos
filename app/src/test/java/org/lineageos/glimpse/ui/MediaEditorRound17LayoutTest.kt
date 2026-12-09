/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 17, from the Google Photos screenshots:
 *  - 【视频】/【动图】: the trim timeline spans the column, "00:00 / 00:05" is
 *    centred under it, then one row of small icons (静音 or 上一帧 / 下一帧,
 *    the 1X speed button, and 导出帧 on the right). No hint text, no frame
 *    slider (it repeated the playback bar);
 *  - a round ▷ over the middle of the canvas;
 *  - 【裁剪】: three bare line icons (比例 / 旋转 / 自由), no circles, no labels,
 *    重置 on the right.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaEditorRound17LayoutTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private fun inflatePages(layout: Int): ViewGroup =
        FrameLayout(context).also { LayoutInflater.from(context).inflate(layout, it, true) }

    private fun <T : View> all(root: View, type: Class<T>): List<T> {
        val out = mutableListOf<T>()
        fun walk(v: View) {
            if (type.isInstance(v)) out += type.cast(v)!!
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun texts(root: View): List<String> = all(root, TextView::class.java).map { it.text.toString() }

    private fun checkTimelinePage(page: View, timeline: Int, label: Int, row: Int, icons: List<Int>, speed: Int) {
        val line = page.findViewById<View>(timeline)
        assertEquals("the timeline spans the column", ViewGroup.LayoutParams.MATCH_PARENT, line.layoutParams.width)
        assertTrue("nothing beside the timeline", line.parent === page)
        val time = page.findViewById<TextView>(label)
        assertNotNull(time)
        assertTrue("time centred under the timeline",
            (page as ViewGroup).indexOfChild(time) == page.indexOfChild(line) + 1)
        val tools = page.findViewById<LinearLayout>(row)
        assertTrue(tools.parent === page)
        val ids = (0 until tools.childCount).map { tools.getChildAt(it) }.filter { it.id != View.NO_ID }.map { it.id }
        assertEquals(icons, ids)
        assertEquals("1X", page.findViewById<TextView>(speed).text.toString())
        assertTrue("no trim hint any more", context.getString(R.string.media_editor_trim_hint) !in texts(page))
        assertTrue("no frame slider", all(page, SeekBar::class.java).isEmpty())
        val export = page.findViewById<View>(icons.last())
        assertEquals(context.getString(R.string.media_editor_export_frame), export.contentDescription?.toString())
    }

    @Test
    fun theVideoTabIsTimelineTimeAndOneIconRow() {
        val pages = inflatePages(R.layout.layout_video_editor_pages)
        val page = pages.findViewById<View>(R.id.videoPageVideo)
        checkTimelinePage(
            page, R.id.videoTrimTimeline, R.id.videoTimeLabel, R.id.videoToolsRow,
            listOf(R.id.videoMuteButton, R.id.videoSpeedButton, R.id.videoExportFrameButton),
            R.id.videoSpeedButton,
        )
    }

    @Test
    fun theGifTabIsTimelineTimeAndOneIconRowWithFrameSteps() {
        val pages = inflatePages(R.layout.layout_gif_editor_pages)
        val page = pages.findViewById<View>(R.id.gifPageAnimation)
        checkTimelinePage(
            page, R.id.gifTrimTimeline, R.id.gifTimeLabel, R.id.gifToolsRow,
            listOf(R.id.gifPrevFrameButton, R.id.gifNextFrameButton, R.id.gifSpeedButton, R.id.gifExportFrameButton),
            R.id.gifSpeedButton,
        )
        // By name: the id goes away with the buttons.
        val slower = context.resources.getIdentifier("speedSlowerButton", "id", context.packageName)
        assertTrue("the 减速 / 加速 buttons became the 1X button", slower == 0 || pages.findViewById<View>(slower) == null)
    }

    @Test
    fun theCanvasHasARoundPlayButtonInTheMiddle() {
        val root = LayoutInflater.from(context).inflate(R.layout.activity_media_editor, null)
        val play = root.findViewById<View>(R.id.mediaEditorCenterPlay)
        assertNotNull(play)
        assertTrue("on the canvas", play.parent === root.findViewById(R.id.mediaEditorPreview))
        assertEquals(context.getString(R.string.media_editor_play), play.contentDescription?.toString())
    }

    @Test
    fun theCropRowIsThreeBareIconsAndReset() {
        val page = LayoutInflater.from(context).inflate(R.layout.layout_media_editor_crop_page, null)
        for (id in listOf(R.id.mediaEditorRatioItem, R.id.rotateButton, R.id.mediaEditorFreeItem)) {
            val item = page.findViewById<View>(id)
            val name = context.resources.getResourceEntryName(id)
            assertTrue("$name has no label", all(item, TextView::class.java).isEmpty())
            val icons = all(item, ImageView::class.java)
            assertEquals("$name is one icon", 1, icons.size)
            var v: View = icons.single()
            while (true) {
                assertNull("$name has no circle behind the icon", if (v === item) null else v.background)
                if (v === item) break
                v = v.parent as View
            }
            assertNotNull("$name keeps its name for TalkBack", item.contentDescription)
        }
        assertEquals(
            context.getString(R.string.editor_adjust_reset),
            page.findViewById<TextView>(R.id.mediaEditorCropReset).text.toString(),
        )
    }
}
