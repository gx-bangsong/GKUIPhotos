/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Bitmap
import android.view.View
import org.lineageos.glimpse.utils.media.ImageFilter

/** Round 16: 【滤镜】 page of the video / GIF editor (stub). */
class MediaEditorFilterTab(page: View, private val onChanged: (ImageFilter) -> Unit) {
    var filter = ImageFilter.NONE
        private set

    fun setSample(frame: Bitmap) {}
}
