/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.views

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 14 ①: in the editor's non-crop categories (adjust / filters /
 * markup / tools) zooming and panning only magnify the preview. The crop
 * chosen in CROP — and therefore the exported image — must not change, and
 * the magnified output may grow past the old crop-ratio frame to fill the
 * canvas instead of being clipped to it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CropImageViewPreviewZoomTest {

    private val viewW = 1000
    private val viewH = 800

    /** An editor-configured crop view, laid out at [viewW]x[viewH]. */
    private fun editorView(): CropImageView {
        val app = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse_MediaViewer)
        return CropImageView(context).apply {
            clipToOutputBounds = true
            renderEditorGuidesOnOverlay = true
            setBitmap(Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888))
            // Twice: the first pass gives the view its size, the second runs
            // the fit-scale initialisation with that size.
            repeat(2) {
                // Same measure specs: without this the second pass is cached
                // and onMeasure never runs.
                forceLayout()
                measure(
                    View.MeasureSpec.makeMeasureSpec(viewW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewH, View.MeasureSpec.EXACTLY),
                )
                layout(0, 0, viewW, viewH)
            }
            // Fitted with the 24dp editor margin: 400x300 -> 952x714.
            assertEquals("photo not fitted to the canvas", viewW - 48f, getImageBounds().width(), 2f)
        }
    }

    private fun CropImageView.source(): Rect = requireNotNull(cropSnapshot()).source

    private fun assertRect(message: String, expected: RectF, actual: RectF, eps: Float = 1.5f) {
        val ok = kotlin.math.abs(expected.left - actual.left) <= eps &&
            kotlin.math.abs(expected.top - actual.top) <= eps &&
            kotlin.math.abs(expected.right - actual.right) <= eps &&
            kotlin.math.abs(expected.bottom - actual.bottom) <= eps
        assertTrue("$message: expected $expected, was $actual", ok)
    }

    private fun drag(view: CropImageView, fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val t = SystemClock.uptimeMillis()
        listOf(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fromX, fromY, 0),
            MotionEvent.obtain(t, t + 16, MotionEvent.ACTION_MOVE, (fromX + toX) / 2f, (fromY + toY) / 2f, 0),
            MotionEvent.obtain(t, t + 32, MotionEvent.ACTION_MOVE, toX, toY, 0),
            MotionEvent.obtain(t, t + 48, MotionEvent.ACTION_UP, toX, toY, 0),
        ).forEach {
            view.onTouchEvent(it)
            it.recycle()
        }
    }

    @Test
    fun zoomOutsideCropKeepsTheUncroppedOutput() {
        val view = editorView()
        view.showCropGuides = false // e.g. switched to 调整
        val fullImage = Rect(0, 0, 400, 300)
        assertEquals(fullImage, view.source())

        view.updatePreviewGesture(500f, 400f, 500f, 400f, 2f)

        assertFalse("a preview zoom is not a crop", view.hasUserModifiedCrop)
        assertEquals("the export still covers the whole photo", fullImage, view.source())
    }

    @Test
    fun zoomOutsideCropKeepsTheChosenCropAndGrowsItsFrame() {
        val view = editorView()
        // A 1:1 crop chosen in the CROP category.
        view.applyPresetRatio(1f, null)
        val chosen = view.source()
        val frame = view.getCropOutputBounds()
        view.showCropGuides = false

        view.updatePreviewGesture(500f, 400f, 500f, 400f, 2f)

        assertEquals("zooming must not re-crop", chosen, view.source())
        val zoomed = view.getCropOutputBounds()
        assertEquals(
            "the magnified output grows past the old frame",
            frame.width() * 2f, zoomed.width(), 2f,
        )
        // Content that used to be outside the crop-ratio frame on screen is
        // now drawn there (the frame covers the whole canvas width).
        assertTrue("zoomed frame must fill the canvas: $zoomed", zoomed.left <= 0f && zoomed.right >= viewW)
    }

    @Test
    fun dragOutsideCropPansThePreviewOnly() {
        val view = editorView()
        view.applyPresetRatio(1f, null)
        val chosen = view.source()
        view.showCropGuides = false
        view.updatePreviewGesture(500f, 400f, 500f, 400f, 3f)
        val before = view.getCropOutputBounds()

        drag(view, 500f, 400f, 560f, 430f)

        assertEquals("panning the magnified preview must not re-crop", chosen, view.source())
        val after = view.getCropOutputBounds()
        assertEquals(60f, after.left - before.left, 1.5f)
        assertEquals(30f, after.top - before.top, 1.5f)
    }

    @Test
    fun dragWithoutZoomDoesNotMoveTheOutput() {
        val view = editorView()
        view.showCropGuides = false
        val frame = view.getCropOutputBounds()

        drag(view, 500f, 400f, 620f, 480f)

        assertFalse(view.hasUserModifiedCrop)
        assertEquals(Rect(0, 0, 400, 300), view.source())
        assertRect("an unzoomed preview stays fitted", frame, view.getCropOutputBounds())
    }

    @Test
    fun zoomOutStopsAtTheFittedFrame() {
        val view = editorView()
        view.showCropGuides = false
        val frame = view.getCropOutputBounds()

        view.updatePreviewGesture(500f, 400f, 500f, 400f, 0.4f)

        assertEquals(Rect(0, 0, 400, 300), view.source())
        assertRect("zooming out never shrinks below the fitted frame", frame, view.getCropOutputBounds())
    }

    @Test
    fun returningToCropRestoresTheFittedFrame() {
        val view = editorView()
        view.applyPresetRatio(1f, null)
        val chosen = view.source()
        val frame = view.getCropOutputBounds()
        view.showCropGuides = false
        view.updatePreviewGesture(500f, 400f, 520f, 380f, 2.5f)

        view.showCropGuides = true // back to 裁剪

        assertEquals(chosen, view.source())
        assertRect("the crop frame is back where it was chosen", frame, view.getCropOutputBounds())
    }
}
