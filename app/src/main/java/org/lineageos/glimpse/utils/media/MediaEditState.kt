/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

/** Round 16: what the video / GIF editor would change; 保存副本 needs an edit. */
data class MediaEditState(
    val trimStart: Float = 0f,
    val trimEnd: Float = 1f,
    val muted: Boolean = false,
    val rotation: Int = 0,
    val straighten: Float = 0f,
    val crop: FloatArray? = null,
    val speed: Float = 1f,
    val filter: ImageFilter = ImageFilter.NONE,
    val adjust: AdjustParameters = AdjustParameters(),
) {
    /** Stub: round 16 test commit. */
    val isEdited: Boolean get() = true
}
