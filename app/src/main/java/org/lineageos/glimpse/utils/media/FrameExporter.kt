/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

/**
 * Round 17: 导出帧 of the video and GIF editors, like Google Photos' "Export
 * frame": the frame under the playhead, as shot (no 裁剪 / 调整 / 滤镜), saved
 * as a new JPEG in Pictures/Glimpse. The original and the editor are left
 * alone. Transparent GIF pixels become white.
 */
object FrameExporter {
    /** Writes [frame]; a failed or cancelled write leaves no pending row behind. */
    suspend fun save(resolver: ContentResolver, frame: Bitmap): Uri {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(System.currentTimeMillis()))
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse")
        }
        val opaque = if (frame.hasAlpha()) flatten(frame) else frame
        try {
            return PendingMediaStoreWrite.insert(resolver, collection, values) { out ->
                check(opaque.compress(Bitmap.CompressFormat.JPEG, 95, out)) { "Could not encode the frame" }
            }
        } finally {
            if (opaque !== frame) opaque.recycle()
        }
    }

    fun fileName(timeMs: Long): String = "Glimpse_FRAME_$timeMs.jpg"

    private fun flatten(frame: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(frame, 0f, 0f, null)
        }
        return out
    }
}
