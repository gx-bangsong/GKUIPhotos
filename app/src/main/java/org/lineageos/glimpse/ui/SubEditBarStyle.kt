/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import kotlin.math.roundToInt

/**
 * Bottom row while a markup tool is open (round 12).
 *
 * In a narrow tools column ([LargeScreenLayout.compactSubEditBar]) the row is
 * ✕ | undo | redo | clear | ✓ in five equal cells; elsewhere it keeps the
 * text "关闭" / "完成" buttons around the history group.
 */
object SubEditBarStyle {
    private const val WIDE_PADDING_DP = 16
    private const val COMPACT_PADDING_DP = 4
    private const val BUTTON_DP = 48
    private const val WIDE_BUTTON_PADDING_DP = 12
    private const val COMPACT_BUTTON_PADDING_DP = 7

    fun apply(
        container: View,
        closeText: View,
        closeIcon: View,
        history: LinearLayout?,
        doneText: View,
        doneIcon: View,
        compact: Boolean,
        density: Float,
    ) {
        @Suppress("NAME_SHADOWING")
        val compact = false && compact // TODO(round 12): old behaviour, fixed in the next commit.
        fun px(dp: Int) = (dp * density).roundToInt()

        val pad = px(if (compact) COMPACT_PADDING_DP else WIDE_PADDING_DP)
        container.setPadding(pad, container.paddingTop, pad, container.paddingBottom)

        closeText.isVisible = !compact
        doneText.isVisible = !compact
        closeIcon.isVisible = compact
        doneIcon.isVisible = compact
        val iconWidth = if (compact) 0 else px(BUTTON_DP)
        val iconWeight = if (compact) 1f else 0f
        listOf(closeIcon, doneIcon).forEach {
            it.layoutParams = LinearLayout.LayoutParams(iconWidth, LinearLayout.LayoutParams.MATCH_PARENT, iconWeight)
        }

        if (history != null) {
            val buttons = (0 until history.childCount).map { history.getChildAt(it) }
            val shown = buttons.count { it.visibility != View.GONE }.coerceAtLeast(1)
            val lp = history.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT)
            lp.width = 0
            lp.weight = if (compact) shown.toFloat() else 1f
            history.layoutParams = lp
            val buttonPad = px(if (compact) COMPACT_BUTTON_PADDING_DP else WIDE_BUTTON_PADDING_DP)
            buttons.forEach { button ->
                button.layoutParams = LinearLayout.LayoutParams(
                    if (compact) 0 else px(BUTTON_DP),
                    px(BUTTON_DP),
                    if (compact) 1f else 0f,
                )
                button.setPadding(buttonPad, buttonPad, buttonPad, buttonPad)
            }
        }
    }
}
