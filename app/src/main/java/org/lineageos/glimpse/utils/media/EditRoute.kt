/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.lineageos.glimpse.models.MediaType

/** Which editor the viewer's 编辑 button opens (round 15 ④). */
enum class EditRoute {
    IMAGE_EDITOR,
    GIF_EDITOR,
    VIDEO_EDITOR,

    /** "Edit with another app" chooser. */
    EXTERNAL;

    companion object {
        fun forMedia(mediaType: MediaType, mimeType: String?): EditRoute = when (mediaType) {
            MediaType.IMAGE -> if (mimeType.equals("image/gif", ignoreCase = true)) GIF_EDITOR else IMAGE_EDITOR
            MediaType.VIDEO -> VIDEO_EDITOR
            else -> EXTERNAL
        }
    }
}
