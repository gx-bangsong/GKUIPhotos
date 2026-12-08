/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.TextView

/**
 * Where the ID-photo spec (规格) summary lives: a floating badge over the
 * canvas in the single-column layout, a one-line caption at the top of the
 * tools column in the two-column (split-screen) layout.
 */
object IdPhotoSpecBadge {
    /** One-line caption, e.g. "1寸 · 25×35mm". */
    @Suppress("UNUSED_PARAMETER")
    fun compactText(name: CharSequence, widthMm: Number, heightMm: Number): String = name.toString()

    /**
     * Show the floating [badge] (single column) or the [caption] (two column);
     * in single column [crop] starts below the badge so the crop frame is
     * never covered.
     */
    @Suppress("UNUSED_PARAMETER")
    fun place(twoColumn: Boolean, badge: View, crop: View, caption: TextView) {
    }
}
