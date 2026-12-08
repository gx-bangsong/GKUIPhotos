/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.graphics.Bitmap
import android.graphics.RectF
import android.view.View
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.lineageos.glimpse.ui.views.CropImageView
import org.lineageos.glimpse.utils.media.MediaEditGeometry.CropRatio

/**
 * 【裁剪】 page shared by the video and GIF editors (round 15 ④⑤): ratio
 * chips (自由 / 原始 / 1:1 / 4:3 / 16:9 / 9:16) driving the shell's
 * [CropImageView], which shows the current (rotated) frame.
 */
class MediaEditorCropTab(
    private val crop: CropImageView,
    chips: ChipGroup,
) {
    var ratio: CropRatio = CropRatio.FREE
        private set

    /** Rotation of the frame currently in [crop]; -1 = none loaded yet. */
    private var loadedRotation = -1

    /** Last crop chosen on this page, normalized to the rotated frame. */
    var normalizedCrop: RectF? = null
        private set

    init {
        chips.isSingleSelection = true
        chips.isSelectionRequired = true
        crop.showFaceGuide = false
        CropRatio.entries.forEach { r ->
            val chip = Chip(chips.context).apply {
                id = View.generateViewId()
                text = context.getString(r.labelRes)
                isCheckable = true
                isChecked = r == CropRatio.FREE
                setOnClickListener { select(r) }
            }
            chips.addView(chip)
        }
        // Resizing the canvas (split screen, rotation) re-fits the frame.
        crop.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) fitFrameToCrop()
        }
    }

    /**
     * Start every ratio from the largest centred crop of the frame: scale the
     * frame so it just covers the crop box (CropImageView otherwise covers the
     * whole canvas, which crops into the frame even for 自由).
     */
    private fun fitFrameToCrop() {
        val bmp = crop.getDisplayBitmap() ?: return
        if (crop.width <= 0 || crop.height <= 0) return
        crop.computeCropRect()
        val box = crop.getCropRect()
        if (box.isEmpty) return
        val scale = maxOf(box.width() / bmp.width, box.height() / bmp.height)
        crop.setTransformState(scale, box.centerX() - crop.width / 2f, box.centerY() - crop.height / 2f)
    }

    /** Show the crop view with [frame] (already rotated by [rotation]). */
    fun show(frame: Bitmap, rotation: Int) {
        if (loadedRotation != rotation || crop.getDisplayBitmap() == null) {
            loadedRotation = rotation
            crop.setBitmap(frame)
            val (w, h) = frame.width to frame.height
            if (ratio != CropRatio.FREE) crop.applyPresetRatio(ratio.ratio(w, h), 0f)
            crop.doOnNextLayout { fitFrameToCrop() }
        }
        crop.isVisible = true
    }

    /** Hide the crop view and remember its crop. */
    fun hide() {
        if (crop.isVisible) normalizedCrop = crop.getNormalizedCropRect()
        crop.isVisible = false
    }

    /** The crop now: live while the page is open, else the remembered one. */
    fun currentCrop(): RectF? = if (crop.isVisible) crop.getNormalizedCropRect() else normalizedCrop

    /** A new rotation invalidates the crop. */
    fun onRotated() {
        normalizedCrop = null
        loadedRotation = -1
    }

    private fun select(r: CropRatio) {
        val bmp = crop.getDisplayBitmap()
        val w = bmp?.width ?: 1
        val h = bmp?.height ?: 1
        val old = ratio.ratio(w, h)
        ratio = r
        crop.applyPresetRatio(r.ratio(w, h), old)
        fitFrameToCrop()
    }
}
