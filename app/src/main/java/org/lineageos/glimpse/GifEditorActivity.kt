/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ui.MediaEditorAdjustTab
import org.lineageos.glimpse.ui.MediaEditorCropTab
import org.lineageos.glimpse.ui.MediaEditorFilterTab
import org.lineageos.glimpse.ui.MediaEditorShell
import org.lineageos.glimpse.ui.MediaEditorTabs
import org.lineageos.glimpse.ui.views.TrimTimelineView
import org.lineageos.glimpse.utils.media.FrameExporter
import org.lineageos.glimpse.utils.media.GifCodec
import org.lineageos.glimpse.utils.media.MediaColorGrade
import org.lineageos.glimpse.utils.media.MediaEditGeometry
import org.lineageos.glimpse.utils.media.MediaEditState
import org.lineageos.glimpse.utils.media.MediaFrameTransform
import org.lineageos.glimpse.utils.media.PendingMediaStoreWrite
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Module 7: a fully-offline GIF editor, on the shared video / GIF editor
 * shell since round 15 ⑤ ([MediaEditorShell], ADR 0003). Round 16 gives it
 * the video editor's Google Photos layout:
 *  - the ▷ 0:00 ──●── playback bar under the canvas on every tab;
 *  - 【动图】 frame timeline with 剪辑 handles; round 17: laid out like the
 *    video's 【视频】 — the timeline is the progress bar ("00:00 / 00:05", a
 *    round ▷ on the canvas, no playback bar), then 上一帧 / 下一帧 / 1X
 *    (0.5X–4X) / 导出帧 (the frame as shot, as a new JPEG);
 *  - 【裁剪】 the image editor's crop row (拉直 ruler, 比例 / 旋转 / 自由, 重置);
 *  - 【调整】 对比度 / 饱和度 / 色温 and 【滤镜】;
 *  - tab pills at the bottom, above 取消 / 保存副本 (grey until there is an edit).
 * Saving always writes a new GIF; the original is never overwritten.
 */
class GifEditorActivity : AppCompatActivity(R.layout.activity_media_editor) {

    private lateinit var shell: MediaEditorShell
    private lateinit var tabs: MediaEditorTabs
    private lateinit var cropTab: MediaEditorCropTab
    private lateinit var adjustTab: MediaEditorAdjustTab
    private lateinit var filterTab: MediaEditorFilterTab

    private val preview by lazy { ImageView(this).apply {
        contentDescription = getString(R.string.gif_editor_title)
        scaleType = ImageView.ScaleType.FIT_CENTER
    } }
    private val timeline by lazy { findViewById<TrimTimelineView>(R.id.gifTrimTimeline) }
    private val speedButton by lazy { findViewById<TextView>(R.id.gifSpeedButton) }

    private var sourceUri: Uri? = null

    private var frames: List<GifCodec.GifFrame> = emptyList()

    /** Start time of every frame (ms), plus the total at the end, at 1x. */
    private var frameStartsMs: LongArray = LongArray(1)
    private var speedMultiplier = 1.0f
    private var exporting = false
    private var exportingFrame = false

    private val handler = Handler(Looper.getMainLooper())
    private var previewIndex = 0

