/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import androidx.annotation.StringRes
import org.lineageos.glimpse.R
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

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
        fun ratio(width: Int, height: Int): Float = when (this) {
            FREE -> 0f
            ORIGINAL -> if (width > 0 && height > 0) width.toFloat() / height else 0f
            SQUARE -> 1f
            FOUR_THREE -> 4f / 3f
            SIXTEEN_NINE -> 16f / 9f
            NINE_SIXTEEN -> 9f / 16f
        }
    }

    /** Trimmed time range in ms, at least [minLengthMs] long when the clip allows it. */
    fun trimRangeMs(startFraction: Float, endFraction: Float, durationMs: Long, minLengthMs: Long = 500): Pair<Long, Long> {
        if (durationMs <= minLengthMs) return 0L to durationMs.coerceAtLeast(0L)
        val s = minOf(startFraction, endFraction).coerceIn(0f, 1f)
        val e = maxOf(startFraction, endFraction).coerceIn(0f, 1f)
        var start = (s * durationMs).roundToLong()
        var end = (e * durationMs).roundToLong()
        if (end - start < minLengthMs) {
            end = start + minLengthMs
            if (end > durationMs) {
                end = durationMs
                start = durationMs - minLengthMs
            }
        }
        return start to end
    }

    /** Frames kept by a trim of [frameCount] frames: never empty. */
    fun frameRange(startFraction: Float, endFraction: Float, frameCount: Int): IntRange {
        if (frameCount <= 0) return IntRange.EMPTY
        val s = minOf(startFraction, endFraction).coerceIn(0f, 1f)
        val e = maxOf(startFraction, endFraction).coerceIn(0f, 1f)
        val start = floor(s * frameCount).toInt().coerceIn(0, frameCount - 1)
        val end = (e * frameCount).roundToInt().coerceIn(start + 1, frameCount)
        return start until end
    }

    /**
     * media3 `Crop(left, right, bottom, top)` in normalized device coordinates
     * for a normalized crop rectangle (0..1, y down).
     */
    fun ndcCrop(left: Float, top: Float, right: Float, bottom: Float): FloatArray =
        floatArrayOf(2f * left - 1f, 2f * right - 1f, 1f - 2f * bottom, 1f - 2f * top)

    /** True when the normalized crop keeps the whole frame. */
    fun isFullFrame(left: Float, top: Float, right: Float, bottom: Float): Boolean =
        left <= FULL_FRAME_EPSILON && top <= FULL_FRAME_EPSILON &&
            right >= 1f - FULL_FRAME_EPSILON && bottom >= 1f - FULL_FRAME_EPSILON

    private const val FULL_FRAME_EPSILON = 0.002f

    /** media3 rotates counter-clockwise; the editor rotates clockwise. */
    fun media3Rotation(clockwiseDegrees: Int): Float {
        val cw = ((clockwiseDegrees % 360) + 360) % 360
        return ((360 - cw) % 360).toFloat()
    }

    /** Frame delay after a speed change, never below 20 ms (GIF players clamp faster frames). */
    fun speedDelayMs(delayMs: Int, speed: Float): Int =
        (delayMs / speed.coerceAtLeast(0.01f)).roundToInt().coerceAtLeast(20)

    /** Speed after one 减速 / 加速 step, kept within 0.25x .. 8x. */
    fun stepSpeed(speed: Float, faster: Boolean): Float =
        (if (faster) speed * 2f else speed / 2f).coerceIn(0.25f, 8f)
}
