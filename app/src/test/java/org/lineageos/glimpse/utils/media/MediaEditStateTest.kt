/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Round 16: 保存副本 stays grey until the video / GIF has an edit, like Google Photos. */
class MediaEditStateTest {

    @Test
    fun nothingChangedIsNotAnEdit() {
        assertFalse(MediaEditState().isEdited)
        assertFalse(MediaEditState(crop = floatArrayOf(0f, 0f, 1f, 1f)).isEdited)
        assertFalse(MediaEditState(straighten = 0.01f, rotation = 360).isEdited)
        assertFalse(MediaEditState(adjust = AdjustParameters(sharpen = 30)).isEdited)
    }

    @Test
    fun everyToolCountsAsAnEdit() {
        listOf(
            MediaEditState(trimStart = 0.1f),
            MediaEditState(trimEnd = 0.9f),
            MediaEditState(muted = true),
            MediaEditState(rotation = 90),
            MediaEditState(straighten = -3f),
            MediaEditState(crop = floatArrayOf(0.1f, 0f, 1f, 1f)),
            MediaEditState(speed = 2f),
            MediaEditState(filter = ImageFilter.SEPIA),
            MediaEditState(adjust = AdjustParameters(contrast = 10)),
        ).forEach { assertTrue("$it", it.isEdited) }
    }
}
