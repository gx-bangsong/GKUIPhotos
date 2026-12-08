/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.slider.Slider
import org.lineageos.glimpse.R
import org.lineageos.glimpse.utils.media.AdjustParameters
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Round 16: 【调整】 page of the video and GIF editors: 对比度 / 饱和度 / 色温
 * as round tools like the image editor's 调整 row (锐化 is left out: it is
 * not a colour matrix the video exporter can run per frame). Picking a tool
 * shows its -100..100 slider; every change reports the new [params].
 */
class MediaEditorAdjustTab(page: View, private val onChanged: (AdjustParameters) -> Unit) {

    enum class Tool(val labelRes: Int, val iconRes: Int) {
        CONTRAST(R.string.editor_adjust_contrast, R.drawable.ic_adjust_contrast),
        SATURATION(R.string.editor_adjust_saturation, R.drawable.ic_adjust_saturation),
        TEMPERATURE(R.string.editor_adjust_temperature, R.drawable.ic_adjust_temperature),
    }

    private val context = page.context
    private val row: LinearLayout = page.findViewById(R.id.mediaEditorAdjustRow)
    private val slider: Slider = page.findViewById(R.id.mediaEditorAdjustSlider)
    private val valueText: TextView = page.findViewById(R.id.mediaEditorAdjustValue)
    private val items = mutableListOf<View>()
    private val circles = mutableListOf<View>()

    var params = AdjustParameters()
        private set

    private var active: Tool? = null
    private var binding = false

    init {
        CenteredStripRow.apply(page.findViewById<HorizontalScrollView>(R.id.mediaEditorAdjustScroll), row, centred = true)
        val density = context.resources.displayMetrics.density
        val res = context.resources
        val touch = res.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
        val iconSize = res.getDimensionPixelSize(R.dimen.editor_tool_icon_size)
        val labelSize = res.getDimension(R.dimen.editor_tool_label_size)
        // One cell width for all tools, like the image editor's 调整 row.
        val probe = TextView(context).apply { setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, labelSize) }
        val textW = Tool.entries.maxOf { probe.paint.measureText(context.getString(it.labelRes)) }
        val cell = maxOf(res.getDimensionPixelSize(R.dimen.editor_tool_item_min_width),
            ceil(textW).toInt() + 2 * (12 * density).roundToInt())
        Tool.entries.forEach { tool ->
            val circle = FrameLayout(context).apply {
                setBackgroundResource(R.drawable.bg_circle_tool)
                addView(ImageView(context).apply {
                    setImageResource(tool.iconRes)
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
            }
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = touch
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(tool.labelRes)
                addView(circle, LinearLayout.LayoutParams(touch, touch))
                addView(TextView(context).apply {
                    text = context.getString(tool.labelRes)
                    maxLines = 1
                    setTextColor(0xFFB0B0B0.toInt())
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, labelSize)
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = res.getDimensionPixelSize(R.dimen.editor_tool_label_gap) })
                setOnClickListener { select(tool) }
            }
            row.addView(item, LinearLayout.LayoutParams(cell, LinearLayout.LayoutParams.WRAP_CONTENT))
            items += item
            circles += circle
        }
        slider.addOnChangeListener { _, value, _ ->
            if (binding) return@addOnChangeListener
            val tool = active ?: return@addOnChangeListener
            val v = value.roundToInt()
            params = when (tool) {
                Tool.CONTRAST -> params.copy(contrast = v)
                Tool.SATURATION -> params.copy(saturation = v)
                Tool.TEMPERATURE -> params.copy(temperature = v)
            }
            valueText.text = v.toString()
            onChanged(params)
        }
    }

    private fun valueOf(tool: Tool): Int = when (tool) {
        Tool.CONTRAST -> params.contrast
        Tool.SATURATION -> params.saturation
        Tool.TEMPERATURE -> params.temperature
    }

    private fun select(tool: Tool) {
        active = tool
        Tool.entries.forEachIndexed { i, t ->
            val on = t == tool
            items[i].isSelected = on
            circles[i].setBackgroundResource(if (on) R.drawable.bg_circle_tool_active else R.drawable.bg_circle_tool)
        }
        binding = true
        slider.value = valueOf(tool).toFloat()
        binding = false
        valueText.text = valueOf(tool).toString()
        slider.contentDescription = context.getString(tool.labelRes)
        slider.visibility = View.VISIBLE
        valueText.visibility = View.VISIBLE
    }
}
