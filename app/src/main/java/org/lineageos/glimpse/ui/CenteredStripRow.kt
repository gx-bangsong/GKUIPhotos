/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Single-column editor strips (裁剪 / 调整 / 标记): a row of round tool
 * buttons inside a horizontal scroll. Round 15 ⑥: the row is centred when it
 * fits; when it does not, it keeps scrolling with the same padding on both
 * sides and starts at the left edge — it is never auto-scrolled to the middle.
 */
object CenteredStripRow {
    /** Side padding of a strip row, in dp. */
    const val SIDE_PADDING_DP = 16

    private class Original(
        val paddingLeft: Int,
        val paddingRight: Int,
        val gravity: Int,
        val fillViewport: Boolean,
    )

    private val originals = WeakHashMap<LinearLayout, Original>()

    /**
     * [centred] (single-column editor): centre the row or scroll it with
     * symmetric padding. Otherwise the row's original arrangement is restored
     * (the two-column tools column has its own layout).
     */
    fun apply(scroll: HorizontalScrollView, row: LinearLayout, centred: Boolean) {
        val original = originals.getOrPut(row) {
            Original(row.paddingLeft, row.paddingRight, row.gravity, scroll.isFillViewport)
        }
        if (centred) {
            val pad = (SIDE_PADDING_DP * row.resources.displayMetrics.density).roundToInt()
            // fillViewport stretches a short row to the strip width so the
            // gravity can centre the tools; a long row stays wider and scrolls.
            scroll.isFillViewport = true
            row.gravity = Gravity.CENTER
            if (row.paddingLeft != pad || row.paddingRight != pad) {
                row.setPadding(pad, row.paddingTop, pad, row.paddingBottom)
            }
        } else {
            scroll.isFillViewport = original.fillViewport
            row.gravity = original.gravity
            if (row.paddingLeft != original.paddingLeft || row.paddingRight != original.paddingRight) {
                row.setPadding(original.paddingLeft, row.paddingTop, original.paddingRight, row.paddingBottom)
            }
        }
    }
}
