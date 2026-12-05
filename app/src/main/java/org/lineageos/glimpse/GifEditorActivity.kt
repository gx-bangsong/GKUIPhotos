/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ui.LargeScreenLayout
import org.lineageos.glimpse.ui.ToolSidePanelSplit
import org.lineageos.glimpse.utils.media.GifCodec
import org.lineageos.glimpse.utils.media.ImageFilter
import org.lineageos.glimpse.utils.media.PendingMediaStoreWrite
import kotlin.math.roundToInt
import java.io.ByteArrayOutputStream

/**
 * Module 7: a full-featured, fully-offline GIF editor.
 *
 * Animated GIFs are decoded into individual frames (via the bundled [GifCodec]),
 * surfaced through a frame scrubber for per-frame preview, and can be:
 *  - re-timed (faster / slower),
 *  - trimmed in time (start / end frame),
 *  - rotated / filtered (applied to every frame, like a still image),
 *  before being re-encoded locally into a new animated GIF.
 *
 * Because it only relies on the framework + the self-contained [GifCodec], the
 * whole pipeline runs with zero network access.
 */
class GifEditorActivity : AppCompatActivity(R.layout.activity_gif_editor) {

    private val gifActionBar by lazy { findViewById<View>(R.id.gifActionBar) }
    private val gifCancelButton by lazy { findViewById<View>(R.id.gifCancelButton) }
    private val gifSaveButton by lazy { findViewById<View>(R.id.gifSaveButton) }
    private val gifRootLayout by lazy { findViewById<android.view.ViewGroup>(R.id.gifRootLayout) }
    private val gifPreviewFrame by lazy { findViewById<View>(R.id.gifPreviewFrame) }
    private val gifControlPanel by lazy { findViewById<View>(R.id.gifControlPanel) }
    private val preview by lazy { findViewById<ImageView>(R.id.gifPreview) }
    private val loadingIndicator by lazy { findViewById<CircularProgressIndicator>(R.id.loadingIndicator) }
    private val frameSeekBar by lazy { findViewById<SeekBar>(R.id.frameSeekBar) }
    private val trimStartSeekBar by lazy { findViewById<SeekBar>(R.id.trimStartSeekBar) }
    private val trimEndSeekBar by lazy { findViewById<SeekBar>(R.id.trimEndSeekBar) }
    private val speedLabel by lazy { findViewById<TextView>(R.id.speedLabel) }
    private val speedSlowerButton by lazy { findViewById<android.widget.Button>(R.id.speedSlowerButton) }
    private val speedFasterButton by lazy { findViewById<android.widget.Button>(R.id.speedFasterButton) }
    private val rotateButton by lazy { findViewById<android.widget.Button>(R.id.rotateButton) }
    private val filterButton by lazy { findViewById<android.widget.Button>(R.id.filterButton) }

    private var sourceUri: Uri? = null

    /** Original single-column geometry captured from the inflated layout. */
    private var gifSinglePreviewBottomMargin = 0
    private var gifSinglePanelHeight = 0
    private var appliedSplitMode: LargeScreenLayout.EditorLayoutMode? = null
    private var appliedCanvasFraction = LargeScreenLayout.CANVAS_FRACTION

    private var frames: List<GifCodec.GifFrame> = emptyList()
    private var speedMultiplier = 1.0f
    private var rotation = 0
    private var filter: ImageFilter = ImageFilter.NONE

    private val handler = Handler(Looper.getMainLooper())
    private var previewIndex = 0
    private var isPlaying = false

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (frames.isEmpty()) return
            preview.setImageBitmap(frames[previewIndex.coerceIn(0, frames.lastIndex)].bitmap)
            frameSeekBar.progress = previewIndex
            previewIndex = (previewIndex + 1).coerceAtMost(frames.lastIndex)
            if (previewIndex >= frames.lastIndex) previewIndex = 0
            val delay = (frames.getOrNull(previewIndex)?.delayMs ?: 100)
            val adjusted = (delay / speedMultiplier).toLong().coerceIn(16L, 1000L)
            handler.postDelayed(this, adjusted)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Round 6: immersive status bar (the theme's purple bar never
        // reaches the edge) + white status icons on the dark editor.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        sourceUri = intent.data ?: intent.getParcelableExtra<Uri>(EXTRA_MEDIA_URI)
        val uri = sourceUri
        if (uri == null) { finish(); return }

        // Image-editor-style action bar: 取消 closes, 保存 exports.
        gifCancelButton.setOnClickListener { finish() }
        gifSaveButton.setOnClickListener { onExport() }

        // Edge-to-edge: the root pads below the status bar and above the
        // navigation bar; the bottom-docked action bar sits on the nav inset.
        ViewCompat.setOnApplyWindowInsetsListener(gifRootLayout) { v, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.setPadding(0, status.top, 0, nav.bottom)
            insets
        }
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars =
            false

        // Capture the single-column geometry before any split is applied.
        // The preview must clear both the control panel and the bottom
        // action bar (round 6/7), so bake its height into the margin.
        gifSinglePreviewBottomMargin =
            (gifPreviewFrame.layoutParams as android.view.ViewGroup.MarginLayoutParams).bottomMargin +
                (gifActionBar.layoutParams?.height ?: 0).coerceAtLeast(0)
        gifSinglePanelHeight = gifControlPanel.layoutParams.height

        // configChanges: rotation re-arranges the inflated tree in place.
        gifRootLayout.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val density = v.resources.displayMetrics.density
            updateSplitMode(
                (v.width / density).roundToInt(),
                (v.height / density).roundToInt(),
            )
            applyPanelTopInset()
        }

