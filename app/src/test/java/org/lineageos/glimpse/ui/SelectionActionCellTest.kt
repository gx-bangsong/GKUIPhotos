/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/**
 * Round 15 ②: long-pressing an action of the photo selection sheet drew a
 * big grey circular ripple (list_selector_background) spilling past the
 * button. MD3 navigation-bar style: the ripple stays inside a 56 x 32dp pill
 * around the icon, and a long press shows a tooltip with the full name.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SelectionActionCellTest {

    private val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse)
    private val density get() = context.resources.displayMetrics.density

    private fun cell() = SelectionActionCell.create(
        context,
        icon = ColorDrawable(Color.BLACK),
        label = "Move to locked",
        title = "Move to locked folder",
        tint = Color.BLACK,
    ) {}

    @Test
    fun theCellItselfDrawsNoGreySelector() {
        assertNull("cell background must not be a full-size selector", cell().background)
    }

    @Test
    fun theIconIsA56By32PillWhoseRippleIsClippedToIt() {
        val cell = cell()
        val icon = cell.getChildAt(0) as ImageView
        assertTrue(cell.getChildAt(1) is TextView)
        val lp = icon.layoutParams
        assertEquals((56 * density).roundToInt(), lp.width)
        assertEquals((32 * density).roundToInt(), lp.height)
        assertEquals(ImageView.ScaleType.CENTER_INSIDE, icon.scaleType)
        val ripple = icon.background as RippleDrawable
        // A mask layer bounds the ripple to the pill instead of a circle.
        val mask = ripple.findDrawableByLayerId(android.R.id.mask) as GradientDrawable
        assertEquals(16 * density, mask.cornerRadius, 0.5f)
        // Pressing anywhere on the cell lights the pill only.
        assertTrue(icon.isDuplicateParentStateEnabled)
    }

    @Test
    fun longPressShowsTheFullNameAsATooltip() {
        val cell = cell()
        assertEquals("Move to locked folder", cell.tooltipText?.toString())
        assertEquals("Move to locked folder", cell.contentDescription?.toString())
        assertEquals("Move to locked", (cell.getChildAt(1) as TextView).text.toString())
    }
}
