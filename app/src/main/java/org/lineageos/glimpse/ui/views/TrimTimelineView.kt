/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.util.AttributeSet
import android.view.View

/**
 * 剪辑 timeline of the video and GIF editors (round 15 ④⑤): a strip of
 * thumbnails with a start and an end handle and a playhead.
 */
class TrimTimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Kept range, as fractions of the clip. */
    var startFraction: Float = 0f
    var endFraction: Float = 1f

    /** Playback position, as a fraction of the clip. */
    var playheadFraction: Float = 0f

    /** Smallest kept range, as a fraction of the clip. */
    var minGapFraction: Float = 0f

    /** Range changed (by a handle drag when `fromUser`). */
    var onRangeChanged: ((start: Float, end: Float, fromUser: Boolean) -> Unit)? = null

    /** Tap / drag on the strip between the handles. */
    var onSeek: ((fraction: Float) -> Unit)? = null

    /** Width of each handle in px (16dp). */
    val handleWidthPx: Int get() = (HANDLE_WIDTH_DP * resources.displayMetrics.density).toInt()

    /** X of [fraction] on the thumbnail track (between the two handles). */
    @Suppress("UNUSED_PARAMETER")
    fun xForFraction(fraction: Float): Float = 0f

    @Suppress("UNUSED_PARAMETER")
    fun setThumbnails(thumbnails: List<Bitmap>) {
    }

    companion object {
        const val HANDLE_WIDTH_DP = 16
    }
}
