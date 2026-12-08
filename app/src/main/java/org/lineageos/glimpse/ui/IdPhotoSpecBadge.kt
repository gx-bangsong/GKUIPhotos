/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible

/**
 * Where the ID-photo spec (规格) summary lives: a floating badge over the
 * canvas in the single-column layout, a one-line caption at the top of the
 * tools column in the two-column (split-screen) layout.
 */
object IdPhotoSpecBadge {
    /** One-line caption, e.g. "1寸 · 25×35mm". */
    fun compactText(name: CharSequence, widthMm: Number, heightMm: Number): String =
        "$name · ${mm(widthMm)}×${mm(heightMm)}mm"

    private fun mm(value: Number): String {
        val d = value.toDouble()
        return if (d == Math.floor(d)) d.toLong().toString() else d.toString()
    }

    /**
     * Show the floating [badge] (single column) or the [caption] (two column);
     * in single column [crop] starts below the badge so the crop frame is
     * never covered.
     */
    fun place(twoColumn: Boolean, badge: View, crop: View, caption: TextView) {
        val topMargin = if (twoColumn) {
            badge.isVisible = false
            caption.isVisible = true
            // One line; the layout auto-sizes the text so "25×35mm" stays visible.
            caption.maxLines = 1
            caption.ellipsize = TextUtils.TruncateAt.END
            0
        } else {
            badge.isVisible = true
            caption.isVisible = false
            val badgeLp = badge.layoutParams as? ViewGroup.MarginLayoutParams
            badgeTop(badge, badgeLp) + measuredHeight(badge)
        }
        val lp = crop.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (lp.topMargin != topMargin) {
            lp.topMargin = topMargin
            crop.layoutParams = lp
        }
    }

    private fun badgeTop(badge: View, lp: ViewGroup.MarginLayoutParams?): Int = lp?.topMargin ?: 0

    /** The badge height for its current text, measured against its parent's width. */
    private fun measuredHeight(badge: View): Int {
        val parent = badge.parent as? View
        val available = parent?.let { it.width - it.paddingLeft - it.paddingRight }
            ?.takeIf { it > 0 } ?: badge.resources.displayMetrics.widthPixels
        badge.measure(
            View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return badge.measuredHeight
    }
}
