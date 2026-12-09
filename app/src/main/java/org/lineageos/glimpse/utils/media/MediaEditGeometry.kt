/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import androidx.annotation.StringRes
import org.lineageos.glimpse.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Shared maths of the video and GIF editors (round 15 ④⑤): 剪辑 (trim time)
 * ranges, 裁剪 (crop) ratio presets, and the conversion of the on-screen
 * crop into media3 effect coordinates.
 */
object MediaEditGeometry {

    /**
     * 裁剪 ratio presets, the same list as the image editor's ratio sheet:
     * 自由 / 原始 / 1:1 / 4:3 / 3:4 / 16:9 / 9:16 / 3:2 / 2:3 / 5:7.
     */
    enum class CropRatio(@StringRes val labelRes: Int) {
        FREE(R.string.ratio_free),
        ORIGINAL(R.string.ratio_original),
        SQUARE(R.string.ratio_square),
        FOUR_THREE(R.string.ratio_4_3),
        THREE_FOUR(R.string.ratio_3_4),
        SIXTEEN_NINE(R.string.ratio_16_9),
        NINE_SIXTEEN(R.string.ratio_9_16),
        THREE_TWO(R.string.ratio_3_2),
        TWO_THREE(R.string.ratio_2_3),
        FIVE_SEVEN(R.string.ratio_5_7);

        /** Width / height for a frame of [width] x [height]; 0 = free (CropImageView). */
        fun ratio(width: Int, height: Int): Float = when (this) {
            FREE -> 0f
            ORIGINAL -> if (width > 0 && height > 0) width.toFloat() / height else 0f
            SQUARE -> 1f
            FOUR_THREE -> 4f / 3f
            THREE_FOUR -> 3f / 4f
            SIXTEEN_NINE -> 16f / 9f
            NINE_SIXTEEN -> 9f / 16f
            THREE_TWO -> 3f / 2f
            TWO_THREE -> 2f / 3f
            FIVE_SEVEN -> 5f / 7f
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
        /** [rotation] plus 拉直, clockwise degrees. */
        val angle: Float = rotation.toFloat(),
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
        straighten: Float = 0f,
    ): PreviewPlacement {
        val r = ((rotation % 360) + 360) % 360
        val angle = r + straighten
        val uw = videoWidth.coerceAtLeast(1).toFloat()
        val uh = videoHeight.coerceAtLeast(1).toFloat()
        // Box around the upright video turned by the quarter turns and 拉直.
        val (rw, rh) = straightenedSize(uw, uh, angle)
        val cropW = rw * (cropRight - cropLeft).coerceAtLeast(0.001f)
        val cropH = rh * (cropBottom - cropTop).coerceAtLeast(0.001f)
        val scale = minOf(viewportWidth / cropW, viewportHeight / cropH)
        val cw = cropW * scale
        val ch = cropH * scale
        val fullW = rw * scale
        val fullH = rh * scale
        val centreX = -cropLeft * fullW + fullW / 2f
        val centreY = -cropTop * fullH + fullH / 2f
        // The player keeps the upright size and turns around its centre.
        val vw = uw * scale
        val vh = uh * scale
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
            angle = angle,
        )
    }

