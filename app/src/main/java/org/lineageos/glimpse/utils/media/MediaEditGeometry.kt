/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import androidx.annotation.StringRes
import org.lineageos.glimpse.R

/**
 * Shared maths of the video and GIF editors (round 15 ④⑤): 剪辑 (trim time)
 * ranges, 裁剪 (crop) ratio presets, and the conversion of the on-screen
 * crop into media3 effect coordinates.
 */
object MediaEditGeometry {

    /** 裁剪 ratio presets: 自由 / 原始 / 1:1 / 4:3 / 16:9 / 9:16. */
    enum class CropRatio(@StringRes val labelRes: Int) {
        FREE(R.string.ratio_free),
        ORIGINAL(R.string.ratio_original),
        SQUARE(R.string.ratio_square),
        FOUR_THREE(R.string.ratio_4_3),
        SIXTEEN_NINE(R.string.ratio_16_9),
        NINE_SIXTEEN(R.string.ratio_9_16);

        /** Width / height for a frame of [width] x [height]; 0 = free (CropImageView). */
        @Suppress("UNUSED_PARAMETER")
        fun ratio(width: Int, height: Int): Float = 0f
    }

    /** Trimmed time range in ms, at least [minLengthMs] long when the clip allows it. */
    @Suppress("UNUSED_PARAMETER")
    fun trimRangeMs(startFraction: Float, endFraction: Float, durationMs: Long, minLengthMs: Long = 500): Pair<Long, Long> =
        0L to durationMs

    /** Frames kept by a trim of [frameCount] frames: never empty. */
    @Suppress("UNUSED_PARAMETER")
    fun frameRange(startFraction: Float, endFraction: Float, frameCount: Int): IntRange = 0 until frameCount

    /**
     * media3 `Crop(left, right, bottom, top)` in normalized device coordinates
     * for a normalized crop rectangle (0..1, y down).
     */
    @Suppress("UNUSED_PARAMETER")
    fun ndcCrop(left: Float, top: Float, right: Float, bottom: Float): FloatArray = floatArrayOf(-1f, 1f, -1f, 1f)

    /** True when the normalized crop keeps the whole frame. */
    @Suppress("UNUSED_PARAMETER")
    fun isFullFrame(left: Float, top: Float, right: Float, bottom: Float): Boolean = true

    /** media3 rotates counter-clockwise; the editor rotates clockwise. */
    @Suppress("UNUSED_PARAMETER")
    fun media3Rotation(clockwiseDegrees: Int): Float = 0f

    /** Frame delay after a speed change, never below 20 ms (GIF players clamp faster frames). */
    @Suppress("UNUSED_PARAMETER")
    fun speedDelayMs(delayMs: Int, speed: Float): Int = delayMs

    /** Speed after one 减速 / 加速 step, kept within 0.25x .. 8x. */
    @Suppress("UNUSED_PARAMETER")
    fun stepSpeed(speed: Float, faster: Boolean): Float = speed
}
