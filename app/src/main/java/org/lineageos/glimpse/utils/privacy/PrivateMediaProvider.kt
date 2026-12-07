/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.privacy

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves locked-album and ID-folder files to this app's own [org.lineageos.glimpse.ViewActivity]
 * (ADR 0002). Not exported and never granted to other apps; files are only
 * readable while the privacy session is unlocked.
 *
 * Vault files are stored as `<id>.dat`, so the MIME type and display name come
 * from the vault index instead of the file name.
 */
class PrivateMediaProvider : FileProvider() {

    override fun getType(uri: Uri): String? =
        vaultItem(uri)?.mimeType ?: super.getType(uri)

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val item = vaultItem(uri) ?: return super.query(uri, projection, selection, selectionArgs, sortOrder)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val values = columns.map { column ->
            when (column) {
                OpenableColumns.DISPLAY_NAME -> item.displayName
                OpenableColumns.SIZE -> item.file.length()
                else -> null
            }
        }
        return MatrixCursor(columns, 1).apply { addRow(values) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("Private media is read-only")
        if (!PrivacyLockManager.isSessionUnlocked()) throw FileNotFoundException("Privacy session is locked")
        return super.openFile(uri, mode)
    }

    private fun vaultItem(uri: Uri): VaultItem? {
        val segments = uri.pathSegments
        if (segments.size != 2 || segments[0] != VAULT_ROOT) return null
        val id = segments[1].removeSuffix(".dat")
        val context = context ?: return null
        return LockedVaultRepository.getVaultItems(context).firstOrNull { it.id == id }
    }

    companion object {
        private const val VAULT_ROOT = "locked_vault"

        fun authority(context: Context) = "${context.packageName}.private_media"

        fun uriFor(context: Context, file: File): Uri = FileProvider.getUriForFile(context, authority(context), file)

        /** Vault item id encoded in a [uriFor] Uri, or null for other files. */
        fun vaultIdOf(uri: Uri): String? = uri.pathSegments
            .takeIf { it.size == 2 && it[0] == VAULT_ROOT }
            ?.get(1)?.removeSuffix(".dat")
    }
}
