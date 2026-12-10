/* Round 14 ③: the collage workspace uses a pure black background.
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.glimpse.collage

import android.content.ComponentName
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The collage editor matches the image editor: pure black behind the
 * preview in both light and dark system themes, with light text and icons
 * so the layout cards and Cancel/Save stay readable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CollageBlackBackgroundTest {

    private fun inflateWithManifestTheme(): View {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager.getActivityInfo(ComponentName(app, CollageActivity::class.java), 0)
        val context = ContextThemeWrapper(app, info.themeResource)
        return LayoutInflater.from(context).inflate(R.layout.activity_collage, null)
    }

    private fun assertBlackWorkspace() {
        val root = inflateWithManifestTheme()
        val background = root.background
        assertTrue("collage root needs a solid colour background, was $background", background is ColorDrawable)
        assertEquals(
            "collage background must be pure black",
            Color.BLACK, (background as ColorDrawable).color,
        )
        // Every label on the black workspace must stay readable.
        fun texts(view: View): List<TextView> = when (view) {
            is TextView -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
            else -> emptyList()
        }
        // The filled Save button draws its label on its own primary fill.
        val labels = texts(root).filter { it.id != R.id.collageSave }
        assertTrue("collage controls have labels", labels.isNotEmpty())
        labels.forEach {
            val luminance = ColorUtils.calculateLuminance(it.currentTextColor)
            assertTrue("label '${it.text}' is unreadable on black (luminance $luminance)", luminance > 0.3)
        }
    }

    @Test
    fun portraitWorkspaceIsPureBlack() = assertBlackWorkspace()

    @Test
    @Config(qualifiers = "land")
    fun landscapeWorkspaceIsPureBlack() = assertBlackWorkspace()

    @Test
    @Config(qualifiers = "notnight")
    fun lightSystemThemeStillUsesBlack() = assertBlackWorkspace()
}
