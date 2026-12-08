/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

/**
 * Round 16: what the video / GIF editor would change. Like Google Photos,
 * 保存副本 stays grey until this holds an edit.
 */
data class MediaEditState(
    val trimStart: Float = 0f,
    val trimEnd: Float = 1f,
    val muted: Boolean = false,
    val rotation: Int = 0,
    val straighten: Float = 0f,
    val crop: FloatArray? = null,
    val speed: Float = 1f,
    val filter: ImageFilter = ImageFilter.NONE,
    val adjust: AdjustParameters = AdjustParameters(),
) {
    /** True when saving would produce something different from the original. */
    val isEdited: Boolean
        get() = trimStart > EPSILON || trimEnd < 1f - EPSILON || muted ||
            ((rotation % 360) + 360) % 360 != 0 ||
            kotlin.math.abs(straighten) >= MIN_STRAIGHTEN ||
            (crop != null && !MediaEditGeometry.isFullFrame(crop[0], crop[1], crop[2], crop[3])) ||
            kotlin.math.abs(speed - 1f) > EPSILON ||
            filter != ImageFilter.NONE ||
            adjust.copy(sharpen = 0) != AdjustParameters()

    private companion object {
        const val EPSILON = 0.001f

        /** The ruler moves in 0.1° steps; anything smaller is noise. */
        const val MIN_STRAIGHTEN = 0.05f
    }
}
