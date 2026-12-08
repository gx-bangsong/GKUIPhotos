/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 16: 拉直 (the 0° angle ruler of the 裁剪 tab, as in the image editor)
 * for the video and GIF editors: the box around the turned frame, the crop
 * that leaves no empty corner, the exporter's sampling quad and the preview.
 */
class MediaStraightenTest {

    private fun rad(deg: Float) = Math.toRadians(deg.toDouble())

    @Test
    fun straightenedSizeIsTheBoxAroundTheTurnedFrame() {
        val (w0, h0) = MediaEditGeometry.straightenedSize(1600f, 900f, 0f)
        assertEquals(1600f, w0, 0.01f)
        assertEquals(900f, h0, 0.01f)
        val (w90, h90) = MediaEditGeometry.straightenedSize(1600f, 900f, 90f)
        assertEquals(900f, w90, 0.05f)
        assertEquals(1600f, h90, 0.05f)
        val (w10, h10) = MediaEditGeometry.straightenedSize(1600f, 900f, 10f)
        assertEquals(1731.97f, w10, 0.1f)
        assertEquals(1164.17f, h10, 0.1f)
        val (wm, hm) = MediaEditGeometry.straightenedSize(1600f, 900f, -10f)
        assertEquals(w10, wm, 0.01f)
        assertEquals(h10, hm, 0.01f)
    }

    /** Is (x, y), relative to the centre of the turned frame, inside the frame? */
    private fun insideTurnedFrame(x: Double, y: Double, w: Float, h: Float, deg: Float, slack: Double = 0.5): Boolean {
        val c = cos(rad(deg))
        val s = sin(rad(deg))
        // Undo the clockwise turn (y down).
        val fx = x * c + y * s
        val fy = -x * s + y * c
        return abs(fx) <= w / 2 + slack && abs(fy) <= h / 2 + slack
    }

    @Test
    fun theStraightenCropNeverShowsAnEmptyCorner() {
        assertEquals(900f, MediaEditGeometry.inscribedHeight(1600f, 900f, 16f / 9f, 0f), 0.01f)
        assertEquals(900f, MediaEditGeometry.inscribedHeight(1600f, 900f, 1f, 0f), 0.01f)
        assertEquals(800f, MediaEditGeometry.inscribedHeight(1600f, 900f, 2f, 0f), 0.01f)
        for (deg in listOf(-30f, -7.5f, 3f, 12f, 45f)) {
            for (aspect in listOf(0.5f, 1f, 16f / 9f)) {
                val h = MediaEditGeometry.inscribedHeight(1600f, 900f, aspect, deg)
                assertTrue("$deg° $aspect: height $h", h > 0f && h < 900f)
                fun fits(height: Double): Boolean {
                    val hw = aspect * height / 2
                    val hh = height / 2
                    return listOf(-1.0, 1.0).all { sx ->
                        listOf(-1.0, 1.0).all { sy -> insideTurnedFrame(sx * hw, sy * hh, 1600f, 900f, deg) }
                    }
                }
                assertTrue("$deg° $aspect: crop leaves an empty corner", fits(h.toDouble()))
                assertFalse("$deg° $aspect: crop is not the largest", fits(h * 1.01))
            }
        }
    }

