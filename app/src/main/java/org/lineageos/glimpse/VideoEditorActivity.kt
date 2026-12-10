/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import android.widget.ImageButton
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
import org.lineageos.glimpse.utils.media.MediaColorGrade
import org.lineageos.glimpse.utils.media.MediaEditGeometry
import org.lineageos.glimpse.utils.media.MediaEditState
import org.lineageos.glimpse.utils.media.PendingMediaStoreWrite
import org.lineageos.glimpse.utils.media.VideoExporter
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Round 15 ④: video editor in the style of Google Photos, on the shared
 * video / GIF editor shell ([MediaEditorShell], ADR 0003). Round 16 follows
 * the Google Photos layout more closely:
 *  - a ▷ 0:00 ──●── playback bar under the canvas on every tab;
 *  - 【视频】 thumbnail timeline with 剪辑 handles and 静音;
 *  - round 17: on 【视频】 the timeline is the progress bar ("00:00 / 00:05"
 *    under it, a round ▷ on the canvas, no playback bar), with 静音 / 1X
 *    (0.5X–4X; not 1X = no sound) / 导出帧 (the raw frame as a new JPEG);
 *  - 【裁剪】 the image editor's crop row: 0° ruler (拉直), 比例 / 旋转 / 自由, 重置;
 *  - 【调整】 对比度 / 饱和度 / 色温 and 【滤镜】, previewed live on the player;
 *  - the tab pills at the bottom, above 取消 / 保存副本, which stays grey
 *    until there is an edit.
 * 保存副本 always writes a new MP4 copy ([VideoExporter]); the original is kept.
 */
class VideoEditorActivity : AppCompatActivity(R.layout.activity_media_editor) {

    private lateinit var shell: MediaEditorShell
    private lateinit var tabs: MediaEditorTabs
    private lateinit var cropTab: MediaEditorCropTab
    private lateinit var adjustTab: MediaEditorAdjustTab
    private lateinit var filterTab: MediaEditorFilterTab
    private var player: ExoPlayer? = null

    private lateinit var previewArea: FrameLayout
    private val cropContainer by lazy { findViewById<FrameLayout>(R.id.videoCropContainer) }
    private val playerView by lazy { findViewById<PlayerView>(R.id.videoPlayerView) }
    private val timeline by lazy { findViewById<TrimTimelineView>(R.id.videoTrimTimeline) }
    private val muteButton by lazy { findViewById<ImageButton>(R.id.videoMuteButton) }
    private val speedButton by lazy { findViewById<TextView>(R.id.videoSpeedButton) }
    private val exportFrameButton by lazy { findViewById<View>(R.id.videoExportFrameButton) }

    private lateinit var sourceUri: Uri
    private var durationMs = 0L

    /** Upright (source-rotation applied) video size. */
    private var videoWidth = 0
    private var videoHeight = 0
    private var muted = false
    private var speed = 1f
    private var exporting = false
    private var exportingFrame = false
    private var loaded = false

    private val handler = Handler(Looper.getMainLooper())

    /** Keeps playback inside the 剪辑 range and moves the playheads. */
    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (durationMs > 0) {
                val (startMs, endMs) = trimRangeMs()
                val position = p.currentPosition
                if (p.isPlaying && position >= endMs) p.seekTo(startMs)
                timeline.playheadFraction = position / durationMs.toFloat()
                shell.playbar.setPosition((position - startMs).coerceIn(0L, endMs - startMs))
            }
            handler.postDelayed(this, 40)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val uri = intent.data ?: intent.getParcelableExtra<Uri>(EXTRA_MEDIA_URI)
        if (uri == null) { finish(); return }
        sourceUri = uri

        shell = MediaEditorShell(this)
        previewArea = LayoutInflater.from(this)
            .inflate(R.layout.layout_video_preview, shell.preview, false) as FrameLayout
        shell.setPreviewView(previewArea)
        val pages = shell.inflatePages(R.layout.layout_video_editor_pages)
        tabs = MediaEditorTabs(
            shell.tabRow,
            listOf(
                getString(R.string.video_editor_tab_video),
                getString(R.string.media_editor_tab_crop),
                getString(R.string.media_editor_tab_adjust),
                getString(R.string.media_editor_tab_filters),
            ),
            pages,
        ) { onTabSelected(it) }
        cropTab = MediaEditorCropTab(shell.crop, findViewById(R.id.videoPageCrop))
        cropTab.onChanged = {
            if (tabs.selected != TAB_CROP) layoutPreview()
            updateSave()
        }
        adjustTab = MediaEditorAdjustTab(findViewById(R.id.videoPageAdjust)) { applyColour() }
        filterTab = MediaEditorFilterTab(findViewById(R.id.videoPageFilter)) { applyColour() }

