/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ui.views.AngleRulerView
import org.lineageos.glimpse.ui.views.CropImageView
import org.lineageos.glimpse.utils.media.MediaEditGeometry
import org.lineageos.glimpse.utils.media.MediaFrameTransform
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 【裁剪】 page shared by the video and GIF editors (round 15 ④⑤), driving the
 * shell's [CropImageView] with the current frame.
 *
 * Round 16: the image editor's crop row, as in Google Photos — the 0° angle
 * ruler (拉直, ±45°), then 比例 (the image editor's ratio sheet) / 旋转 90° /
 * 自由 and 重置. A straightened frame sits in the box around it; the crop
 * starts as the largest one with no empty corner
 * ([MediaEditGeometry.inscribedHeight]). [currentCrop] is normalized to
 * that box, which is what the preview and the exporters expect.
 *
 * Round 17: 比例 / 旋转 / 自由 are bare line icons like Google Photos in portrait.
 */
class MediaEditorCropTab(
    private val crop: CropImageView,
    page: View,
) {
    private val context = page.context
    private val angleText: TextView = page.findViewById(R.id.mediaEditorAngleText)
    private val ruler: AngleRulerView = page.findViewById(R.id.mediaEditorAngleRuler)
    private val ratioItem: View = page.findViewById(R.id.mediaEditorRatioItem)
    private val freeIcon: ImageView = page.findViewById(R.id.mediaEditorFreeIcon)

    /** Quarter turns chosen with 旋转 (0 / 90 / 180 / 270, clockwise). */
    var rotation = 0
        private set

    /** 拉直, clockwise degrees in 0.1° steps. */
    var straighten = 0f
        private set

    private var pick = RatioPickerSheet.Pick(context.getString(R.string.ratio_free), 0f, isOriginal = false)

    /** 调整 + 滤镜, so the crop frame looks like the result. */
    var colorMatrix: FloatArray? = null
        set(value) {
            field = value
            if (crop.isVisible) render(keepFraming = true)
        }

    /** The upright frame (before 旋转 / 拉直) shown while the page is open. */
    private var source: Bitmap? = null
    private var baseWidth = 1f
    private var baseHeight = 1f
    private var rendered = false

    /** Last crop chosen on this page, normalized to the turned box. */
    var normalizedCrop: RectF? = null
        private set

    /** Any change of 旋转 / 拉直 / ratio / crop frame. */
    var onChanged: () -> Unit = {}

    init {
        crop.showFaceGuide = false
        CenteredStripRow.apply(
            page.findViewById<HorizontalScrollView>(R.id.mediaEditorCropToolsScroll),
            page.findViewById<LinearLayout>(R.id.mediaEditorCropToolsRow),
            centred = true,
        )
        ruler.onAngleChanged = { angle ->
            val stepped = (angle * 10f).roundToInt() / 10f
            if (stepped != straighten) {
                straighten = stepped
                geometryChanged()
            }
        }
        page.findViewById<View>(R.id.rotateButton).setOnClickListener {
            rotation = (rotation + 90) % 360
            geometryChanged()
        }
        page.findViewById<View>(R.id.mediaEditorRatioItem).setOnClickListener {
            RatioPickerSheet.show(context, pick, baseWidth / baseHeight) { setPick(it) }
        }
        page.findViewById<View>(R.id.mediaEditorFreeItem).setOnClickListener {
            setPick(RatioPickerSheet.Pick(context.getString(R.string.ratio_free), 0f, isOriginal = false))
        }
        page.findViewById<View>(R.id.mediaEditorCropReset).setOnClickListener { reset() }
        crop.onFramingModified = { onChanged() }
        // Resizing the canvas (split screen, rotation) re-fits the frame.
        crop.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) fitFrameToCrop()
        }
        updateLabels()
    }

    /** The upright frame to crop (a still at the playhead, or a GIF frame). */
    fun setSourceFrame(frame: Bitmap) {
        source = frame
        rendered = false
        if (crop.isVisible) render(keepFraming = false)
    }

    /** Show the crop view with the source frame turned by 旋转 + 拉直. */
    fun show() {
        crop.isVisible = true
        if (!rendered) render(keepFraming = false)
    }

    /** Hide the crop view and remember its crop. */
    fun hide() {
        if (crop.isVisible && rendered) normalizedCrop = crop.getNormalizedCropRect()
        crop.isVisible = false
    }

    /** The crop now: live while the page is open, else the remembered one. */
    fun currentCrop(): RectF? =
        if (crop.isVisible && rendered) crop.getNormalizedCropRect() else normalizedCrop

    private fun geometryChanged() {
        normalizedCrop = if (abs(straighten) < 0.05f) null else inscribedCrop()
        rendered = false
        updateLabels()
        if (crop.isVisible) render(keepFraming = false)
        onChanged()
    }

    /** Largest crop of the frame's own shape with no empty 拉直 corner, normalized to the box. */
    private fun inscribedCrop(): RectF {
        val src = source
        val (w, h) = when {
            src == null -> 16f to 9f
            rotation % 180 == 0 -> src.width.toFloat() to src.height.toFloat()
            else -> src.height.toFloat() to src.width.toFloat()
        }
        val aspect = if (pick.ratio > 0.01f) pick.ratio else w / h
        val (bw, bh) = MediaEditGeometry.straightenedSize(w, h, straighten)
        val ch = MediaEditGeometry.inscribedHeight(w, h, aspect, straighten)
        val cw = ch * aspect
        return RectF((bw - cw) / 2f / bw, (bh - ch) / 2f / bh, (bw + cw) / 2f / bw, (bh + ch) / 2f / bh)
    }

    private fun reset() {
        rotation = 0
        straighten = 0f
        ruler.currentAngle = 0f
        pick = RatioPickerSheet.Pick(context.getString(R.string.ratio_free), 0f, isOriginal = false)
        geometryChanged()
    }

    private fun setPick(next: RatioPickerSheet.Pick) {
        pick = next
        updateLabels()
        crop.aspectRatio = next.ratio
        if (abs(straighten) >= 0.05f) normalizedCrop = inscribedCrop()
        fitFrameToCrop()
        onChanged()
    }

    private fun updateLabels() {
        val deg = if (straighten == straighten.roundToInt().toFloat()) {
            "${straighten.roundToInt()}"
        } else {
            "%.1f".format(java.util.Locale.ROOT, straighten)
        }
        angleText.text = "$deg°"
        // Round 17: bare icons; the ratio goes into the TalkBack name, 自由 turns blue while on.
        ratioItem.contentDescription = "${context.getString(R.string.editor_crop_aspect_ratios)}: ${pick.label}"
        freeIcon.imageTintList = ColorStateList.valueOf(
            if (pick.ratio <= 0.01f) ACTIVE_TINT else Color.WHITE,
        )
    }

    private fun render(keepFraming: Boolean) {
        val src = source ?: return
        val turned = MediaFrameTransform.rotate(src, rotation, straighten)
        val shown = MediaFrameTransform.grade(turned, colorMatrix)
        if (keepFraming && rendered && crop.replaceBitmapPreservingFraming(shown)) return
        baseWidth = (if (rotation % 180 == 0) src.width else src.height).toFloat()
        baseHeight = (if (rotation % 180 == 0) src.height else src.width).toFloat()
        // The free frame keeps the video's own shape, also around a 拉直 box.
        crop.freeCropAspect = baseWidth / baseHeight
        crop.setBitmap(shown)
        crop.aspectRatio = pick.ratio
        rendered = true
        crop.doOnNextLayout { fitFrameToCrop() }
    }

    /**
     * Start every crop from the largest centred one: scale the frame so the
     * crop box just fits inside the (straightened) frame. CropImageView
     * otherwise covers the whole canvas, which crops into the frame even
     * for 自由.
     */
    private fun fitFrameToCrop() {
        if (!rendered) return
        crop.getDisplayBitmap() ?: return
        if (crop.width <= 0 || crop.height <= 0) return
        crop.computeCropRect()
        val box = crop.getCropRect()
        if (box.isEmpty) return
        val fit = MediaEditGeometry.inscribedHeight(baseWidth, baseHeight, box.width() / box.height(), straighten)
        val scale = box.height() / fit
        crop.setTransformState(scale, box.centerX() - crop.width / 2f, box.centerY() - crop.height / 2f)
    }

    private companion object {
        val ACTIVE_TINT = Color.parseColor("#A8C7FA")
    }
}
