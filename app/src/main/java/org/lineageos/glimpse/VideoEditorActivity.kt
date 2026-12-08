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
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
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
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ui.MediaEditorCropTab
import org.lineageos.glimpse.ui.MediaEditorShell
import org.lineageos.glimpse.ui.MediaEditorTabs
import org.lineageos.glimpse.ui.views.TrimTimelineView
import org.lineageos.glimpse.utils.media.MediaEditGeometry
import org.lineageos.glimpse.utils.media.MediaFrameTransform
import org.lineageos.glimpse.utils.media.PendingMediaStoreWrite
import org.lineageos.glimpse.utils.media.VideoExporter
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Round 15 ④: video editor in the style of Google Photos, on the shared
 * video / GIF editor shell ([MediaEditorShell], ADR 0003):
 *  - 【视频】 thumbnail timeline with 剪辑 handles, play / pause and 静音;
 *  - 【裁剪】 ratio presets (自由 / 原始 / 1:1 / 4:3 / 16:9 / 9:16) and rotate 90°.
 * 保存 always writes a new MP4 copy ([VideoExporter]); the original is kept.
 */
class VideoEditorActivity : AppCompatActivity(R.layout.activity_media_editor) {

    private lateinit var shell: MediaEditorShell
    private lateinit var tabs: MediaEditorTabs
    private lateinit var cropTab: MediaEditorCropTab
    private var player: ExoPlayer? = null

    private lateinit var previewArea: FrameLayout
    private val cropContainer by lazy { findViewById<FrameLayout>(R.id.videoCropContainer) }
    private val playerView by lazy { findViewById<PlayerView>(R.id.videoPlayerView) }
    private val timeline by lazy { findViewById<TrimTimelineView>(R.id.videoTrimTimeline) }
    private val playButton by lazy { findViewById<MaterialButton>(R.id.videoPlayButton) }
    private val muteButton by lazy { findViewById<MaterialButton>(R.id.videoMuteButton) }
    private val trimLabel by lazy { findViewById<TextView>(R.id.videoTrimLabel) }
    private val rotateButton by lazy { findViewById<View>(R.id.rotateButton) }

    private lateinit var sourceUri: Uri
    private var durationMs = 0L

    /** Upright (source-rotation applied) video size. */
    private var videoWidth = 0
    private var videoHeight = 0
    private var rotation = 0
    private var muted = false
    private var exporting = false

    private val handler = Handler(Looper.getMainLooper())

    /** Keeps playback inside the 剪辑 range and moves the playhead. */
    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (durationMs > 0) {
                val (startMs, endMs) = trimRangeMs()
                val position = p.currentPosition
                if (p.isPlaying && position >= endMs) p.seekTo(startMs)
                timeline.playheadFraction = position / durationMs.toFloat()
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
            listOf(getString(R.string.video_editor_tab_video), getString(R.string.media_editor_tab_crop)),
            pages,
        ) { onTabSelected(it) }
        cropTab = MediaEditorCropTab(shell.crop, findViewById(R.id.mediaEditorRatioChips))

        shell.cancel.setOnClickListener { finish() }
        shell.save.setOnClickListener { onExport() }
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
            override fun onIsPlayingChanged(isPlaying: Boolean) = updatePlayButton(isPlaying)
        })
        exo.setMediaItem(MediaItem.fromUri(uri))
        exo.prepare()

        playButton.setOnClickListener { togglePlay() }
        muteButton.setOnClickListener { setMuted(!muted) }
        rotateButton.setOnClickListener { rotate() }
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
        }
        timeline.onSeek = { fraction ->
            player?.seekTo((fraction * durationMs).roundToLong())
        }

        shell.loading.show()
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { loadMetadata(uri) }.getOrNull() }
            shell.loading.hide()
            if (loaded == null || durationMs <= 0) {
                Toast.makeText(this@VideoEditorActivity, R.string.video_editor_load_failed, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            timeline.minGapFraction = (500f / durationMs).coerceAtMost(1f)
            timeline.setThumbnails(loaded)
            updateTrimLabel()
            layoutPreview()
            shell.save.isEnabled = true
            exo.playWhenReady = true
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

    private fun frameAt(positionMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, sourceUri)
            retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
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
        trimLabel.text = getString(
            R.string.video_editor_trim_range,
            DateUtils.formatElapsedTime(startMs / 1000),
            DateUtils.formatElapsedTime(endMs / 1000),
        )
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            val (startMs, endMs) = trimRangeMs()
            if (p.currentPosition !in startMs until endMs) p.seekTo(startMs)
            p.play()
        }
    }

    private fun updatePlayButton(isPlaying: Boolean) {
        playButton.setIconResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        playButton.contentDescription =
            getString(if (isPlaying) R.string.media_editor_pause else R.string.media_editor_play)
    }

    private fun setMuted(mute: Boolean) {
        muted = mute
        player?.volume = if (mute) 0f else 1f
        muteButton.isSelected = mute
        muteButton.setIconResource(if (mute) R.drawable.ic_volume_off else R.drawable.ic_volume_up)
        muteButton.contentDescription =
            getString(if (mute) R.string.video_editor_unmute else R.string.video_editor_mute)
    }

    private fun onTabSelected(index: Int) {
        if (index == TAB_CROP) {
            player?.pause()
            showCropFrame()
        } else {
            cropTab.hide()
            previewArea.isVisible = true
            layoutPreview()
        }
    }

    /** 裁剪: the frame at the playhead, turned by the current rotation. */
    private fun showCropFrame() {
        val positionMs = player?.currentPosition ?: 0L
        val rotationNow = rotation
        lifecycleScope.launch {
            val frame = withContext(Dispatchers.IO) {
                frameAt(positionMs)?.let { MediaFrameTransform.rotateAndCrop(it, rotationNow, null) }
            } ?: return@launch
            if (tabs.selected != TAB_CROP || rotationNow != rotation) return@launch
            previewArea.isVisible = false
            cropTab.show(frame, rotationNow)
        }
    }

    private fun rotate() {
        rotation = (rotation + 90) % 360
        cropTab.onRotated()
        if (tabs.selected == TAB_CROP) showCropFrame() else layoutPreview()
    }

    /** Size, shift and turn the player so the canvas shows the 裁剪 result. */
    private fun layoutPreview() {
        val areaW = previewArea.width
        val areaH = previewArea.height
        if (areaW <= 0 || areaH <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val crop = cropTab.currentCrop()
        val p = MediaEditGeometry.previewPlacement(
            videoWidth, videoHeight, rotation,
            crop?.left ?: 0f, crop?.top ?: 0f, crop?.right ?: 1f, crop?.bottom ?: 1f,
            areaW, areaH,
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
        playerView.rotation = p.rotation.toFloat()
    }

    private fun onExport() {
        if (exporting || durationMs <= 0) return
        exporting = true
        player?.pause()
        val (startMs, endMs) = trimRangeMs()
        val request = VideoExporter.Request(
            source = sourceUri,
            startUs = startMs * 1000L,
            endUs = endMs * 1000L,
            mute = muted,
            displayCrop = cropTab.currentCrop(),
            userRotation = rotation,
        )
        shell.save.isEnabled = false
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
            shell.save.isEnabled = true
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
        private const val TAB_CROP = 1
        private const val THUMBNAILS = 10

        fun createIntent(context: Context, uri: Uri) =
            Intent(context, VideoEditorActivity::class.java).apply { data = uri }
    }
}