        shell.cancel.setOnClickListener { finish() }
        shell.save.setOnClickListener { onExport() }
        shell.save.isEnabled = false
        shell.onLayoutModeChanged = { previewArea.post { layoutPreview() } }
        previewArea.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                previewArea.post { layoutPreview() }
            }
        }

        val exo = ExoPlayer.Builder(this).build()
        player = exo
        playerView.player = exo
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = shell.playbar.setPlaying(isPlaying)
        })
        exo.setMediaItem(MediaItem.fromUri(uri))
        exo.prepare()

        shell.playbar.onTogglePlay = { togglePlay() }
        shell.playbar.onSeek = { offsetMs ->
            val (startMs, endMs) = trimRangeMs()
            player?.seekTo((startMs + offsetMs).coerceIn(startMs, endMs))
        }
        muteButton.setOnClickListener { setMuted(!muted) }
        shell.playbar.timeLabel = findViewById(R.id.videoTimeLabel)
        shell.playbar.showTimelineMode(true)
        speedButton.setOnClickListener { setSpeed(MediaEditGeometry.nextSpeed(speed)) }
        setSpeed(1f)
        exportFrameButton.setOnClickListener { onExportFrame() }
        timeline.onRangeChanged = { start, end, fromUser ->
            updateTrimLabel()
            if (fromUser && durationMs > 0) {
                player?.pause()
                // Show the frame under the handle being dragged.
                val (startMs, endMs) = trimRangeMs()
                val atStart = kotlin.math.abs(start - lastStart) > kotlin.math.abs(end - lastEnd)
                player?.seekTo(if (atStart) startMs else (endMs - 1).coerceAtLeast(startMs))
                lastStart = start
                lastEnd = end
            }
            updateSave()
        }
        timeline.onSeek = { fraction ->
            player?.seekTo((fraction * durationMs).roundToLong())
        }

        shell.loading.show()
        lifecycleScope.launch {
            val loadedThumbs = withContext(Dispatchers.IO) { runCatching { loadMetadata(uri) }.getOrNull() }
            shell.loading.hide()
            if (loadedThumbs == null || durationMs <= 0) {
                Toast.makeText(this@VideoEditorActivity, R.string.video_editor_load_failed, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            timeline.minGapFraction = (500f / durationMs).coerceAtMost(1f)
            timeline.setThumbnails(loadedThumbs)
            loadedThumbs.getOrNull(loadedThumbs.size / 2)?.let { filterTab.setSample(it) }
            updateTrimLabel()
            layoutPreview()
            loaded = true
            updateSave()
            // Round 17: opens paused on the first frame, like Google Photos.
        }
        handler.post(ticker)
    }

    private var lastStart = 0f
    private var lastEnd = 1f

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        shell.onMultiWindowModeChanged()
    }

    override fun onPause() {
        player?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        super.onDestroy()
    }

    /** Duration, upright size and ten timeline thumbnails. */
    private fun loadMetadata(uri: Uri): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val r = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            videoWidth = if (r % 180 == 0) w else h
            videoHeight = if (r % 180 == 0) h else w
            if (durationMs <= 0 || videoWidth <= 0 || videoHeight <= 0) return emptyList()
            val thumbH = (56 * resources.displayMetrics.density).roundToInt()
            val thumbW = (thumbH * videoWidth / videoHeight.toFloat()).roundToInt().coerceAtLeast(1)
            return (0 until THUMBNAILS).mapNotNull { i ->
                val us = (durationMs * 1000L * (2 * i + 1)) / (2 * THUMBNAILS)
                retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, thumbW, thumbH)
            }
        } finally {
            retriever.release()
        }
    }

    /** The upright frame at [positionMs], at most [CROP_FRAME_MAX] px on its long side. */
    private fun frameAt(positionMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, sourceUri)
            val long = maxOf(videoWidth, videoHeight).coerceAtLeast(1)
            if (long > CROP_FRAME_MAX) {
                val scale = CROP_FRAME_MAX / long.toFloat()
                retriever.getScaledFrameAtTime(
                    positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    (videoWidth * scale).roundToInt().coerceAtLeast(1), (videoHeight * scale).roundToInt().coerceAtLeast(1),
                )
            } else {
                retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not read a frame", e)
            null
        } finally {
            retriever.release()
        }
    }

    private fun trimRangeMs(): Pair<Long, Long> =
        MediaEditGeometry.trimRangeMs(timeline.startFraction, timeline.endFraction, durationMs)

    private fun updateTrimLabel() {
        if (durationMs <= 0) return
        val (startMs, endMs) = trimRangeMs()
        shell.playbar.setLength(endMs - startMs)
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            val (startMs, endMs) = trimRangeMs()
            if (p.currentPosition !in startMs until endMs) p.seekTo(startMs)
            if (tabs.selected == TAB_CROP) tabs.select(TAB_VIDEO)
            p.play()
        }
    }

    private fun setMuted(mute: Boolean) {
        muted = mute
        updateSound()
        muteButton.isSelected = mute
        muteButton.setImageResource(if (mute) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
        muteButton.contentDescription =
            getString(if (mute) R.string.video_editor_unmute else R.string.video_editor_mute)
        updateSave()
    }

    /** 1X button: 0.5X → 1X → 1.5X → 2X → 4X. Any speed but 1X saves without sound. */
    private fun setSpeed(next: Float) {
        speed = next
        val label = MediaEditGeometry.speedLabel(next)
        speedButton.text = label
        speedButton.contentDescription = getString(R.string.media_editor_speed, label)
        player?.setPlaybackSpeed(next)
        // The copy has no sound at another speed: preview it silent and grey out 静音.
        muteButton.isEnabled = isNormalSpeed()
        muteButton.alpha = if (isNormalSpeed()) 1f else DISABLED_ALPHA
        updateSound()
        updateSave()
    }

    private fun isNormalSpeed() = kotlin.math.abs(speed - 1f) < 0.001f

    private fun updateSound() {
        player?.volume = if (muted || !isNormalSpeed()) 0f else 1f
    }

    /** 导出帧: the frame under the playhead, as shot, saved as a new JPEG; the editor stays open. */
    private fun onExportFrame() {
        if (exportingFrame || !loaded) return
        exportingFrame = true
        player?.pause()
        val positionMs = player?.currentPosition ?: 0L
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(this@VideoEditorActivity, sourceUri)
                    val frame = retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: error("No frame at $positionMs ms")
                    try {
                        FrameExporter.save(contentResolver, frame)
                    } finally {
                        frame.recycle()
                    }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Frame export failed", e)
                    false
                } finally {
                    retriever.release()
                }
            }
            exportingFrame = false
            Toast.makeText(
                this@VideoEditorActivity,
                if (ok) R.string.media_editor_frame_exported else R.string.media_editor_frame_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun colourMatrix(): FloatArray? = MediaColorGrade.matrix(filterTab.filter, adjustTab.params)

    /** Live 调整 / 滤镜 preview: a colour filter on the player's texture layer. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun applyColour() {
        val matrix = colourMatrix()
        (playerView.videoSurfaceView as? TextureView)?.setLayerPaint(
            matrix?.let { Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(it)) } },
        )
        cropTab.colorMatrix = matrix
        updateSave()
    }

    private fun editState(): MediaEditState {
        val crop = cropTab.currentCrop()
        return MediaEditState(
            trimStart = timeline.startFraction,
            trimEnd = timeline.endFraction,
            muted = muted,
            speed = speed,
            rotation = cropTab.rotation,
            straighten = cropTab.straighten,
            crop = crop?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) },
            filter = filterTab.filter,
            adjust = adjustTab.params,
        )
    }

    /** 保存副本 only once there is something to save (Google Photos). */
    private fun updateSave() {
        if (!::shell.isInitialized) return
        shell.save.isEnabled = loaded && !exporting && editState().isEdited
    }

    private fun onTabSelected(index: Int) {
        // Round 17: 【视频】 uses the timeline and the round ▷; other tabs the playback bar.
        shell.playbar.showTimelineMode(index == TAB_VIDEO)
        if (index == TAB_CROP) {
            player?.pause()
            showCropFrame()
        } else {
            cropTab.hide()
            previewArea.isVisible = true
            layoutPreview()
        }
        updateSave()
    }

    /** 裁剪: the frame at the playhead in the crop view. */
    private fun showCropFrame() {
        val positionMs = player?.currentPosition ?: 0L
        lifecycleScope.launch {
            val frame = withContext(Dispatchers.IO) { frameAt(positionMs) } ?: return@launch
            if (tabs.selected != TAB_CROP) return@launch
            previewArea.isVisible = false
            cropTab.setSourceFrame(frame)
            cropTab.show()
            updateSave()
        }
    }

    /** Size, shift and turn the player so the canvas shows the 裁剪 result. */
    private fun layoutPreview() {
        val areaW = previewArea.width
        val areaH = previewArea.height
        if (areaW <= 0 || areaH <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val crop = cropTab.currentCrop()
        val p = MediaEditGeometry.previewPlacement(
            videoWidth, videoHeight, cropTab.rotation,
            crop?.left ?: 0f, crop?.top ?: 0f, crop?.right ?: 1f, crop?.bottom ?: 1f,
            areaW, areaH,
            straighten = cropTab.straighten,
        )
        cropContainer.layoutParams = FrameLayout.LayoutParams(
            p.containerWidth.roundToInt(), p.containerHeight.roundToInt(),
        ).apply {
            leftMargin = p.containerLeft.roundToInt()
            topMargin = p.containerTop.roundToInt()
        }
        playerView.layoutParams = FrameLayout.LayoutParams(
            p.viewWidth.roundToInt(), p.viewHeight.roundToInt(),
        ).apply {
            leftMargin = p.viewLeft.roundToInt()
            topMargin = p.viewTop.roundToInt()
        }
        playerView.rotation = p.angle
    }

    private fun onExport() {
        if (exporting || durationMs <= 0 || !editState().isEdited) return
        exporting = true
        player?.pause()
        val (startMs, endMs) = trimRangeMs()
        val request = VideoExporter.Request(
            source = sourceUri,
            startUs = startMs * 1000L,
            endUs = endMs * 1000L,
            mute = muted,
            displayCrop = cropTab.currentCrop(),
            userRotation = cropTab.rotation,
            straighten = cropTab.straighten,
            colorMatrix = colourMatrix(),
            speed = speed,
        )
        updateSave()
        shell.loading.show()
        Toast.makeText(this, R.string.video_editor_exporting, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.Default) {
                val temp = File(cacheDir, "video-export-${System.currentTimeMillis()}.mp4")
                try {
                    VideoExporter.export(this@VideoEditorActivity, request, temp)
                    writeToMediaStore(temp)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Video export failed", e)
                    false
                } finally {
                    temp.delete()
                }
            }
            exporting = false
            shell.loading.hide()
            updateSave()
            Toast.makeText(
                this@VideoEditorActivity,
                if (ok) R.string.video_editor_exported else R.string.video_editor_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) {
                setResult(Activity.RESULT_OK)
                finish()
            }
        }
    }

    /** A new MP4 in Movies/Glimpse; a failed write leaves no pending row behind. */
    private suspend fun writeToMediaStore(file: File): Uri {
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Glimpse_VID_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Glimpse")
        }
        return PendingMediaStoreWrite.insert(contentResolver, collection, values) { out ->
            file.inputStream().use { it.copyTo(out) }
        }
    }

    companion object {
        private const val TAG = "VideoEditorActivity"
        const val EXTRA_MEDIA_URI = "media_uri"
        private const val TAB_VIDEO = 0
        private const val TAB_CROP = 1
        private const val THUMBNAILS = 10
        private const val DISABLED_ALPHA = 0.38f

        /** Long side of the still shown in the 裁剪 tab. */
        private const val CROP_FRAME_MAX = 1280

        fun createIntent(context: Context, uri: Uri) =
            Intent(context, VideoEditorActivity::class.java).apply { data = uri }
    }
}
