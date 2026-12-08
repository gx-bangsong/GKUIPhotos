/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import org.lineageos.glimpse.R
import kotlin.math.roundToInt

/**
 * Round 16: tools column of the video / GIF editor shell. Like Google Photos
 * the playback bar and the tab pills stay on screen: when the column is too
 * short (a quarter split pane on a phone) only the tool page
 * (`mediaEditorPagesScroll`) gives up height and scrolls. If even that would
 * leave less than [MIN_PAGE_DP] for the page, the whole column scrolls.
 * A column under [COMPACT_HEIGHT_DP] also trims the content's top and bottom
 * padding to [COMPACT_PADDING_DP]; that only depends on the column height,
 * so measuring twice never flips it back and forth.
 */
class MediaEditorPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ScrollView(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        getChildAt(0)?.let { content ->
            val compact = MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED &&
                heightSize < COMPACT_HEIGHT_DP * density
            // The shell sets equal padding on all sides; keep left / right.
            val vertical = if (compact) (COMPACT_PADDING_DP * density).roundToInt() else content.paddingLeft
            if (content.paddingTop != vertical || content.paddingBottom != vertical) {
                content.setPadding(content.paddingLeft, vertical, content.paddingRight, vertical)
            }
        }
        val page: View? = findViewById(R.id.mediaEditorPagesScroll)
        val lp = page?.layoutParams
        // Plain fields, no setLayoutParams: no new layout request from measure.
        lp?.height = ViewGroup.LayoutParams.WRAP_CONTENT
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val child = getChildAt(0) ?: return
        if (page == null || lp == null) return
        val available = measuredHeight - paddingTop - paddingBottom
        val over = child.measuredHeight - available
        if (available <= 0 || over <= 0) return
        val target = page.measuredHeight - over
        if (target < (MIN_PAGE_DP * density).roundToInt()) return
        lp.height = target
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private companion object {
        const val MIN_PAGE_DP = 32
        const val COMPACT_HEIGHT_DP = 240
        const val COMPACT_PADDING_DP = 4
    }
}