    @Test
    fun withoutEditsTheExporterSamplesTheWholeCodedFrame() {
        val q = MediaEditGeometry.sampleQuad(320, 240, 0, 0f, null)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f), q.corners, 0.0001f)
        assertEquals(320, q.width)
        assertEquals(240, q.height)
    }

    @Test
    fun quarterTurnsKeepTheRound15CropMaths() {
        // Coded 320x240 shown turned 90° (240x320); keep the middle half across.
        val q = MediaEditGeometry.sampleQuad(320, 240, 90, 0f, floatArrayOf(0.25f, 0f, 0.75f, 1f))
        // displayCropToCoded(90): (top, 1 - right, bottom, 1 - left) = (0, 0.25, 1, 0.75).
        assertArrayEquals(floatArrayOf(0f, 0.25f, 1f, 0.25f, 0f, 0.75f, 1f, 0.75f), q.corners, 0.0001f)
        assertEquals(320, q.width)
        assertEquals(120, q.height)
    }

    @Test
    fun aStraightenedExportStaysInsideTheFrame() {
        val w = 1920
        val h = 1080
        val deg = 10f
        val (bw, bh) = MediaEditGeometry.straightenedSize(w.toFloat(), h.toFloat(), deg)
        val aspect = 16f / 9f
        val ch = MediaEditGeometry.inscribedHeight(w.toFloat(), h.toFloat(), aspect, deg)
        val cw = aspect * ch
        val crop = floatArrayOf((bw - cw) / 2 / bw, (bh - ch) / 2 / bh, (bw + cw) / 2 / bw, (bh + ch) / 2 / bh)
        val q = MediaEditGeometry.sampleQuad(w, h, 0, deg, crop)
        q.corners.forEach { assertTrue("corner outside the frame: ${q.corners.toList()}", it in -0.001f..1.001f) }
        assertEquals(cw, q.width.toFloat(), 2f)
        assertEquals(ch, q.height.toFloat(), 2f)
        assertEquals(0, q.width % 2)
        assertEquals(0, q.height % 2)
        assertEquals(0.5f, (q.corners[0] + q.corners[2] + q.corners[4] + q.corners[6]) / 4, 0.001f)
        assertEquals(0.5f, (q.corners[1] + q.corners[3] + q.corners[5] + q.corners[7]) / 4, 0.001f)
        // The picture turns clockwise, so along the output's top edge the
        // coded frame is walked up and to the right.
        assertTrue("top-right must sit higher than top-left", q.corners[3] < q.corners[1])
        // An uncropped straighten keeps the whole box: its corners are empty.
        val loose = MediaEditGeometry.sampleQuad(w, h, 0, deg, null)
        assertTrue(loose.corners.any { it < 0f || it > 1f })
        assertEquals(bw, loose.width.toFloat(), 2f)
    }

    @Test
    fun thePreviewTurnsThePlayerByTheStraightenAngle() {
        val flat = MediaEditGeometry.previewPlacement(1600, 900, 90, 0f, 0f, 1f, 1f, 900, 1600)
        assertEquals(90f, flat.angle, 0f)

        val deg = 10f
        val (bw, bh) = MediaEditGeometry.straightenedSize(1600f, 900f, deg)
        val p = MediaEditGeometry.previewPlacement(1600, 900, 0, 0f, 0f, 1f, 1f, 800, 900, straighten = deg)
        assertEquals(deg, p.angle, 0.001f)
        assertEquals(bw / bh, p.containerWidth / p.containerHeight, 0.01f)
        assertTrue(p.containerWidth <= 800.5f && p.containerHeight <= 900.5f)
        val scale = p.containerWidth / bw
        // The player keeps the upright video size and is turned around its centre.
        assertEquals(1600f * scale, p.viewWidth, 0.5f)
        assertEquals(900f * scale, p.viewHeight, 0.5f)
        assertEquals(p.containerWidth / 2, p.viewLeft + p.viewWidth / 2, 0.5f)
        assertEquals(p.containerHeight / 2, p.viewTop + p.viewHeight / 2, 0.5f)

        val ch = MediaEditGeometry.inscribedHeight(1600f, 900f, 16f / 9f, deg)
        val cw = 16f / 9f * ch
        val cropped = MediaEditGeometry.previewPlacement(
            1600, 900, 0,
            (bw - cw) / 2 / bw, (bh - ch) / 2 / bh, (bw + cw) / 2 / bw, (bh + ch) / 2 / bh,
            800, 900, straighten = deg,
        )
        assertEquals(16f / 9f, cropped.containerWidth / cropped.containerHeight, 0.01f)
    }
}
