/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.widget.LinearLayout
import org.lineageos.glimpse.R

/**
 * Round 16 ②: the image editor's 【工具】 strip (证件照 / 水印) spaced like the
 * 调整 and 标记 rows. Those rows put every icon in a cell of one shared width
 * (max(64dp, longest label + side padding)), side by side, with no margin.
 * In a single column the tools now use the same cells, centred; the
 * two-column vertical list keeps the layout from the XML.
 */
object ToolsStripSpacing {
    fun apply(strip: LinearLayout, itemWidth: Int, twoColumn: Boolean) {
        strip.gravity = Gravity.CENTER
        for (i in 0 until strip.childCount) {
            val item = strip.getChildAt(i)
            val lp = item.layoutParams as LinearLayout.LayoutParams
            @Suppress("UNCHECKED_CAST")
            val original = (item.getTag(R.id.toolsStripOriginalParams) as? IntArray)
                ?: intArrayOf(lp.width, lp.leftMargin, lp.rightMargin, lp.marginStart, lp.marginEnd)
                    .also { item.setTag(R.id.toolsStripOriginalParams, it) }
            if (twoColumn) {
                lp.width = original[0]
                lp.leftMargin = original[1]
                lp.rightMargin = original[2]
                lp.marginStart = original[3]
                lp.marginEnd = original[4]
            } else {
                lp.width = itemWidth
                lp.leftMargin = 0
                lp.rightMargin = 0
                lp.marginStart = 0
                lp.marginEnd = 0
            }
            item.layoutParams = lp
        }
    }
}
