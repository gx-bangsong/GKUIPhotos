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
 */
class MediaEditorPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ScrollView(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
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
        if (target < (MIN_PAGE_DP * resources.displayMetrics.density).roundToInt()) return
        lp.height = target
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private companion object {
        const val MIN_PAGE_DP = 48
    }
}
