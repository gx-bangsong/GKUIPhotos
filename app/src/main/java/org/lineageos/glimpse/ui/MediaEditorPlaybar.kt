/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import org.lineageos.glimpse.R
import java.util.Locale

/**
 * Round 16: the ▷ 0:00 ──●── 1:21 playback bar of the video / GIF editor,
 * shown under the canvas on every tab as in Google Photos. Times are those
 * of the result: 0:00 is the 剪辑 start and the length is the kept part.
 */
class MediaEditorPlaybar(root: View) {
    private val play: MaterialButton = root.findViewById(R.id.mediaEditorPlay)
    private val position: TextView = root.findViewById(R.id.mediaEditorPosition)
    private val seek: SeekBar = root.findViewById(R.id.mediaEditorSeek)
    private val duration: TextView = root.findViewById(R.id.mediaEditorDuration)

    var onTogglePlay: () -> Unit = {}

    /** A drag on the seek bar, in ms from the start of the kept part. */
    var onSeek: (Long) -> Unit = {}

    /** True while the user drags the seek bar (playback should not move it). */
    var isSeeking = false
        private set

    init {
        play.setOnClickListener { onTogglePlay() }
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
    }

    fun setPosition(positionMs: Long) {
        if (isSeeking) return
        seek.progress = positionMs.coerceIn(0L, seek.max.toLong()).toInt()
        position.text = formatTime(positionMs.coerceAtLeast(0L))
    }

    fun setPlaying(playing: Boolean) {
        play.setIconResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        play.contentDescription = play.context.getString(
            if (playing) R.string.media_editor_pause else R.string.media_editor_play,
        )
    }

    companion object {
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
