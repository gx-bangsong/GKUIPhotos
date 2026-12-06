/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.net.Uri
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.models.Media
import org.lineageos.glimpse.models.MediaType
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ticket 01: the Glide key must change when the file behind an unchanged Uri changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaSignatureTest {
    private fun media(id: Long, modified: Long = 1_000L, size: Long = 10L) = Media(
        uri = Uri.parse("content://media/external/images/media/$id"),
        mediaType = MediaType.IMAGE,
        mimeType = "image/jpeg",
        albumUri = Uri.parse("content://media/external/images/media"),
        albumName = "Camera",
        displayName = "IMG_$id.jpg",
        isFavorite = false,
        isTrashed = false,
        dateAdded = Date(1_000L),
        dateModified = Date(modified),
        width = 4,
        height = 3,
        orientation = 0,
        sizeBytes = size,
    )

    @Test fun sameFileStateGivesSameKey() {
        assertEquals(media(1).glideSignature(), media(1).glideSignature())
    }

    @Test fun overwriteChangesKeyOfThatUriOnly() {
        val edited = media(2)
        val other = media(3)
        val editedBefore = edited.glideSignature()
        val otherBefore = other.glideSignature()
        val versionBefore = MediaEdits.version

        MediaEdits.markOverwritten(edited.uri)

        assertNotEquals(editedBefore, edited.glideSignature())
        assertEquals(otherBefore, other.glideSignature())
        assertNotEquals(versionBefore, MediaEdits.version)
    }

    @Test fun mediaStoreRescanChangesKey() {
        assertNotEquals(media(4).glideSignature(), media(4, modified = 2_000L).glideSignature())
        assertNotEquals(media(4).glideSignature(), media(4, size = 11L).glideSignature())
    }
}
