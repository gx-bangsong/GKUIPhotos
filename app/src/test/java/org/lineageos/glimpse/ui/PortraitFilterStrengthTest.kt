/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.slider.Slider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.ImageEditorActivity
import org.lineageos.glimpse.R
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Ticket 02: the single-column (portrait phone) filter strip must offer the same
 * strength slider as the wide grid, for every filter except "None".
 *
 * Drives the real activity: tap a filter cell by its label, then look for a shown
 * Slider described as the filter strength inside the filters strip.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-port-xxhdpi")
class PortraitFilterStrengthTest {

    private fun launch(): ImageEditorActivity {
        val intent = Intent(RuntimeEnvironment.getApplication(), ImageEditorActivity::class.java)
            .setDataAndType(Uri.parse("content://org.lineageos.glimpse.test/missing.png"), "image/png")
        return Robolectric.buildActivity(ImageEditorActivity::class.java, intent).setup().get()
    }

    private fun strip(activity: ImageEditorActivity): View = activity.findViewById(R.id.stripFilters)

    private fun tapFilter(activity: ImageEditorActivity, labelRes: Int) {
        val label = activity.getString(labelRes)
        val cell = requireNotNull(clickableWithText(strip(activity), label)) { "no filter cell \"$label\"" }
        cell.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun selectingAFilterShowsTheStrengthSliderInPortrait() {
        val activity = launch()
        tapFilter(activity, R.string.editor_filter_warm)

        val slider = shownStrengthSlider(strip(activity), activity.getString(R.string.editor_filter_intensity))
        assertNotNull("portrait filter strip has no strength slider for Warm", slider)
        assertEquals(0f, slider!!.valueFrom)
        assertEquals(100f, slider.valueTo)
    }

    @Test fun noneHasNoStrengthSlider() {
        val activity = launch()
        tapFilter(activity, R.string.editor_filter_warm)
        tapFilter(activity, R.string.editor_filter_none)

        assertNull(
            "\"None\" must not show a strength slider",
            shownStrengthSlider(strip(activity), activity.getString(R.string.editor_filter_intensity)),
        )
    }

    private fun clickableWithText(root: View, text: String): View? {
        if (root is TextView && root.text?.toString() == text && isShownWithin(root)) {
            var v: View? = root
            while (v != null && !v.isClickable) v = v.parent as? View
            return v
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) clickableWithText(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    private fun shownStrengthSlider(root: View, description: String): Slider? {
        if (root is Slider && root.contentDescription == description && isShownWithin(root)) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) shownStrengthSlider(root.getChildAt(i), description)?.let { return it }
        }
        return null
    }

    /** Visible up to (not including) the strip, whose own visibility follows the tab. */
    private fun isShownWithin(view: View): Boolean {
        var v: View? = view
        while (v != null && v.id != R.id.stripFilters) {
            if (v.visibility != View.VISIBLE) return false
            v = v.parent as? View
        }
        return true
    }
}
