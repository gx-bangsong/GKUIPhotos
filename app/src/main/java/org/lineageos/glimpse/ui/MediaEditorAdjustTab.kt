/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import org.lineageos.glimpse.utils.media.AdjustParameters

/** Round 16: 【调整】 page of the video / GIF editor (stub). */
class MediaEditorAdjustTab(page: View, private val onChanged: (AdjustParameters) -> Unit) {
    var params = AdjustParameters()
        private set
}