    /** Size of the box around a [width] x [height] frame turned by [degrees] (拉直). */
    fun straightenedSize(width: Float, height: Float, degrees: Float): Pair<Float, Float> {
        val rad = Math.toRadians(degrees.toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        return (width * c + height * s) to (width * s + height * c)
    }

    /**
     * Height of the largest centred rectangle of [aspect] (width / height)
     * inside a [width] x [height] frame turned by [degrees]: 拉直 crops in so
     * no empty corner shows.
     */
    fun inscribedHeight(width: Float, height: Float, aspect: Float, degrees: Float): Float {
        val rad = Math.toRadians(degrees.toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val a = aspect.coerceAtLeast(0.001f)
        return minOf(width / (a * c + s), height / (a * s + c))
    }

    /**
     * Where the exporter samples the coded frame: the output's corners
     * (top-left, top-right, bottom-left, bottom-right; x, y normalized to the
     * coded frame, top-down; may leave [0, 1] where a 拉直 corner is empty)
     * and the output size in pixels.
     */
    class SampleQuad(val corners: FloatArray, val width: Int, val height: Int)

    /**
     * The output stays in coded orientation (quarter turns are MP4
     * orientation metadata), so the crop chosen in the displayed box is
     * turned back by [totalRotation]; 拉直 commutes with the quarter turns and
     * is undone per corner.
     */
    fun sampleQuad(
        codedWidth: Int,
        codedHeight: Int,
        totalRotation: Int,
        straighten: Float,
        displayCrop: FloatArray?,
    ): SampleQuad {
        val w = codedWidth.coerceAtLeast(1).toFloat()
        val h = codedHeight.coerceAtLeast(1).toFloat()
        val (bw, bh) = straightenedSize(w, h, straighten)
        val c = displayCrop
            ?.takeUnless { isFullFrame(it[0], it[1], it[2], it[3]) }
            ?.let { displayCropToCoded(it[0], it[1], it[2], it[3], totalRotation) }
            ?: floatArrayOf(0f, 0f, 1f, 1f)
        val rad = Math.toRadians(straighten.toDouble())
        val cs = cos(rad).toFloat()
        val sn = sin(rad).toFloat()
        val corners = FloatArray(8)
        listOf(c[0] to c[1], c[2] to c[1], c[0] to c[3], c[2] to c[3]).forEachIndexed { i, (u, v) ->
            // Box point relative to the centre, then undo the clockwise turn (y down).
            val px = (u - 0.5f) * bw
            val py = (v - 0.5f) * bh
            corners[2 * i] = (px * cs + py * sn) / w + 0.5f
            corners[2 * i + 1] = (-px * sn + py * cs) / h + 0.5f
        }
        return SampleQuad(
            corners,
            even(((c[2] - c[0]) * bw).roundToInt()),
            even(((c[3] - c[1]) * bh).roundToInt()),
        )
    }

    /** Encoders want even sizes. */
    private fun even(value: Int): Int = (value - value % 2).coerceAtLeast(2)

    /** True when the normalized crop keeps the whole frame. */
    fun isFullFrame(left: Float, top: Float, right: Float, bottom: Float): Boolean =
        left <= FULL_FRAME_EPSILON && top <= FULL_FRAME_EPSILON &&
            right >= 1f - FULL_FRAME_EPSILON && bottom >= 1f - FULL_FRAME_EPSILON

    private const val FULL_FRAME_EPSILON = 0.002f

    /** Frame delay after a speed change, never below 20 ms (GIF players clamp faster frames). */
    fun speedDelayMs(delayMs: Int, speed: Float): Int =
        (delayMs / speed.coerceAtLeast(0.01f)).roundToInt().coerceAtLeast(20)

    /** Round 17: speeds of the Google Photos style 1X button, in tap order. */
    val SPEED_STEPS: List<Float> = listOf(0.5f, 1f, 1.5f, 2f, 4f)

    /** The speed after one tap; a speed that is not a step goes back to 1X. */
    fun nextSpeed(speed: Float): Float {
        val i = SPEED_STEPS.indexOfFirst { abs(it - speed) < 0.001f }
        return if (i < 0) 1f else SPEED_STEPS[(i + 1) % SPEED_STEPS.size]
    }

    /** "1X", "0.5X", "1.5X". */
    fun speedLabel(speed: Float): String {
        val whole = speed.roundToInt()
        return if (abs(speed - whole) < 0.001f) "${whole}X" else "${(speed * 10).roundToInt() / 10f}X"
    }

    /** Output time of a source frame at [ptsUs] once the trim starts at [startUs] and plays at [speed]. */
    fun speedOutputUs(ptsUs: Long, startUs: Long, speed: Float): Long =
        ((ptsUs - startUs) / speed.coerceAtLeast(0.01f).toDouble()).roundToLong()

    /** A sped-up copy keeps at most [MAX_SPEED_FPS] frames a second. */
    fun keepSpeedFrame(outputUs: Long, lastKeptUs: Long?): Boolean =
        lastKeptUs == null || outputUs - lastKeptUs >= 1_000_000L / MAX_SPEED_FPS - 1

    /** Frame rate of the copy: the source rate times [speed], at most [MAX_SPEED_FPS]. */
    fun speedFrameRate(sourceFps: Int, speed: Float): Int =
        (sourceFps * speed).roundToInt().coerceIn(1, MAX_SPEED_FPS)

    private const val MAX_SPEED_FPS = 60
}
