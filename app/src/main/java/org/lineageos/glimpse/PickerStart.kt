/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.os.Bundle
import android.provider.MediaStore
import org.lineageos.glimpse.fragments.AlbumFragment
import org.lineageos.glimpse.models.AlbumType
import org.lineageos.glimpse.models.MediaType
import org.lineageos.glimpse.utils.MimeUtils

/**
 * Round 18: the picker (导入私密相册, and other apps' 选图 / wallpaper) opens on all
 * photos instead of the album list. Its own title bar carries the 相册 button,
 * so the all-photos page hides its toolbar.
 */
object PickerStart {
    /** The (media type, exact MIME type) a GET_CONTENT / PICK `type` asks for. */
    fun filter(type: String?): Pair<MediaType?, String?> {
        val mimeType = type?.let {
            when (it) {
                MediaStore.Images.Media.CONTENT_TYPE -> MimeUtils.MIME_TYPE_IMAGE_ANY
                MediaStore.Video.Media.CONTENT_TYPE -> MimeUtils.MIME_TYPE_VIDEO_ANY
                MimeUtils.MIME_TYPE_ANY -> null
                else -> it.takeIf { t -> t.startsWith("image/") || t.startsWith("video/") }
            }
        }
        return mimeType?.let { MimeUtils.mimeTypeToMediaType(it) } to
            mimeType?.takeUnless { it.endsWith("/*") }
    }

    /** Arguments of the picker's first page: every photo of the requested type. */
    fun arguments(type: String?): Bundle {
        val (mediaType, mimeType) = filter(type)
        return AlbumFragment.createBundle(
            albumType = AlbumType.REELS,
            fileType = mediaType,
            mimeType = mimeType,
            hideToolbar = true,
        )
    }
}
