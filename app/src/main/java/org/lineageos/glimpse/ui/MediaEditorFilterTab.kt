/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.lineageos.glimpse.R
import org.lineageos.glimpse.utils.media.ImageFilter
import kotlin.math.roundToInt

/**
 * Round 16: 【滤镜】 page of the video and GIF editors: the image editor's
 * filters as thumbnails of the current frame with their names; the picked
 * one is outlined.
 */
class MediaEditorFilterTab(page: View, private val onChanged: (ImageFilter) -> Unit) {
    private val context = page.context
    private val row: LinearLayout = page.findViewById(R.id.mediaEditorFilterRow)
    private val thumbs = mutableListOf<ImageView>()

    var filter = ImageFilter.NONE
        private set

    init {
        if (page is HorizontalScrollView) CenteredStripRow.apply(page, row, centred = true)
        val density = context.resources.displayMetrics.density
        val size = (56 * density).roundToInt()
        ImageFilter.entries.forEach { f ->
            val thumb = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                if (f != ImageFilter.NONE) colorFilter = ColorMatrixColorFilter(f.colorMatrix())
                val pad = (2 * density).roundToInt()
                setPadding(pad, pad, pad, pad)
            }
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(labelOf(f))
                setPadding((6 * density).roundToInt(), 0, (6 * density).roundToInt(), 0)
                addView(thumb, LinearLayout.LayoutParams(size, size))
                addView(TextView(context).apply {
                    text = context.getString(labelOf(f))
                    maxLines = 1
                    textSize = 12f
                    setTextColor(0xFFE3E3E3.toInt())
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = (4 * density).roundToInt() })
                setOnClickListener { select(f, notify = true) }
            }
            row.addView(item)
            thumbs += thumb
        }
        select(ImageFilter.NONE, notify = false)
    }

    /** A small copy of the current frame for the thumbnails. */
    fun setSample(frame: Bitmap) {
        val side = (112 * context.resources.displayMetrics.density / 2).roundToInt().coerceAtLeast(16)
        val scale = side / minOf(frame.width, frame.height).coerceAtLeast(1).toFloat()
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                frame,
                (frame.width * scale).roundToInt().coerceAtLeast(1),
                (frame.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            frame
        }
        thumbs.forEach { it.setImageBitmap(small) }
    }

    private fun select(f: ImageFilter, notify: Boolean) {
        filter = f
        val density = context.resources.displayMetrics.density
        ImageFilter.entries.forEachIndexed { i, entry ->
            val on = entry == f
            (row.getChildAt(i)).isSelected = on
            thumbs[i].background = GradientDrawable().apply {
                cornerRadius = 12 * density
                setColor(0xFF282A2C.toInt())
                if (on) setStroke((2 * density).roundToInt(), 0xFFA8C7FA.toInt())
            }
        }
        if (notify) onChanged(f)
    }

    companion object {
        fun labelOf(f: ImageFilter): Int = when (f) {
            ImageFilter.NONE -> R.string.editor_filter_none
            ImageFilter.GRAYSCALE -> R.string.editor_filter_grayscale
            ImageFilter.SEPIA -> R.string.editor_filter_sepia
            ImageFilter.INVERT -> R.string.editor_filter_invert
            ImageFilter.WARM -> R.string.editor_filter_warm
            ImageFilter.COOL -> R.string.editor_filter_cool
        }
    }
}
