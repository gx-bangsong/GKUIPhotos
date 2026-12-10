/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import org.lineageos.glimpse.R
import kotlin.math.roundToInt

/**
 * Tab row of the video / GIF editor shell (round 15 ④⑤), styled like the
 * image editor's category pills. Round 16: at the bottom of the panel,
 * 【视频】【裁剪】【调整】【滤镜】 or 【动图】【裁剪】【调整】【滤镜】.
 * One page of tools is shown per tab.
 */
class MediaEditorTabs(
    private val row: LinearLayout,
    labels: List<CharSequence>,
    private val pages: List<View>,
    private val onSelected: (Int) -> Unit = {},
) {
    val tabs: List<TextView>

    var selected: Int = -1
        private set

    init {
        require(labels.size == pages.size) { "One page per tab" }
        val density = row.resources.displayMetrics.density
        row.removeAllViews()
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        tabs = labels.mapIndexed { index, label ->
            TextView(row.context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                minHeight = (48 * density).roundToInt()
                minWidth = (64 * density).roundToInt()
                setPadding((16 * density).roundToInt(), 0, (16 * density).roundToInt(), 0)
                textSize = 14f
                isClickable = true
                isFocusable = true
                setOnClickListener { select(index) }
            }.also {
                row.addView(it, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginStart = (4 * density).roundToInt()
                    marginEnd = (4 * density).roundToInt()
                })
            }
        }
        apply(0)
    }

    /** Show page [index]; notifies [onSelected] when the tab changes. */
    fun select(index: Int) {
        if (index == selected || index !in pages.indices) return
        apply(index)
        // Round 16: like Google Photos, a scrolling pill row brings the
        // chosen tab to the middle (as far as the row allows).
        val tab = tabs[index]
        val scroll = row.parent as? HorizontalScrollView
        if (scroll != null) {
            scroll.smoothScrollTo(tab.left + tab.width / 2 - scroll.width / 2, 0)
        } else {
            tab.requestRectangleOnScreen(Rect(0, 0, tab.width, tab.height))
        }
        onSelected(index)
    }

    private fun apply(index: Int) {
        selected = index
        pages.forEachIndexed { i, page -> page.isVisible = i == index }
        tabs.forEachIndexed { i, tab ->
            val on = i == index
            tab.isSelected = on
            if (on) {
                tab.setBackgroundResource(R.drawable.bg_google_photos_pill_selected)
                tab.setTextColor(Color.WHITE)
                tab.setTypeface(null, Typeface.BOLD)
            } else {
                tab.background = null
                tab.setTextColor(0xFFC4C7C5.toInt())
                tab.setTypeface(null, Typeface.NORMAL)
            }
        }
    }
}
