/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.view.View
import android.widget.PopupMenu
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.lineageos.glimpse.models.MediaType
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 15 ④: the viewer's 编辑 button opens Glimpse's own video editor for
 * videos; the old "edit with another app" chooser moves to the overflow menu.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditRouteTest {

    @Test
    fun videosOpenTheVideoEditor() {
        assertEquals(EditRoute.VIDEO_EDITOR, EditRoute.forMedia(MediaType.VIDEO, "video/mp4"))
        assertEquals(EditRoute.VIDEO_EDITOR, EditRoute.forMedia(MediaType.VIDEO, null))
    }

    @Test
    fun imagesKeepTheirEditors() {
        assertEquals(EditRoute.GIF_EDITOR, EditRoute.forMedia(MediaType.IMAGE, "image/GIF"))
        assertEquals(EditRoute.IMAGE_EDITOR, EditRoute.forMedia(MediaType.IMAGE, "image/jpeg"))
        assertEquals(EditRoute.EXTERNAL, EditRoute.forMedia(MediaType.ALBUM, null))
    }

    @Test
    fun theViewerOverflowOffersEditWithAnotherApp() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Glimpse_MediaViewer)
        val menu = PopupMenu(context, View(context)).apply { inflate(R.menu.activity_view_toolbar) }.menu
        val id = context.resources.getIdentifier("editWithOtherApp", "id", context.packageName)
        assertTrue("menu id editWithOtherApp missing", id != 0)
        val item = menu.findItem(id)
        assertNotNull("overflow item missing", item)
        assertEquals(context.getString(R.string.file_action_edit_with_other_app), item.title.toString())
    }
}
