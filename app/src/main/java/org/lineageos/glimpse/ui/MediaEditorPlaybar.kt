/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import org.lineageos.glimpse.R
import java.util.Locale

/**
 * Round 16: the ▷ 0:00 ──●── 1:21 playback bar of the video / GIF editor,
 * shown under the canvas on every tab as in Google Photos. Times are those
 * of the result: 0:00 is the 剪辑 start and the length is the kept part.
 *
 * Round 17: on 【视频】/【动图】 the bar is hidden ([showTimelineMode]); the
 * timeline is the progress bar, [centrePlay] is the round ▷ over the canvas
 * and [timeLabel] reads "00:00 / 00:05" under the timeline. Both follow the
 * same position, length and playing state as the bar.
 */
class MediaEditorPlaybar(
    private val root: View,
    private val centrePlay: ImageView? = null,
) {
    private val play: MaterialButton = root.findViewById(R.id.mediaEditorPlay)
    private val position: TextView = root.findViewById(R.id.mediaEditorPosition)
    private val seek: SeekBar = root.findViewById(R.id.mediaEditorSeek)
    private val duration: TextView = root.findViewById(R.id.mediaEditorDuration)

    var onTogglePlay: () -> Unit = {}

    /** "00:00 / 00:05" under the 【视频】/【动图】 timeline. */
    var timeLabel: TextView? = null
        set(value) {
            field = value
            updateTimeLabel()
        }

    private var lengthMs = 0L

    /** The label stays empty until the editor knows the length (decoded / loaded). */
    private var lengthKnown = false
    private var positionMs = 0L

    /** A drag on the seek bar, in ms from the start of the kept part. */
    var onSeek: (Long) -> Unit = {}

    /** True while the user drags the seek bar (playback should not move it). */
    var isSeeking = false
        private set

    init {
        play.setOnClickListener { onTogglePlay() }
        centrePlay?.setOnClickListener { onTogglePlay() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                position.text = formatTime(progress.toLong())
                if (fromUser) onSeek(progress.toLong())
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                isSeeking = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                isSeeking = false
                onSeek(bar.progress.toLong())
            }
        })
    }

    fun setLength(lengthMs: Long) {
        val max = lengthMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        if (seek.max != max) seek.max = max
        duration.text = formatTime(lengthMs)
        this.lengthMs = lengthMs.coerceAtLeast(0L)
        lengthKnown = true
        updateTimeLabel()
    }

    fun setPosition(positionMs: Long) {
        this.positionMs = positionMs.coerceAtLeast(0L)
        updateTimeLabel()
        if (isSeeking) return
        seek.progress = positionMs.coerceIn(0L, seek.max.toLong()).toInt()
        position.text = formatTime(positionMs.coerceAtLeast(0L))
    }

    /** 【视频】/【动图】: no bar, the round ▷ on the canvas; other tabs: the bar. */
    fun showTimelineMode(timeline: Boolean) {
        root.visibility = if (timeline) View.GONE else View.VISIBLE
        centrePlay?.visibility = if (timeline) View.VISIBLE else View.GONE
    }

    private fun updateTimeLabel() {
        if (!lengthKnown) return
        timeLabel?.text = "${formatClock(positionMs.coerceAtMost(lengthMs))} / ${formatClock(lengthMs)}"
    }

    fun setPlaying(playing: Boolean) {
        play.setIconResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        val description = play.context.getString(
            if (playing) R.string.media_editor_pause else R.string.media_editor_play,
        )
        play.contentDescription = description
        centrePlay?.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        centrePlay?.contentDescription = description
    }

    companion object {
        /** 00:05, 01:21, 1:02:03 — Google Photos' "00:00 / 00:05", same rounding as [formatTime]. */
        fun formatClock(ms: Long): String {
            val total = (ms.coerceAtLeast(0L) + 500L) / 1000L
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) {
                String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
            } else {
                String.format(Locale.ROOT, "%02d:%02d", m, s)
            }
        }

        /**
         * 0:05, 1:21, 1:02:03 — nearest whole second, so a 2.97 s clip (the
         * container's last frame ends early) reads 0:03.
         */
        fun formatTime(ms: Long): String {
            val total = (ms.coerceAtLeast(0L) + 500L) / 1000L
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) {
                String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
            } else {
                String.format(Locale.ROOT, "%d:%02d", m, s)
            }
        }
    }
}
