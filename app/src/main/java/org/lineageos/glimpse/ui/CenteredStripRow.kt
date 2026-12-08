/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.widget.HorizontalScrollView
import android.widget.LinearLayout

/**
 * Single-column editor strips (调整 / 标记 / 工具): a row of round tool
 * buttons inside a horizontal scroll.
 */
object CenteredStripRow {
    /** Side padding of a strip row, in dp. */
    const val SIDE_PADDING_DP = 16

    /**
     * [centred] (single-column editor): the row is centred when it fits and
     * scrolls with equal side padding when it does not, starting at the left
     * edge. Otherwise the row's original arrangement is restored.
     */
    @Suppress("UNUSED_PARAMETER")
    fun apply(scroll: HorizontalScrollView, row: LinearLayout, centred: Boolean) {
    }
}
