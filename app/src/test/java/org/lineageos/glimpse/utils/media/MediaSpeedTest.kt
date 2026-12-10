/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 17: the Google Photos style 1X button of the video and GIF editors.
 * One tap moves to the next speed, 0.5X → 1X → 1.5X → 2X → 4X and round
 * again; the video exporter re-times the frames and drops the audio.
 */
class MediaSpeedTest {

    @Test
    fun oneTapGoesToTheNextSpeedAndWrapsAround() {
        assertEquals(listOf(0.5f, 1f, 1.5f, 2f, 4f), MediaEditGeometry.SPEED_STEPS)
        assertEquals(1.5f, MediaEditGeometry.nextSpeed(1f), 0f)
        assertEquals(2f, MediaEditGeometry.nextSpeed(1.5f), 0f)
        assertEquals(4f, MediaEditGeometry.nextSpeed(2f), 0f)
        assertEquals(0.5f, MediaEditGeometry.nextSpeed(4f), 0f)
        assertEquals(1f, MediaEditGeometry.nextSpeed(0.5f), 0f)
        // A speed that is not a step (older GIF speeds) goes back to 1X.
        assertEquals(1f, MediaEditGeometry.nextSpeed(8f), 0f)
    }

    @Test
    fun theButtonReadsLikeGooglePhotos() {
        assertEquals("1X", MediaEditGeometry.speedLabel(1f))
        assertEquals("0.5X", MediaEditGeometry.speedLabel(0.5f))
        assertEquals("1.5X", MediaEditGeometry.speedLabel(1.5f))
        assertEquals("4X", MediaEditGeometry.speedLabel(4f))
    }

    @Test
    fun theExporterRetimesFramesFromTheTrimStart() {
        assertEquals(0L, MediaEditGeometry.speedOutputUs(1_000_000L, 1_000_000L, 2f))
        assertEquals(1_000_000L, MediaEditGeometry.speedOutputUs(3_000_000L, 1_000_000L, 2f))
        assertEquals(4_000_000L, MediaEditGeometry.speedOutputUs(3_000_000L, 1_000_000L, 0.5f))
        assertEquals(2_000_000L, MediaEditGeometry.speedOutputUs(3_000_000L, 1_000_000L, 1f))
    }

    @Test
    fun fastVideoStaysAtMostSixtyFramesASecond() {
        // At 4X a 30 fps clip would need 120 fps; frames closer than 1/60 s
        // to the last kept one are dropped.
        assertTrue(MediaEditGeometry.keepSpeedFrame(outputUs = 0L, lastKeptUs = null))
        assertFalse(MediaEditGeometry.keepSpeedFrame(outputUs = 8_333L, lastKeptUs = 0L))
        assertTrue(MediaEditGeometry.keepSpeedFrame(outputUs = 16_667L, lastKeptUs = 0L))
        assertEquals(60, MediaEditGeometry.speedFrameRate(30, 4f))
        assertEquals(15, MediaEditGeometry.speedFrameRate(30, 0.5f))
        assertEquals(30, MediaEditGeometry.speedFrameRate(30, 1f))
    }

    @Test
    fun aSpeedChangeIsAnEdit() {
        assertFalse(MediaEditState().isEdited)
        assertTrue(MediaEditState(speed = 2f).isEdited)
    }
}
