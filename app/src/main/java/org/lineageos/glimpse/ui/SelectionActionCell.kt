/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * One action of the gallery selection sheet (拼贴 / 分享 / 删除 / 工具箱 …):
 * an icon above its label. Child 0 is the icon, child 1 the label.
 */
object SelectionActionCell {
    /** Width of one action cell. */
    const val CELL_WIDTH_DP = 88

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
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener(onClick)
        }
        cell.addView(ImageView(context).apply {
            setImageDrawable(icon)
            imageTintList = ColorStateList.valueOf(tint)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt()))
        cell.addView(TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            maxLines = 2
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (6 * density).toInt()
        })
        return cell
    }
}
