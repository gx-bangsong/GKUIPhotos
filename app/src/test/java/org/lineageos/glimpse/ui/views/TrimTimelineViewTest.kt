/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.views

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 15 ④⑤: the 剪辑 timeline. Dragging the start / end handle trims the
 * clip; a tap between the handles moves the playhead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrimTimelineViewTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)

    private fun view(): TrimTimelineView = TrimTimelineView(context).apply {
        measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(56, View.MeasureSpec.EXACTLY),
        )
        layout(0, 0, 400, 56)
    }

    private fun TrimTimelineView.drag(fromX: Float, toX: Float) {
        val t = SystemClock.uptimeMillis()
        dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fromX, 28f, 0))
        dispatchTouchEvent(MotionEvent.obtain(t, t + 16, MotionEvent.ACTION_MOVE, (fromX + toX) / 2, 28f, 0))
        dispatchTouchEvent(MotionEvent.obtain(t, t + 32, MotionEvent.ACTION_MOVE, toX, 28f, 0))
        dispatchTouchEvent(MotionEvent.obtain(t, t + 48, MotionEvent.ACTION_UP, toX, 28f, 0))
    }

    @Test
    fun theTrackLiesBetweenTheTwoHandles() {
        val v = view()
        val h = v.handleWidthPx
        assertEquals(h.toFloat(), v.xForFraction(0f), 0.5f)
        assertEquals(400f - h, v.xForFraction(1f), 0.5f)
        assertEquals(200f, v.xForFraction(0.5f), 0.5f)
    }

    @Test
    fun draggingTheStartHandleTrimsTheBeginning() {
        val v = view()
        var reported: Triple<Float, Float, Boolean>? = null
        v.onRangeChanged = { s, e, user -> reported = Triple(s, e, user) }
        val grab = v.xForFraction(0f) - v.handleWidthPx / 2f
        v.drag(grab, grab + (v.xForFraction(0.25f) - v.xForFraction(0f)))
        assertEquals(0.25f, v.startFraction, 0.01f)
        assertEquals(1f, v.endFraction, 0f)
        assertNotNull(reported)
        assertEquals(0.25f, reported!!.first, 0.01f)
        assertTrue("reported as a user change", reported!!.third)
    }

    @Test
    fun theEndHandleStopsAtTheMinimumGapAfterTheStart() {
        val v = view()
        v.minGapFraction = 0.1f
        v.startFraction = 0.25f
        val grab = v.xForFraction(1f) + v.handleWidthPx / 2f
        v.drag(grab, v.xForFraction(0.05f) + v.handleWidthPx / 2f)
        assertEquals(0.35f, v.endFraction, 0.01f)
        assertEquals(0.25f, v.startFraction, 0f)
    }

    @Test
    fun aTapBetweenTheHandlesSeeks() {
        val v = view()
        var seek = -1f
        v.onSeek = { seek = it }
        val x = v.xForFraction(0.6f)
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, 28f, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_UP, x, 28f, 0))
        assertEquals(0.6f, seek, 0.01f)
        assertEquals(0.6f, v.playheadFraction, 0.01f)
        assertEquals(0f, v.startFraction, 0f)
        assertEquals(1f, v.endFraction, 0f)
    }

    @Test
    fun settingTheRangeInCodeIsClamped() {
        val v = view()
        v.minGapFraction = 0.2f
        v.endFraction = 0.5f
        v.startFraction = 0.9f
        assertEquals(0.3f, v.startFraction, 0.0001f)
        v.startFraction = -1f
        assertEquals(0f, v.startFraction, 0f)
        v.endFraction = 2f
        assertEquals(1f, v.endFraction, 0f)
    }
}
