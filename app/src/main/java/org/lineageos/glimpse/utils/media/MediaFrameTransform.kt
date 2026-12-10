/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 裁剪 (rotate + 拉直 + crop) and 调整 / 滤镜 applied to one GIF frame or video still. */
object MediaFrameTransform {

    /**
     * Rotate [src] clockwise by [clockwise] degrees, then crop to [crop]
     * (normalized to the rotated frame). Returns [src] itself when nothing
     * changes.
     */
    fun rotateAndCrop(src: Bitmap, clockwise: Int, crop: RectF?): Bitmap {
        var out = src
        if (clockwise % 360 != 0) {
            val m = Matrix().apply { postRotate(clockwise.toFloat()) }
            out = Bitmap.createBitmap(out, 0, 0, out.width, out.height, m, true)
        }
        if (crop != null && !MediaEditGeometry.isFullFrame(crop.left, crop.top, crop.right, crop.bottom)) {
            val l = (crop.left * out.width).roundToInt().coerceIn(0, out.width - 1)
            val t = (crop.top * out.height).roundToInt().coerceIn(0, out.height - 1)
            val r = (crop.right * out.width).roundToInt().coerceIn(l + 1, out.width)
            val b = (crop.bottom * out.height).roundToInt().coerceIn(t + 1, out.height)
            out = Bitmap.createBitmap(out, l, t, r - l, b - t)
        }
        return out
    }

    /**
     * Round 16: turn [src] by [clockwise] quarter-turn degrees plus
     * [straighten] (拉直). A straightened frame sits in the box around it,
     * on black, like the video exporter's empty corners.
     */
    fun rotate(src: Bitmap, clockwise: Int, straighten: Float): Bitmap {
        if (abs(straighten) < 0.01f) return rotateAndCrop(src, clockwise, null)
        val angle = clockwise + straighten
        val (bw, bh) = MediaEditGeometry.straightenedSize(src.width.toFloat(), src.height.toFloat(), angle)
        val out = Bitmap.createBitmap(ceil(bw - 0.001f).toInt().coerceAtLeast(1), ceil(bh - 0.001f).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val m = Matrix().apply {
            postTranslate(-src.width / 2f, -src.height / 2f)
            postRotate(angle)
            postTranslate(out.width / 2f, out.height / 2f)
        }
        canvas.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** 裁剪 with 拉直: [rotate], then crop to [crop] (normalized to the turned box). */
    fun rotateAndCrop(src: Bitmap, clockwise: Int, straighten: Float, crop: RectF?): Bitmap {
        if (abs(straighten) < 0.01f) return rotateAndCrop(src, clockwise, crop)
        return rotateAndCrop(rotate(src, clockwise, straighten), 0, crop)
    }

    /** [src] through the 4x5 colour [matrix] (调整 + 滤镜); [src] itself for null. */
    fun grade(src: Bitmap, matrix: FloatArray?): Bitmap {
        if (matrix == null) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix))
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** [src] with [filter] applied; [src] itself for [ImageFilter.NONE]. */
    fun filter(src: Bitmap, filter: ImageFilter): Bitmap {
        if (filter == ImageFilter.NONE) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(filter.colorMatrix())
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }
}