    /** The frame on the canvas (previewIndex is the next one while playing). */
    private var shownIndex = 0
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
                getString(R.string.media_editor_tab_adjust),
                getString(R.string.media_editor_tab_filters),
            ),
            pages,
        ) { onTabSelected(it) }
        cropTab = MediaEditorCropTab(shell.crop, findViewById(R.id.gifPageCrop))
        cropTab.onChanged = {
            if (tabs.selected != TAB_CROP) showFrame(previewIndex)
            updateSave()
        }
        adjustTab = MediaEditorAdjustTab(findViewById(R.id.gifPageAdjust)) { applyColour() }
        filterTab = MediaEditorFilterTab(findViewById(R.id.gifPageFilter)) { applyColour() }

        shell.cancel.setOnClickListener { finish() }
        shell.save.setOnClickListener { onExport() }
        shell.save.isEnabled = false

        shell.playbar.timeLabel = findViewById(R.id.gifTimeLabel)
        shell.playbar.showTimelineMode(true)
        speedButton.setOnClickListener { setSpeed(MediaEditGeometry.nextSpeed(speedMultiplier)) }
        setSpeed(1f)
        findViewById<View>(R.id.gifPrevFrameButton).setOnClickListener { stepFrame(-1) }
        findViewById<View>(R.id.gifNextFrameButton).setOnClickListener { stepFrame(1) }
        findViewById<View>(R.id.gifExportFrameButton).setOnClickListener { onExportFrame() }
        shell.playbar.onTogglePlay = {
            if (isPlaying) {
                pausePreview()
            } else {
                if (tabs.selected == TAB_CROP) tabs.select(TAB_ANIMATION)
                startPreview()
            }
        }
        shell.playbar.onSeek = { offsetMs ->
            pausePreview()
            if (frames.isNotEmpty()) {
                val range = keptRange
                val target = frameStartsMs[range.first] + offsetMs
                previewIndex = range.lastOrNull { frameStartsMs[it] <= target } ?: range.first
                showFrame(previewIndex)
            }
        }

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
            updatePlaybarLength()
            updateSave()
        }
        timeline.onSeek = { fraction ->
            pausePreview()
            if (frames.isNotEmpty()) {
                previewIndex = (fraction * frames.lastIndex).roundToInt().coerceIn(keptRange.first, keptRange.last)
                showFrame(previewIndex)
            }
        }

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
            frameStartsMs = LongArray(decoded.size + 1).also { starts ->
                decoded.forEachIndexed { i, f -> starts[i + 1] = starts[i] + f.delayMs }
            }
            val thumbs = thumbnails(decoded)
            timeline.setThumbnails(thumbs)
            thumbs.getOrNull(thumbs.size / 2)?.let { filterTab.setSample(it) }
            updatePlaybarLength()
            updateSave()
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
        // Round 17: 【动图】 uses the timeline and the round ▷; other tabs the playback bar.
        shell.playbar.showTimelineMode(index == TAB_ANIMATION)
        if (index == TAB_CROP) {
            pausePreview()
            frames.getOrNull(shownIndex.coerceIn(0, frames.lastIndex.coerceAtLeast(0)))?.let {
                cropTab.setSourceFrame(it.bitmap)
            }
            cropTab.show()
            preview.isVisible = false
        } else {
            cropTab.hide()
            preview.isVisible = true
            showFrame(previewIndex)
            if (index == TAB_ANIMATION) startPreview()
        }
        updateSave()
    }

    private fun colourMatrix(): FloatArray? = MediaColorGrade.matrix(filterTab.filter, adjustTab.params)

    /** Live 调整 / 滤镜 preview: a colour filter on the image view, no per-frame copies. */
    private fun applyColour() {
        val matrix = colourMatrix()
        preview.colorFilter = matrix?.let { ColorMatrixColorFilter(ColorMatrix(it)) }
        cropTab.colorMatrix = matrix
        updateSave()
    }

    private fun editState(): MediaEditState {
        val crop = cropTab.currentCrop()
        return MediaEditState(
            trimStart = timeline.startFraction,
            trimEnd = timeline.endFraction,
            rotation = cropTab.rotation,
            straighten = cropTab.straighten,
            crop = crop?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) },
            speed = speedMultiplier,
            filter = filterTab.filter,
            adjust = adjustTab.params,
        )
    }

    /** 保存副本 only once there is something to save (Google Photos). */
    private fun updateSave() {
        if (!::shell.isInitialized) return
        shell.save.isEnabled = frames.isNotEmpty() && !exporting && editState().isEdited
    }

    /** The playback bar counts the kept frames at the chosen speed. */
    private fun updatePlaybarLength() {
        if (frames.isEmpty()) return
        val range = keptRange
        shell.playbar.setLength(scaled(frameStartsMs[range.last + 1] - frameStartsMs[range.first]))
    }

    private fun scaled(ms: Long): Long = (ms / speedMultiplier.coerceAtLeast(0.01f)).roundToLong()

    /** Show frame [index] with the current 裁剪 (旋转 + 拉直 + crop) applied. */
    private fun showFrame(index: Int) {
        val frame = frames.getOrNull(index) ?: return
        val crop: RectF? = cropTab.currentCrop()
        preview.setImageBitmap(
            MediaFrameTransform.rotateAndCrop(frame.bitmap, cropTab.rotation, cropTab.straighten, crop),
        )
        shownIndex = index
        if (frames.size > 1) timeline.playheadFraction = index / frames.lastIndex.toFloat()
        val first = keptRange.first
        shell.playbar.setPosition(scaled((frameStartsMs[index] - frameStartsMs[first]).coerceAtLeast(0L)))
    }

    /** 1X button: 0.5X → 1X → 1.5X → 2X → 4X (round 17, replaces 减速 / 加速). */
    private fun setSpeed(next: Float) {
        speedMultiplier = next
        val label = MediaEditGeometry.speedLabel(next)
        speedButton.text = label
        speedButton.contentDescription = getString(R.string.media_editor_speed, label)
        updatePlaybarLength()
        if (frames.isNotEmpty()) showFrame(shownIndex)
        updateSave()
    }

    /** 上一帧 / 下一帧 inside the kept range (round 17, replaces the 逐帧 slider). */
    private fun stepFrame(delta: Int) {
        if (frames.isEmpty()) return
        pausePreview()
        val range = keptRange
        val target = (shownIndex + delta).coerceIn(range.first, range.last)
        previewIndex = target
        showFrame(target)
    }

    /** 导出帧: the frame on the canvas, as decoded (no 裁剪 / 调整 / 滤镜), as a new JPEG. */
    private fun onExportFrame() {
        val frame = frames.getOrNull(shownIndex)?.bitmap ?: return
        if (exportingFrame) return
        exportingFrame = true
        pausePreview()
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    FrameExporter.save(contentResolver, frame)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GifEditorActivity", "Frame export failed", e)
                    false
                }
            }
            exportingFrame = false
            Toast.makeText(
                this@GifEditorActivity,
                if (ok) R.string.media_editor_frame_exported else R.string.media_editor_frame_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun startPreview() {
        if (isPlaying || frames.isEmpty() || tabs.selected == TAB_CROP) return
        isPlaying = true
        shell.playbar.setPlaying(true)
        handler.post(frameRunnable)
    }

    private fun pausePreview() {
        isPlaying = false
        handler.removeCallbacks(frameRunnable)
        if (::shell.isInitialized) shell.playbar.setPlaying(false)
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
        if (frames.isEmpty() || exporting || !editState().isEdited) return
        val range = keptRange
        val crop = cropTab.currentCrop()
        val rotationNow = cropTab.rotation
        val straightenNow = cropTab.straighten
        val matrix = colourMatrix()
        val speed = speedMultiplier

        // Trim, re-time and transform the frames off the main thread, then
        // encode and write a new copy to the MediaStore.
        exporting = true
        shell.loading.show()
        updateSave()
        lifecycleScope.launch {
            val data = withContext(Dispatchers.Default) {
                val processed = frames.slice(range).map { f ->
                    val cropped = MediaFrameTransform.rotateAndCrop(f.bitmap, rotationNow, straightenNow, crop)
                    GifCodec.GifFrame(
                        MediaFrameTransform.grade(cropped, matrix),
                        MediaEditGeometry.speedDelayMs(f.delayMs, speed),
                    )
                }
                val out = ByteArrayOutputStream()
                runCatching { GifCodec.encode(processed, out) }.getOrNull()?.let { out.toByteArray() }
            }
            if (data == null) {
                exporting = false
                shell.loading.hide()
                updateSave()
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
            exporting = false
            shell.loading.hide()
            updateSave()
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
