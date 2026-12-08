/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ui.MediaEditorCropTab
import org.lineageos.glimpse.ui.MediaEditorShell
import org.lineageos.glimpse.ui.MediaEditorTabs
import org.lineageos.glimpse.ui.views.TrimTimelineView
import org.lineageos.glimpse.utils.media.GifCodec
import org.lineageos.glimpse.utils.media.ImageFilter
import org.lineageos.glimpse.utils.media.MediaEditGeometry
import org.lineageos.glimpse.utils.media.MediaFrameTransform
import org.lineageos.glimpse.utils.media.PendingMediaStoreWrite
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Module 7: a fully-offline GIF editor, on the shared video / GIF editor
 * shell since round 15 ⑤ ([MediaEditorShell], ADR 0003):
 *  - 【动图】 frame timeline with 剪辑 handles, play / pause, frame scrubber
 *    and speed;
 *  - 【裁剪】 ratio presets and rotate 90°;
 *  - 【滤镜】 colour filters.
 * Saving always writes a new GIF; the original is never overwritten.
 */
class GifEditorActivity : AppCompatActivity(R.layout.activity_media_editor) {

    private lateinit var shell: MediaEditorShell
    private lateinit var tabs: MediaEditorTabs
    private lateinit var cropTab: MediaEditorCropTab

    private val preview by lazy { ImageView(this).apply {
        contentDescription = getString(R.string.gif_editor_title)
        scaleType = ImageView.ScaleType.FIT_CENTER
    } }
    private val timeline by lazy { findViewById<TrimTimelineView>(R.id.gifTrimTimeline) }
    private val playButton by lazy { findViewById<MaterialButton>(R.id.gifPlayButton) }
    private val frameSeekBar by lazy { findViewById<SeekBar>(R.id.frameSeekBar) }
    private val speedLabel by lazy { findViewById<TextView>(R.id.speedLabel) }
    private val speedSlowerButton by lazy { findViewById<View>(R.id.speedSlowerButton) }
    private val speedFasterButton by lazy { findViewById<View>(R.id.speedFasterButton) }
    private val rotateButton by lazy { findViewById<View>(R.id.rotateButton) }
    private val filterChips by lazy { findViewById<ChipGroup>(R.id.gifFilterChips) }

    private var sourceUri: Uri? = null

    private var frames: List<GifCodec.GifFrame> = emptyList()
    private var speedMultiplier = 1.0f
    private var rotation = 0
    private var filter: ImageFilter = ImageFilter.NONE

    private val handler = Handler(Looper.getMainLooper())
    private var previewIndex = 0
    private var isPlaying = false

    /** Frames kept by the 剪辑 handles. */
    private val keptRange: IntRange
        get() = MediaEditGeometry.frameRange(timeline.startFraction, timeline.endFraction, frames.size)

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (frames.isEmpty() || !isPlaying) return
            val range = keptRange
            if (previewIndex !in range) previewIndex = range.first
            showFrame(previewIndex)
            val delay = frames[previewIndex].delayMs
            previewIndex = if (previewIndex >= range.last) range.first else previewIndex + 1
            val adjusted = MediaEditGeometry.speedDelayMs(delay, speedMultiplier).toLong().coerceIn(16L, 1000L)
            handler.postDelayed(this, adjusted)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Round 6: immersive status bar with white icons on the dark editor.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        sourceUri = intent.data ?: intent.getParcelableExtra<Uri>(EXTRA_MEDIA_URI)
        val uri = sourceUri
        if (uri == null) { finish(); return }

        shell = MediaEditorShell(this)
        shell.setPreviewView(preview)
        val pages = shell.inflatePages(R.layout.layout_gif_editor_pages)
        tabs = MediaEditorTabs(
            shell.tabRow,
            listOf(
                getString(R.string.gif_editor_tab_animation),
                getString(R.string.media_editor_tab_crop),
                getString(R.string.media_editor_tab_filters),
            ),
            pages,
        ) { onTabSelected(it) }
        cropTab = MediaEditorCropTab(shell.crop, findViewById(R.id.mediaEditorRatioChips))
        shell.fittedRows += findViewById<LinearLayout>(R.id.gifSpeedRow)

        shell.cancel.setOnClickListener { finish() }
        shell.save.setOnClickListener { onExport() }

        speedSlowerButton.setOnClickListener { changeSpeed(faster = false) }
        speedFasterButton.setOnClickListener { changeSpeed(faster = true) }
        speedLabel.text = speedLabel(speedMultiplier)
        playButton.setOnClickListener { if (isPlaying) pausePreview() else startPreview() }
        rotateButton.setOnClickListener { rotate() }
        setupFilterChips()

        var lastStart = 0f
        timeline.onRangeChanged = { start, _, fromUser ->
            if (fromUser && frames.isNotEmpty()) {
                pausePreview()
                // Show the frame under the handle being dragged.
                val range = keptRange
                previewIndex = if (start != lastStart) range.first else range.last
                lastStart = start
                showFrame(previewIndex)
            }
        }
        timeline.onSeek = { fraction ->
            pausePreview()
            if (frames.isNotEmpty()) {
                previewIndex = (fraction * frames.lastIndex).roundToInt().coerceIn(keptRange.first, keptRange.last)
                showFrame(previewIndex)
            }
        }

        frameSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && frames.isNotEmpty()) {
                    pausePreview()
                    previewIndex = progress.coerceIn(0, frames.lastIndex)
                    showFrame(previewIndex)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) { pausePreview() }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        shell.loading.show()
        lifecycleScope.launch {
            val decoded = withContext(Dispatchers.Default) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { GifCodec.decode(it) }
                }.getOrNull()
            }
            shell.loading.hide()
            if (decoded.isNullOrEmpty()) {
                Toast.makeText(this@GifEditorActivity, R.string.gif_editor_not_a_gif, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            frames = decoded
            frameSeekBar.max = frames.lastIndex
            timeline.setThumbnails(thumbnails(decoded))
            shell.save.isEnabled = true
            startPreview()
        }
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        shell.onMultiWindowModeChanged()
    }

    /** Up to ten evenly spaced frames, scaled down for the timeline. */
    private suspend fun thumbnails(frames: List<GifCodec.GifFrame>): List<Bitmap> = withContext(Dispatchers.Default) {
        val count = minOf(10, frames.size)
        val height = (56 * resources.displayMetrics.density).roundToInt()
        (0 until count).map { i ->
            val src = frames[(i * frames.size) / count].bitmap
            val w = (src.width * height / src.height.toFloat()).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(src, w, height, true)
        }
    }

    private fun onTabSelected(index: Int) {
        if (index == TAB_CROP) {
            pausePreview()
            frames.getOrNull(previewIndex.coerceIn(0, frames.lastIndex.coerceAtLeast(0)))?.let {
                cropTab.show(MediaFrameTransform.rotateAndCrop(it.bitmap, rotation, null), rotation)
            }
            preview.isVisible = false
        } else {
            cropTab.hide()
            preview.isVisible = true
            showFrame(previewIndex)
            if (index == TAB_ANIMATION) startPreview()
        }
    }

    private fun rotate() {
        rotation = (rotation + 90) % 360
        cropTab.onRotated()
        if (tabs.selected == TAB_CROP) {
            frames.getOrNull(previewIndex)?.let {
                cropTab.show(MediaFrameTransform.rotateAndCrop(it.bitmap, rotation, null), rotation)
            }
        } else {
            showFrame(previewIndex)
        }
    }

    private fun setupFilterChips() {
        val labels = mapOf(
            ImageFilter.NONE to R.string.editor_filter_none,
            ImageFilter.GRAYSCALE to R.string.editor_filter_grayscale,
            ImageFilter.SEPIA to R.string.editor_filter_sepia,
            ImageFilter.INVERT to R.string.editor_filter_invert,
            ImageFilter.WARM to R.string.editor_filter_warm,
            ImageFilter.COOL to R.string.editor_filter_cool,
        )
        labels.forEach { (f, label) ->
            filterChips.addView(Chip(this).apply {
                id = View.generateViewId()
                text = getString(label)
                isCheckable = true
                isChecked = f == ImageFilter.NONE
                setOnClickListener {
                    filter = f
                    applyPreviewFilter()
                }
            })
        }
    }

    /** Live 滤镜 preview: a colour filter on the image view, no per-frame copies. */
    private fun applyPreviewFilter() {
        preview.colorFilter = if (filter == ImageFilter.NONE) null else ColorMatrixColorFilter(filter.colorMatrix())
    }

    /** Show frame [index] with the current 裁剪 (rotation + crop) applied. */
    private fun showFrame(index: Int) {
        val frame = frames.getOrNull(index) ?: return
        val crop: RectF? = cropTab.currentCrop()
        preview.setImageBitmap(MediaFrameTransform.rotateAndCrop(frame.bitmap, rotation, crop))
        frameSeekBar.progress = index
        if (frames.size > 1) timeline.playheadFraction = index / frames.lastIndex.toFloat()
    }

    private fun changeSpeed(faster: Boolean) {
        speedMultiplier = MediaEditGeometry.stepSpeed(speedMultiplier, faster)
        speedLabel.text = speedLabel(speedMultiplier)
    }

    private fun speedLabel(s: Float): String {
        val v = if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()
        return "${v}x"
    }

    private fun startPreview() {
        if (isPlaying || frames.isEmpty() || tabs.selected == TAB_CROP) return
        isPlaying = true
        playButton.setIconResource(R.drawable.ic_pause)
        playButton.contentDescription = getString(R.string.media_editor_pause)
        handler.post(frameRunnable)
    }

    private fun pausePreview() {
        isPlaying = false
        handler.removeCallbacks(frameRunnable)
        if (::tabs.isInitialized) {
            playButton.setIconResource(R.drawable.ic_play_arrow)
            playButton.contentDescription = getString(R.string.media_editor_play)
        }
    }

    override fun onPause() {
        pausePreview()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::tabs.isInitialized && tabs.selected == TAB_ANIMATION) startPreview()
    }

    private fun onExport() {
        pausePreview()
        if (frames.isEmpty()) return
        val range = keptRange
        val crop = cropTab.currentCrop()
        val rotationNow = rotation
        val filterNow = filter
        val speed = speedMultiplier

        // Trim, re-time and transform the frames off the main thread, then
        // encode and write a new copy to the MediaStore.
        shell.loading.show()
        shell.save.isEnabled = false
        lifecycleScope.launch {
            val data = withContext(Dispatchers.Default) {
                val processed = frames.slice(range).map { f ->
                    val cropped = MediaFrameTransform.rotateAndCrop(f.bitmap, rotationNow, crop)
                    GifCodec.GifFrame(
                        MediaFrameTransform.filter(cropped, filterNow),
                        MediaEditGeometry.speedDelayMs(f.delayMs, speed),
                    )
                }
                val out = ByteArrayOutputStream()
                runCatching { GifCodec.encode(processed, out) }.getOrNull()?.let { out.toByteArray() }
            }
            shell.loading.hide()
            shell.save.isEnabled = true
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
        private const val TAB_ANIMATION = 0
        private const val TAB_CROP = 1

        fun createIntent(context: android.content.Context, uri: Uri) =
            Intent(context, GifEditorActivity::class.java).apply { data = uri }
    }
}
