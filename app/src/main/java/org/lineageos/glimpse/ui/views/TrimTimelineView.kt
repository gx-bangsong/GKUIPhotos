/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.google.android.material.color.MaterialColors
import kotlin.math.abs

/**
 * 剪辑 timeline of the video and GIF editors (round 15 ④⑤), in the style of
 * Google Photos: a strip of thumbnails framed by a start and an end handle,
 * with the trimmed-away parts dimmed and a playhead line. Dragging a handle
 * trims; a tap or drag between the handles moves the playhead.
 */
class TrimTimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Kept range, as fractions of the clip. */
    var startFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, (endFraction - minGapFraction).coerceAtLeast(0f))
            if (field == clamped) return
            field = clamped
            invalidate()
        }

    var endFraction: Float = 1f
        set(value) {
            val clamped = value.coerceIn((startFraction + minGapFraction).coerceAtMost(1f), 1f)
            if (field == clamped) return
            field = clamped
            invalidate()
        }

    /** Playback position, as a fraction of the clip. */
    var playheadFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field == clamped) return
            field = clamped
            invalidate()
        }

    /** Smallest kept range, as a fraction of the clip. */
    var minGapFraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** Range changed (by a handle drag when `fromUser`). */
    var onRangeChanged: ((start: Float, end: Float, fromUser: Boolean) -> Unit)? = null

    /** Tap / drag on the strip between the handles. */
    var onSeek: ((fraction: Float) -> Unit)? = null

    /** Width of each handle in px (16dp). */
    val handleWidthPx: Int get() = (HANDLE_WIDTH_DP * resources.displayMetrics.density).toInt()

    private val density get() = resources.displayMetrics.density
    private val trackLeft get() = handleWidthPx.toFloat()
    private val trackWidth get() = (width - 2f * handleWidthPx).coerceAtLeast(1f)

    /** X of [fraction] on the thumbnail track (between the two handles). */
    fun xForFraction(fraction: Float): Float = trackLeft + fraction.coerceIn(0f, 1f) * trackWidth

    private fun fractionForX(x: Float): Float = ((x - trackLeft) / trackWidth).coerceIn(0f, 1f)

    private var thumbnails: List<Bitmap> = emptyList()

    fun setThumbnails(thumbnails: List<Bitmap>) {
        this.thumbnails = thumbnails
        invalidate()
    }

    /** Set both ends at once, e.g. when restoring state; reported with `fromUser = false`. */
    fun setRange(start: Float, end: Float) {
        endFraction = 1f
        startFraction = start
        endFraction = end
        onRangeChanged?.invoke(startFraction, endFraction, false)
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    private val accent = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.WHITE)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    private val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@TrimTimelineView, com.google.android.material.R.attr.colorOnPrimary, Color.BLACK)
        strokeCap = Paint.Cap.ROUND
    }
    private val dimPaint = Paint().apply { color = 0xB3000000.toInt() }
    private val emptyPaint = Paint().apply { color = 0xFF2A2A2A.toInt() }
    private val playheadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val clip = Path()
    private val src = Rect()
    private val dst = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val top = paddingTop.toFloat() + BORDER_DP * density
        val bottom = height - paddingBottom.toFloat() - BORDER_DP * density
        if (bottom <= top) return
        val left = trackLeft
        val right = trackLeft + trackWidth
        val radius = 8f * density

        // Thumbnails, cropped to equal cells.
        canvas.save()
        clip.reset()
        clip.addRoundRect(left, top, right, bottom, radius / 2, radius / 2, Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.drawRect(left, top, right, bottom, emptyPaint)
        if (thumbnails.isNotEmpty()) {
            val cell = (right - left) / thumbnails.size
            thumbnails.forEachIndexed { i, bmp ->
                if (bmp.isRecycled) return@forEachIndexed
                val cellH = bottom - top
                // Centre-crop the bitmap to the cell aspect.
                val cellAspect = cell / cellH
                val bmpAspect = bmp.width.toFloat() / bmp.height
                if (bmpAspect > cellAspect) {
                    val w = (bmp.height * cellAspect).toInt().coerceAtLeast(1)
                    src.set((bmp.width - w) / 2, 0, (bmp.width + w) / 2, bmp.height)
                } else {
                    val h = (bmp.width / cellAspect).toInt().coerceAtLeast(1)
                    src.set(0, (bmp.height - h) / 2, bmp.width, (bmp.height + h) / 2)
                }
                dst.set(left + i * cell, top, left + (i + 1) * cell, bottom)
                canvas.drawBitmap(bmp, src, dst, bitmapPaint)
            }
        }
        // Dim the trimmed-away parts.
        val startX = xForFraction(startFraction)
        val endX = xForFraction(endFraction)
        canvas.drawRect(left, top, startX, bottom, dimPaint)
        canvas.drawRect(endX, top, right, bottom, dimPaint)
        canvas.restore()

        // Frame: top / bottom borders and the two handles.
        val border = BORDER_DP * density
        val outerTop = top - border
        val outerBottom = bottom + border
        canvas.drawRect(startX, outerTop, endX, top, handlePaint)
        canvas.drawRect(startX, bottom, endX, outerBottom, handlePaint)
        val h = handleWidthPx.toFloat()
        canvas.drawRoundRect(startX - h, outerTop, startX, outerBottom, radius, radius, handlePaint)
        canvas.drawRect(startX - h / 2, outerTop, startX, outerBottom, handlePaint)
        canvas.drawRoundRect(endX, outerTop, endX + h, outerBottom, radius, radius, handlePaint)
        canvas.drawRect(endX, outerTop, endX + h / 2, outerBottom, handlePaint)
        gripPaint.strokeWidth = 2f * density
        val gripTop = (outerTop + outerBottom) / 2 - 6 * density
        val gripBottom = (outerTop + outerBottom) / 2 + 6 * density
        canvas.drawLine(startX - h / 2, gripTop, startX - h / 2, gripBottom, gripPaint)
        canvas.drawLine(endX + h / 2, gripTop, endX + h / 2, gripBottom, gripPaint)

        // Playhead.
        val px = xForFraction(playheadFraction)
        if (px in startX..endX) {
            val w = 1.5f * density
            canvas.drawRoundRect(px - w, outerTop - border, px + w, outerBottom + border, w, w, playheadPaint)
        }
    }

    // ------------------------------------------------------------------
    // Touch
    // ------------------------------------------------------------------

    private enum class Target { NONE, START, END, SEEK }

    private var target = Target.NONE
    private var grabOffset = 0f
    private var downX = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                val startX = xForFraction(startFraction)
                val endX = xForFraction(endFraction)
                val h = handleWidthPx
                val extra = 8f * density
                val onStart = event.x >= startX - h - extra && event.x <= startX + extra
                val onEnd = event.x >= endX - extra && event.x <= endX + h + extra
                target = when {
                    onStart && onEnd -> if (abs(event.x - startX) < abs(event.x - endX)) Target.START else Target.END
                    onStart -> Target.START
                    onEnd -> Target.END
                    else -> Target.SEEK
                }
                grabOffset = when (target) {
                    Target.START -> startX - event.x
                    Target.END -> endX - event.x
                    else -> 0f
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                if (target == Target.SEEK) seekTo(event.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                when (target) {
                    Target.START -> {
                        startFraction = fractionForX(event.x + grabOffset)
                        onRangeChanged?.invoke(startFraction, endFraction, true)
                    }
                    Target.END -> {
                        endFraction = fractionForX(event.x + grabOffset)
                        onRangeChanged?.invoke(startFraction, endFraction, true)
                    }
                    Target.SEEK -> if (abs(event.x - downX) > 0f) seekTo(event.x)
                    Target.NONE -> Unit
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (target == Target.SEEK) seekTo(event.x)
                if (abs(event.x - downX) < touchSlop) performClick()
                target = Target.NONE
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                target = Target.NONE
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun seekTo(x: Float) {
        val fraction = fractionForX(x).coerceIn(startFraction, endFraction)
        playheadFraction = fraction
        onSeek?.invoke(fraction)
    }

    companion object {
        const val HANDLE_WIDTH_DP = 16
        private const val BORDER_DP = 3
    }
}
