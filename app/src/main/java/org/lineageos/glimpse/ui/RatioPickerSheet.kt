/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.Context
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.lineageos.glimpse.R
import org.lineageos.glimpse.models.CustomCropRatioManager
import org.lineageos.glimpse.utils.media.MediaEditGeometry.CropRatio
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Round 16: the image editor's ratio sheet for the video / GIF 裁剪 tab:
 * the saved custom presets, then 自由 / 原始 / 1:1 / 4:3 / 3:4 / 16:9 / 9:16 /
 * 3:2 / 2:3 / 5:7, the current one in light blue.
 */
object RatioPickerSheet {
    /** A pick: its label and width / height (0 = 自由). */
    data class Pick(val label: String, val ratio: Float, val isOriginal: Boolean)

    fun show(context: Context, current: Pick, originalRatio: Float, onPick: (Pick) -> Unit): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val density = context.resources.displayMetrics.density
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1C1B1F"))
            setPadding((16 * density).roundToInt(), (16 * density).roundToInt(), (16 * density).roundToInt(), (24 * density).roundToInt())
        }
        fun row(pick: Pick) {
            val selected = if (pick.isOriginal || current.isOriginal) {
                pick.isOriginal == current.isOriginal
            } else {
                abs(pick.ratio - current.ratio) < 0.01f
            }
            list.addView(TextView(context).apply {
                text = pick.label
                textSize = 15f
                minHeight = (48 * density).roundToInt()
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((16 * density).roundToInt(), 0, (16 * density).roundToInt(), 0)
                setTextColor(if (selected) Color.parseColor("#A8C7FA") else Color.WHITE)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    onPick(pick)
                }
            })
        }
        val saved = CustomCropRatioManager.getSavedRatios(context)
        if (saved.isNotEmpty()) {
            list.addView(TextView(context).apply {
                text = context.getString(R.string.ratio_custom_presets_header)
                textSize = 12f
                setTextColor(Color.parseColor("#8E9192"))
                setPadding((16 * density).roundToInt(), (8 * density).roundToInt(), 0, (4 * density).roundToInt())
            })
            saved.forEach { row(Pick(it.label, it.ratio, isOriginal = false)) }
        }
        CropRatio.entries.forEach { r ->
            val isOriginal = r == CropRatio.ORIGINAL
            if (isOriginal && originalRatio <= 0.01f) return@forEach
            val ratio = if (isOriginal) originalRatio else r.ratio(1, 1)
            row(Pick(context.getString(r.labelRes), ratio, isOriginal))
        }
        dialog.setContentView(NestedScrollView(context).apply { addView(list) })
        dialog.show()
        return dialog
    }
}
