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
     * The crop chosen on screen, normalized to the displayed frame (the coded
     * frame turned clockwise by [totalRotation]), mapped back to the coded
     * frame: left, top, right, bottom. The exporter crops the coded frame and
     * keeps the rotation as MP4 orientation metadata.
     */
    fun displayCropToCoded(left: Float, top: Float, right: Float, bottom: Float, totalRotation: Int): FloatArray =
        when (((totalRotation % 360) + 360) % 360) {
            90 -> floatArrayOf(top, 1f - right, bottom, 1f - left)
            180 -> floatArrayOf(1f - right, 1f - bottom, 1f - left, 1f - top)
            270 -> floatArrayOf(1f - bottom, left, 1f - top, right)
            else -> floatArrayOf(left, top, right, bottom)
        }

    /**
     * Where the video preview goes so it shows the 裁剪 result: [container]
     * (clipping, in viewport px) holds the player view of [viewWidth] x
     * [viewHeight] at ([viewLeft], [viewTop]) inside it, turned by [rotation].
     */
    data class PreviewPlacement(
        val containerLeft: Float,
        val containerTop: Float,
        val containerWidth: Float,
        val containerHeight: Float,
        val viewLeft: Float,
        val viewTop: Float,
        val viewWidth: Float,
        val viewHeight: Float,
        val rotation: Int,
    )

    /**
     * Fit the cropped, rotated video ([videoWidth] x [videoHeight] upright,
     * turned [rotation] clockwise, cropped to the normalized rectangle) into a
     * [viewportWidth] x [viewportHeight] preview.
     */
    fun previewPlacement(
        videoWidth: Int,
        videoHeight: Int,
        rotation: Int,
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float,
        viewportWidth: Int,
        viewportHeight: Int,
    ): PreviewPlacement {
        val r = ((rotation % 360) + 360) % 360
        val quarter = r % 180 != 0
        val rw = (if (quarter) videoHeight else videoWidth).coerceAtLeast(1).toFloat()
        val rh = (if (quarter) videoWidth else videoHeight).coerceAtLeast(1).toFloat()
        val cropW = rw * (cropRight - cropLeft).coerceAtLeast(0.001f)
        val cropH = rh * (cropBottom - cropTop).coerceAtLeast(0.001f)
        val scale = minOf(viewportWidth / cropW, viewportHeight / cropH)
        val cw = cropW * scale
        val ch = cropH * scale
        val fullW = rw * scale
        val fullH = rh * scale
        val centreX = -cropLeft * fullW + fullW / 2f
        val centreY = -cropTop * fullH + fullH / 2f
        val vw = if (quarter) fullH else fullW
        val vh = if (quarter) fullW else fullH
        return PreviewPlacement(
            containerLeft = (viewportWidth - cw) / 2f,
            containerTop = (viewportHeight - ch) / 2f,
            containerWidth = cw,
            containerHeight = ch,
            viewLeft = centreX - vw / 2f,
            viewTop = centreY - vh / 2f,
            viewWidth = vw,
            viewHeight = vh,
            rotation = r,
        )
    }

    /** True when the normalized crop keeps the whole frame. */
    fun isFullFrame(left: Float, top: Float, right: Float, bottom: Float): Boolean =
        left <= FULL_FRAME_EPSILON && top <= FULL_FRAME_EPSILON &&
            right >= 1f - FULL_FRAME_EPSILON && bottom >= 1f - FULL_FRAME_EPSILON

    private const val FULL_FRAME_EPSILON = 0.002f

    /** Frame delay after a speed change, never below 20 ms (GIF players clamp faster frames). */
    fun speedDelayMs(delayMs: Int, speed: Float): Int =
        (delayMs / speed.coerceAtLeast(0.01f)).roundToInt().coerceAtLeast(20)

    /** Speed after one 减速 / 加速 step, kept within 0.25x .. 8x. */
    fun stepSpeed(speed: Float, faster: Boolean): Float =
        (if (faster) speed * 2f else speed / 2f).coerceIn(0.25f, 8f)
}
