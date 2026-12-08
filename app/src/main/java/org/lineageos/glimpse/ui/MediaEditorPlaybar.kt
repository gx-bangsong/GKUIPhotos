/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View

/** Round 16: the ▷ 0:00 ──●── 1:21 playback bar of the video / GIF editor (stub). */
class MediaEditorPlaybar(root: View) {
    var onTogglePlay: () -> Unit = {}
    var onSeek: (Long) -> Unit = {}

    fun setLength(lengthMs: Long) {}
    fun setPosition(positionMs: Long) {}
    fun setPlaying(playing: Boolean) {}

    companion object {
        fun formatTime(ms: Long): String = ""
    }
}
