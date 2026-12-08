/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.roundToInt

/**
 * One action of the gallery selection sheet (拼贴 / 分享 / 删除 / 工具箱 …):
 * an icon above its label. Child 0 is the icon, child 1 the label.
 */
object SelectionActionCell {
    /** Width of one action cell. */
    const val CELL_WIDTH_DP = 88

    /** MD3 navigation-bar style indicator around the icon. */
    const val PILL_WIDTH_DP = 56
    const val PILL_HEIGHT_DP = 32

    /** Ripple bounded by a fully rounded 56 x 32dp mask. */
    private fun pillRipple(context: Context, density: Float): RippleDrawable {
        val color = MaterialColors.getColor(
            context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY,
        )
        // MD3 pressed state layer over the indicator.
        val pressed = ColorStateList.valueOf(ColorUtils.setAlphaComponent(color, 0x29))
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = PILL_HEIGHT_DP / 2f * density
            setColor(Color.WHITE)
        }
        // The mask clips the ripple to the pill: no circle past the button.
        return RippleDrawable(pressed, null, mask)
    }

    fun create(
        context: Context,
        icon: Drawable?,
        label: CharSequence,
        title: CharSequence,
        tint: Int,
        onClick: (View) -> Unit,
    ): LinearLayout {
        val density = context.resources.displayMetrics.density
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = (80 * density).toInt()
            setPadding((4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt())
            isClickable = true
            isFocusable = true
            contentDescription = title
            // Long press: MD3 plain tooltip with the full action name.
            tooltipText = title
            // No full-cell selector: the press feedback is the icon pill.
            background = null
            setOnClickListener(onClick)
        }
        cell.addView(ImageView(context).apply {
            setImageDrawable(icon)
            imageTintList = ColorStateList.valueOf(tint)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            background = pillRipple(context, density)
            // The cell's pressed / focused state lights the pill.
            isDuplicateParentStateEnabled = true
        }, LinearLayout.LayoutParams(
            (PILL_WIDTH_DP * density).roundToInt(),
            (PILL_HEIGHT_DP * density).roundToInt(),
        ))
        cell.addView(TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            maxLines = 2
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (4 * density).toInt()
        })
        return cell
    }
}