        speedSlowerButton.setOnClickListener { changeSpeed(0.5f) }
        speedFasterButton.setOnClickListener { changeSpeed(2.0f) }
        rotateButton.setOnClickListener { rotation = (rotation + 90) % 360; applyStaticTransform() }
        filterButton.setOnClickListener { pickFilter() }

        frameSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    pausePreview()
                    frames.getOrNull(progress)?.let { preview.setImageBitmap(it.bitmap) }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) { pausePreview() }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        trimStartSeekBar.max = 100
        trimEndSeekBar.max = 100
        trimEndSeekBar.progress = 100

        loadingIndicator.show()
        lifecycleScope.launch {
            val decoded = withContext(Dispatchers.Default) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { GifCodec.decode(it) }
                }.getOrNull()
            }
            loadingIndicator.hide()
            if (decoded.isNullOrEmpty()) {
                Toast.makeText(this@GifEditorActivity, R.string.gif_editor_not_a_gif, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            frames = decoded
            frameSeekBar.max = frames.lastIndex
            startPreview()
        }
    }


    private fun changeSpeed(factor: Float) {
        speedMultiplier = (speedMultiplier * factor).coerceIn(0.25f, 8f)
        speedLabel.text = speedLabel(speedMultiplier)
    }

    private fun speedLabel(s: Float): String {
        val v = if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()
        return "${v}x"
    }

    private fun pickFilter() {
        val labels = arrayOf(
            getString(R.string.editor_filter_none),
            getString(R.string.editor_filter_grayscale),
            getString(R.string.editor_filter_sepia),
            getString(R.string.editor_filter_invert),
        )
        val filters = arrayOf(ImageFilter.NONE, ImageFilter.GRAYSCALE, ImageFilter.SEPIA, ImageFilter.INVERT)
        AlertDialog.Builder(this)
            .setTitle(R.string.editor_filter)
            .setItems(labels) { _, which ->
                filter = filters[which]
                applyStaticTransform()
            }
            .show()
    }

    /**
     * Landscape/large-screen split (ruling ⑥ round 3): preview left ~70%,
     * control panel as a full-height right column; restores the original
     * bottom panel in single-column. configChanges means orientation never
     * re-inflates, so this runs from the root layout listener.
     */
    private fun updateSplitMode(widthDp: Int, heightDp: Int) {
        // GIF editor: width-only split gate — 25%/50% full-width panes borrow
        // the large-screen/landscape two-column interface instead of falling
        // back (matching the image editor, fallBackWhenShort = false).
        // Round 10: every split-screen pane (landscape top/bottom, landscape
        // left/right, portrait top/bottom) is two-column even below 800dp.
        val mode = LargeScreenLayout.editorLayoutMode(
            widthDp,
            heightDp,
            fallBackWhenShort = false,
            inMultiWindow = isInMultiWindowMode,
        )
        // Round 10 follow-up: narrow panes widen the tools column to >= 200dp.
        val fraction = LargeScreenLayout.canvasFraction(widthDp)
        if (mode == appliedSplitMode &&
            (mode != LargeScreenLayout.EditorLayoutMode.TWO_COLUMN || fraction == appliedCanvasFraction)
        ) return
        // Not measured yet: keep the mode unmarked so the first real layout
        // pass still applies it.
        if (gifRootLayout.width <= 0) return
        val applied = ToolSidePanelSplit.apply(
            gifRootLayout, gifPreviewFrame, gifControlPanel, mode,
            gifSinglePreviewBottomMargin, gifSinglePanelHeight, fraction,
        )
        if (applied) {
            appliedSplitMode = mode
            appliedCanvasFraction = fraction
        }
    }

    /**
     * Keep content clear of the bottom-docked action bar (round 6/7): the
     * 取消/保存 bar spans the full width at the screen bottom, so both the
     * preview (left column / single stack) and the control panel stop
     * above it. The status-bar inset is handled by the root padding.
     */
    private fun applyPanelTopInset() {
        val actionBarH = gifActionBar.height.takeIf { it > 0 }
            ?: (56 * resources.displayMetrics.density).toInt()
        val previewLp =
            gifPreviewFrame.layoutParams as android.view.ViewGroup.MarginLayoutParams
        // Two-column: the action bar lives in the right column only, so the
        // preview keeps the full column height (round 10 — reserving the bar
        // height here left a 25% split pane with an ~8dp-tall preview).
        val previewBottom =
            if (appliedSplitMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN) {
                0
            } else {
                gifSinglePreviewBottomMargin
            }
        if (previewLp.bottomMargin != previewBottom) {
            previewLp.bottomMargin = previewBottom
            gifPreviewFrame.layoutParams = previewLp
        }
        val lp = gifControlPanel.layoutParams as android.view.ViewGroup.MarginLayoutParams
        val changed = lp.topMargin != 0 || lp.bottomMargin != actionBarH
        if (changed) {
            lp.topMargin = 0
            lp.bottomMargin = actionBarH
            gifControlPanel.layoutParams = lp
        }
        // Two-column: shrink the action bar to the panel column width and pin
        // it to the panel's bottom-right corner; single-column: full width.
        val twoColumn = appliedSplitMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN
        val density = resources.displayMetrics.density
        // Narrow right column (split-screen panes ~100-200dp): tighter panel
        // padding so the controls keep usable width; scrolling keeps the rest
        // reachable.
        val panelW = gifControlPanel.layoutParams.width
        val narrowColumn = twoColumn && panelW > 0 && panelW < (200 * density).roundToInt()
        val contentPad = ((if (narrowColumn) 8 else 16) * density).roundToInt()
        findViewById<View>(R.id.gifControlContent)?.let { content ->
            if (content.paddingLeft != contentPad) {
                content.setPadding(contentPad, contentPad, contentPad, contentPad)
            }
        }
        // Round 10 follow-up: in a narrow tools column (split-screen panes,
        // large font scale) the weighted Slower/1.0x/Faster and Rotate/Filter
        // rows squeezed each button until its label wrapped one letter per
        // line. Stack a row vertically, full width, whenever its measured
        // natural width does not fit the column; restore it when it fits.
        val columnW = (if (twoColumn && panelW > 0) panelW else gifRootLayout.width) - 2 * contentPad
        if (columnW > 0) {
            (speedSlowerButton.parent as? LinearLayout)?.let { fitControlRow(it, columnW) }
            (rotateButton.parent as? LinearLayout)?.let { fitControlRow(it, columnW) }
        }
        val abLp = gifActionBar.layoutParams as? CoordinatorLayout.LayoutParams ?: return
        // Two-column: match the panel column, but never squeeze 取消/保存
        // below their natural width (a 25% column of a ~400dp pane is ~100dp).
        val wantWidth = if (twoColumn && panelW > 0) {
            maxOf(panelW, actionBarNaturalWidth())
        } else {
            ViewGroup.LayoutParams.MATCH_PARENT
        }
        val wantGravity = if (twoColumn) Gravity.END or Gravity.BOTTOM else Gravity.BOTTOM
        if (abLp.width != wantWidth || abLp.gravity != wantGravity) {
            abLp.width = wantWidth
            abLp.gravity = wantGravity
            gifActionBar.layoutParams = abLp
        }
    }

    /** Original (width, height, weight) of each control-row child, for restoring. */
    private val controlRowParams = HashMap<View, Triple<Int, Int, Float>>()

    /**
     * Lay [row] out horizontally (weighted, the inflated design) when its
     * children's natural widths fit [availableW], otherwise stack them
     * vertically at full width so labels never wrap letter by letter.
     */
    private fun fitControlRow(row: LinearLayout, availableW: Int) {
        val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val natural = (0 until row.childCount).map { i ->
            val child = row.getChildAt(i)
            child.measure(unspecified, unspecified)
            val lp = child.layoutParams as ViewGroup.MarginLayoutParams
            child.measuredWidth + lp.marginStart + lp.marginEnd
        }
        val stack = LargeScreenLayout.shouldStackControlRow(natural, availableW)
        val wanted = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (row.orientation == wanted) return
        row.orientation = wanted
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            val lp = child.layoutParams as LinearLayout.LayoutParams
            val original = controlRowParams.getOrPut(child) { Triple(lp.width, lp.height, lp.weight) }
            if (stack) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.weight = 0f
            } else {
                lp.width = original.first
                lp.height = original.second
                lp.weight = original.third
            }
            child.layoutParams = lp
        }
    }

    /** Natural width of the 取消/保存 row plus the bar's horizontal padding. */
    private fun actionBarNaturalWidth(): Int {
        val bar = gifActionBar as? ViewGroup ?: return 0
        val row = bar.getChildAt(0) as? ViewGroup ?: return 0
        var contentW = 0
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (child.layoutParams.width == 0) continue // the weighted spacer
            child.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            contentW += child.measuredWidth
        }
        val gap = (8 * resources.displayMetrics.density).roundToInt()
        return contentW + gap + bar.paddingLeft + bar.paddingRight
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        // Entering/leaving split-screen flips the two-column gate even when
        // the pane size stays the same (round 10).
        val density = resources.displayMetrics.density
        if (gifRootLayout.width > 0) {
            updateSplitMode(
                (gifRootLayout.width / density).roundToInt(),
                (gifRootLayout.height / density).roundToInt(),
            )
            applyPanelTopInset()
        }
    }

    private fun applyStaticTransform() {
        if (frames.isEmpty()) return
        val first = frames[0].bitmap
        preview.setImageBitmap(transform(first))
    }

    private fun transform(src: Bitmap): Bitmap {
        var out = src
        if (rotation != 0) {
            val m = Matrix().apply { postRotate(rotation.toFloat()) }
            out = Bitmap.createBitmap(out, 0, 0, out.width, out.height, m, true)
        }
        if (filter != ImageFilter.NONE) {
            val filtered = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(filtered)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(filter.colorMatrix())
            }
            canvas.drawBitmap(out, 0f, 0f, paint)
            out = filtered
        }
        return out
    }

    private fun startPreview() {
        if (isPlaying || frames.isEmpty()) return
        isPlaying = true
        previewIndex = 0
        handler.post(frameRunnable)
    }

    private fun pausePreview() {
        isPlaying = false
        handler.removeCallbacks(frameRunnable)
    }

    override fun onPause() {
        pausePreview()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        startPreview()
    }

    private fun onExport() {
        pausePreview()
        if (frames.isEmpty()) return

        // Compute the trimmed, re-timed, transformed frame set on a background
        // thread, then encode and write to the MediaStore.
        loadingIndicator.show()
        lifecycleScope.launch {
            val data = withContext(Dispatchers.Default) {
                val startRatio = trimStartSeekBar.progress / 100f
                val endRatio = trimEndSeekBar.progress / 100f
                val total = frames.size
                val start = (startRatio * total).toInt().coerceIn(0, total - 1)
                val end = (endRatio * total).toInt().coerceIn(start + 1, total)
                val sub = frames.subList(start, end)
                val processed = sub.map { f ->
                    GifCodec.GifFrame(transform(f.bitmap), (f.delayMs / speedMultiplier).toInt().coerceAtLeast(20))
                }
                val out = ByteArrayOutputStream()
                runCatching { GifCodec.encode(processed, out) }.getOrNull()?.let { out.toByteArray() }
            }
            loadingIndicator.hide()
            if (data == null) {
                Toast.makeText(this@GifEditorActivity, R.string.gif_editor_export_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                try {
                    writeToMediaStore(data)
                    true
                } catch (e: CancellationException) {
                    // The pending row is already deleted; let the cancellation propagate.
                    throw e
                } catch (e: Exception) {
                    Log.e("GifEditorActivity", "GIF export failed", e)
                    false
                }
            }
            Toast.makeText(
                this@GifEditorActivity,
                if (ok) R.string.gif_editor_exported else R.string.gif_editor_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) {
                setResult(Activity.RESULT_OK)
                finish()
            }
        }
    }

    /** Writes [bytes] as a new GIF; a failed or cancelled write leaves no pending row behind. */
    private suspend fun writeToMediaStore(bytes: ByteArray): Uri {
        val collection = android.provider.MediaStore.Images.Media
            .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val name = "Glimpse_GIF_${System.currentTimeMillis()}"
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "$name.gif")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/gif")
            put(
                android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                "${android.os.Environment.DIRECTORY_PICTURES}/Glimpse"
            )
        }
        return PendingMediaStoreWrite.insert(contentResolver, collection, values) {
            it.write(bytes)
        }
    }

    companion object {
        const val EXTRA_MEDIA_URI = "media_uri"

        fun createIntent(context: android.content.Context, uri: Uri) =
            Intent(context, GifEditorActivity::class.java).apply { data = uri }
    }
}
