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
            listOf(CropRatio.FREE, CropRatio.ORIGINAL, CropRatio.SQUARE, CropRatio.FOUR_THREE,
                CropRatio.SIXTEEN_NINE, CropRatio.NINE_SIXTEEN),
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
    fun ndcCropFlipsTheYAxis() {
        assertArrayEquals(floatArrayOf(-1f, 1f, -1f, 1f), MediaEditGeometry.ndcCrop(0f, 0f, 1f, 1f), 0.0001f)
        // Left half, top quarter .. bottom: y=0.25 is NDC 0.5 (top), y=1 is -1.
        assertArrayEquals(floatArrayOf(-1f, 0f, -1f, 0.5f), MediaEditGeometry.ndcCrop(0f, 0.25f, 0.5f, 1f), 0.0001f)
        assertTrue(MediaEditGeometry.isFullFrame(0f, 0f, 1f, 1f))
        assertTrue(MediaEditGeometry.isFullFrame(0.0005f, 0f, 0.9995f, 1f))
        assertFalse(MediaEditGeometry.isFullFrame(0.1f, 0f, 1f, 1f))
    }

    @Test
    fun media3RotationIsCounterClockwise() {
        assertEquals(0f, MediaEditGeometry.media3Rotation(0), 0f)
        assertEquals(270f, MediaEditGeometry.media3Rotation(90), 0f)
        assertEquals(180f, MediaEditGeometry.media3Rotation(180), 0f)
        assertEquals(90f, MediaEditGeometry.media3Rotation(270), 0f)
        assertEquals(0f, MediaEditGeometry.media3Rotation(360), 0f)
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
