/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.privacy

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import org.lineageos.glimpse.ViewActivity

/**
 * Opening private-area files in the normal viewer (ADR 0002).
 *
 * The private screen starts [ViewActivity] with ACTION_VIEW over [PrivateMediaProvider]
 * Uris plus [EXTRA_SOURCE]. The viewer then hides every action that could leak or
 * modify the file (share, edit, favourite, use as, info) and offers only the
 * source's own actions, which it hands back as a [Result]; the private screen
 * performs them with its existing repository code.
 */
object PrivateViewer {
    const val EXTRA_SOURCE = "org.lineageos.glimpse.private_viewer.source"
    private const val EXTRA_ACTION = "org.lineageos.glimpse.private_viewer.action"

    enum class Source { LOCKED_ALBUM, ID_FOLDER }

    enum class Action {
        /** Locked album: move back to the public gallery. */
        MOVE_OUT,

        /** ID folder: pick a new photo for this slot. */
        REPLACE,

        /** Delete the file permanently (both sources). */
        DELETE,
    }

    data class Request(val source: Source, val uris: List<Uri>, val startIndex: Int)

    data class Result(val action: Action, val uri: Uri)

    fun sourceOf(intent: Intent?): Source? =
        intent?.getStringExtra(EXTRA_SOURCE)?.let { name -> Source.entries.firstOrNull { it.name == name } }

    fun actionsFor(source: Source): List<Action> = when (source) {
        Source.LOCKED_ALBUM -> listOf(Action.MOVE_OUT, Action.DELETE)
        Source.ID_FOLDER -> listOf(Action.REPLACE, Action.DELETE)
    }

    fun intent(context: Context, request: Request): Intent {
        require(request.uris.isNotEmpty()) { "Nothing to view" }
        val start = request.uris[request.startIndex.coerceIn(request.uris.indices)]
        // Every item goes in the clip (the viewer's swipe order); data marks the
        // page to open first. The MIME type is resolved per Uri by the provider.
        val clip = ClipData(
            ClipDescription(null, arrayOf(ClipDescription.MIMETYPE_UNKNOWN)),
            ClipData.Item(request.uris.first()),
        ).apply { request.uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        return Intent(Intent.ACTION_VIEW, start, context, ViewActivity::class.java)
            .putExtra(EXTRA_SOURCE, request.source.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .also { it.clipData = clip }
    }

    fun resultIntent(result: Result): Intent =
        Intent().setData(result.uri).putExtra(EXTRA_ACTION, result.action.name)

    fun parseResult(resultCode: Int, data: Intent?): Result? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val uri = data.data ?: return null
        val action = data.getStringExtra(EXTRA_ACTION)
            ?.let { name -> Action.entries.firstOrNull { it.name == name } } ?: return null
        return Result(action, uri)
    }

    class Contract : ActivityResultContract<Request, Result?>() {
        override fun createIntent(context: Context, input: Request) = intent(context, input)
        override fun parseResult(resultCode: Int, intent: Intent?) = PrivateViewer.parseResult(resultCode, intent)
    }
}
