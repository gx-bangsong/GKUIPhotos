/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/** 裁剪 (rotate + crop) and 滤镜 applied to one GIF frame or video still. */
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
