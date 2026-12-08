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
import org.lineageos.glimpse.R
import org.lineageos.glimpse.utils.media.MediaEditGeometry.CropRatio

/** Round 15 ④⑤: 剪辑 / 裁剪 maths shared by the video and GIF editors. */
class MediaEditGeometryTest {

    @Test
    fun cropRatioPresetsMatchTheEditorRow() {
        assertEquals(
            // Round 16: the same presets as the image editor's ratio sheet.
            listOf(CropRatio.FREE, CropRatio.ORIGINAL, CropRatio.SQUARE, CropRatio.FOUR_THREE,
                CropRatio.THREE_FOUR, CropRatio.SIXTEEN_NINE, CropRatio.NINE_SIXTEEN,
                CropRatio.THREE_TWO, CropRatio.TWO_THREE, CropRatio.FIVE_SEVEN),
            CropRatio.entries.toList(),
        )
        assertEquals(R.string.ratio_free, CropRatio.FREE.labelRes)
        assertEquals(0f, CropRatio.FREE.ratio(1920, 1080), 0f)
        assertEquals(1920f / 1080f, CropRatio.ORIGINAL.ratio(1920, 1080), 0.0001f)
        assertEquals(1080f / 1920f, CropRatio.ORIGINAL.ratio(1080, 1920), 0.0001f)
        assertEquals(1f, CropRatio.SQUARE.ratio(1920, 1080), 0f)
        assertEquals(4f / 3f, CropRatio.FOUR_THREE.ratio(1, 1), 0.0001f)
        assertEquals(16f / 9f, CropRatio.SIXTEEN_NINE.ratio(1, 1), 0.0001f)
        assertEquals(9f / 16f, CropRatio.NINE_SIXTEEN.ratio(1, 1), 0.0001f)
    }

    @Test
    fun trimRangeFollowsTheHandlesAndKeepsAMinimumLength() {
        assertEquals(2_500L to 7_500L, MediaEditGeometry.trimRangeMs(0.25f, 0.75f, 10_000))
        assertEquals(0L to 10_000L, MediaEditGeometry.trimRangeMs(0f, 1f, 10_000))
        // Handles on top of each other still keep half a second.
        val (s, e) = MediaEditGeometry.trimRangeMs(0.5f, 0.5f, 10_000)
        assertEquals(500L, e - s)
        assertTrue(s >= 0 && e <= 10_000)
        // ... clamped at the end of the clip.
        assertEquals(9_500L to 10_000L, MediaEditGeometry.trimRangeMs(1f, 1f, 10_000))
        // A clip shorter than the minimum is kept whole.
        assertEquals(0L to 300L, MediaEditGeometry.trimRangeMs(0.4f, 0.6f, 300))
        // Out-of-range or swapped fractions are clamped and ordered.
        assertEquals(0L to 10_000L, MediaEditGeometry.trimRangeMs(-1f, 2f, 10_000))
    }

    @Test
    fun frameRangeIsNeverEmpty() {
        assertEquals(0 until 10, MediaEditGeometry.frameRange(0f, 1f, 10))
        assertEquals(2 until 8, MediaEditGeometry.frameRange(0.2f, 0.8f, 10))
        assertEquals(1, MediaEditGeometry.frameRange(0.5f, 0.5f, 10).count())
        assertEquals(9 until 10, MediaEditGeometry.frameRange(1f, 1f, 10))
        assertEquals(0 until 1, MediaEditGeometry.frameRange(0f, 1f, 1))
    }

    @Test
    fun displayCropMapsBackToTheCodedFrame() {
        // Display = coded turned clockwise. The left third of the display ...
        val l = 0f; val t = 0f; val r = 1f / 3f; val b = 1f
        assertArrayEquals(floatArrayOf(0f, 0f, 1f / 3f, 1f), MediaEditGeometry.displayCropToCoded(l, t, r, b, 0), 0.0001f)
        // ... is the bottom third of a frame turned 90°,
        assertArrayEquals(floatArrayOf(0f, 2f / 3f, 1f, 1f), MediaEditGeometry.displayCropToCoded(l, t, r, b, 90), 0.0001f)
        // the right third of a frame turned 180°,
        assertArrayEquals(floatArrayOf(2f / 3f, 0f, 1f, 1f), MediaEditGeometry.displayCropToCoded(l, t, r, b, 180), 0.0001f)
        // and the top third of a frame turned 270°.
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f / 3f), MediaEditGeometry.displayCropToCoded(l, t, r, b, 270), 0.0001f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f / 3f), MediaEditGeometry.displayCropToCoded(l, t, r, b, -90), 0.0001f)
        assertTrue(MediaEditGeometry.isFullFrame(0f, 0f, 1f, 1f))
        assertTrue(MediaEditGeometry.isFullFrame(0.0005f, 0f, 0.9995f, 1f))
        assertFalse(MediaEditGeometry.isFullFrame(0.1f, 0f, 1f, 1f))
    }

    @Test
    fun previewPlacementShowsTheCropResult() {
        // 1600x900 video, no rotation, no crop, in a 800x900 viewport: fit width.
        val full = MediaEditGeometry.previewPlacement(1600, 900, 0, 0f, 0f, 1f, 1f, 800, 900)
        assertEquals(0f, full.containerLeft, 0.01f)
        assertEquals(800f, full.containerWidth, 0.01f)
        assertEquals(450f, full.containerHeight, 0.01f)
        assertEquals(225f, full.containerTop, 0.01f)
        assertEquals(0f, full.viewLeft, 0.01f)
        assertEquals(800f, full.viewWidth, 0.01f)

        // Square crop of the middle: the container is square and the player
        // view is shifted left so the crop lines up with it.
        val square = MediaEditGeometry.previewPlacement(1600, 900, 0, 0.21875f, 0f, 0.78125f, 1f, 800, 900)
        assertEquals(800f, square.containerWidth, 0.5f)
        assertEquals(800f, square.containerHeight, 0.5f)
        assertEquals(-0.21875f * square.viewWidth, square.viewLeft, 0.5f)

        // Turned 90°: portrait container, the unrotated view swaps its sides.
        val turned = MediaEditGeometry.previewPlacement(1600, 900, 90, 0f, 0f, 1f, 1f, 900, 1600)
        assertEquals(90, turned.rotation)
        assertEquals(900f, turned.containerWidth, 0.5f)
        assertEquals(1600f, turned.containerHeight, 0.5f)
        assertEquals(1600f, turned.viewWidth, 0.5f)
        assertEquals(900f, turned.viewHeight, 0.5f)
        // Centred on the container once rotated about its own centre.
        assertEquals(450f, turned.viewLeft + turned.viewWidth / 2f, 0.5f)
        assertEquals(800f, turned.viewTop + turned.viewHeight / 2f, 0.5f)
    }

    @Test
    fun speedChangesFrameDelaysWithinLimits() {
        assertEquals(50, MediaEditGeometry.speedDelayMs(100, 2f))
        assertEquals(200, MediaEditGeometry.speedDelayMs(100, 0.5f))
        assertEquals(20, MediaEditGeometry.speedDelayMs(30, 8f))
        assertEquals(2f, MediaEditGeometry.stepSpeed(1f, faster = true), 0f)
        assertEquals(0.5f, MediaEditGeometry.stepSpeed(1f, faster = false), 0f)
        assertEquals(8f, MediaEditGeometry.stepSpeed(8f, faster = true), 0f)
        assertEquals(0.25f, MediaEditGeometry.stepSpeed(0.25f, faster = false), 0f)
    }
}
