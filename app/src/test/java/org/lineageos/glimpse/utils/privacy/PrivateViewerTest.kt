/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.privacy

import android.app.Activity
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.ViewActivity
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Ticket 06: the private screens and the viewer agree on what is shown and allowed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrivateViewerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val uris = (1..3).map { Uri.parse("content://org.lineageos.glimpse.private_media/locked_vault/id$it.dat") }

    @Test fun eachSourceOffersOnlyItsOwnActions() {
        assertEquals(
            listOf(PrivateViewer.Action.MOVE_OUT, PrivateViewer.Action.DELETE),
            PrivateViewer.actionsFor(PrivateViewer.Source.LOCKED_ALBUM),
        )
        assertEquals(
            listOf(PrivateViewer.Action.REPLACE, PrivateViewer.Action.DELETE),
            PrivateViewer.actionsFor(PrivateViewer.Source.ID_FOLDER),
        )
    }

    @Test fun intentOpensTheViewerAtTheTappedItemWithEveryItemSwipeable() {
        val intent = PrivateViewer.intent(
            context, PrivateViewer.Request(PrivateViewer.Source.LOCKED_ALBUM, uris, startIndex = 1),
        )
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(ViewActivity::class.java.name, intent.component?.className)
        assertEquals(uris[1], intent.data)
        assertEquals(uris, (0 until intent.clipData!!.itemCount).map { intent.clipData!!.getItemAt(it).uri })
        assertEquals(PrivateViewer.Source.LOCKED_ALBUM, PrivateViewer.sourceOf(intent))
    }

    @Test fun galleryIntentsAreNotPrivate() {
        assertNull(PrivateViewer.sourceOf(Intent(Intent.ACTION_VIEW, uris[0])))
    }

    @Test fun resultRoundTripsAndCancelIsIgnored() {
        val result = PrivateViewer.Result(PrivateViewer.Action.DELETE, uris[2])
        assertEquals(result, PrivateViewer.parseResult(Activity.RESULT_OK, PrivateViewer.resultIntent(result)))
        assertNull(PrivateViewer.parseResult(Activity.RESULT_CANCELED, PrivateViewer.resultIntent(result)))
    }

    @Test fun vaultIdIsReadBackFromTheProviderUri() {
        assertEquals("id2", PrivateMediaProvider.vaultIdOf(uris[1]))
        assertNull(PrivateMediaProvider.vaultIdOf(Uri.parse("content://x/id_licenses/id_card_front.jpg")))
    }
}
