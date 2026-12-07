/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.net.Uri
import com.bumptech.glide.load.Key
import com.bumptech.glide.signature.ObjectKey
import java.util.concurrent.ConcurrentHashMap
import org.lineageos.glimpse.models.Media

/**
 * In-process record of media files this app overwrote in place.
 *
 * Overwriting keeps the content Uri, so Glide (keyed by Uri) would keep serving the
 * cached pre-edit bitmap. The editor calls [markOverwritten]; [glideSignature]
 * includes the per-Uri generation, and screens compare [version] on resume to know
 * that already-bound items must be re-bound.
 */
object MediaEdits {
    private val generations = ConcurrentHashMap<Uri, Int>()

    @Volatile
    var version: Int = 0
        private set

    fun markOverwritten(uri: Uri) {
        generations.merge(uri, 1, Int::plus)
        version++
    }

    fun generation(uri: Uri): Int = generations[uri] ?: 0
}

/**
 * Glide cache key that changes whenever the file behind [Media.uri] changes:
 * MediaStore metadata after a rescan, plus the in-process overwrite generation
 * for the moment before the rescan lands.
 */
fun Media.glideSignature(): Key = ObjectKey(
    listOf(
        mimeType,
        dateModified.time,
        sizeBytes,
        orientation,
        MediaEdits.generation(uri),
    ).joinToString("|")
)
