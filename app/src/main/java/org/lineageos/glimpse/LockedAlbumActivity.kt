/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ext.createDeleteRequest
import org.lineageos.glimpse.ext.px
import org.lineageos.glimpse.ui.recyclerview.DisplayAwareGridLayoutManager
import org.lineageos.glimpse.ui.dialogs.PrivacyPinDialog
import org.lineageos.glimpse.utils.privacy.LockedVaultRepository
import org.lineageos.glimpse.utils.privacy.PrivacyLockManager
import org.lineageos.glimpse.utils.privacy.PrivateMediaProvider
import org.lineageos.glimpse.utils.privacy.PrivateViewer
import org.lineageos.glimpse.utils.privacy.VaultItem

/**
 * Locked Album (私密相册).
 * Safely displays, imports, unlocks, or permanently deletes private photos and videos
 * isolated within the app's internal sandbox.
 */
class LockedAlbumActivity : AppCompatActivity(R.layout.activity_locked_album) {

    private val toolbar by lazy { findViewById<MaterialToolbar>(R.id.toolbar) }
    private val recyclerView by lazy { findViewById<RecyclerView>(R.id.recyclerView) }
    private val emptyLayout by lazy { findViewById<View>(R.id.emptyLayout) }
    private val emptyAddButton by lazy { findViewById<Button>(R.id.emptyAddButton) }
    private val fabAdd by lazy { findViewById<ExtendedFloatingActionButton>(R.id.fabAdd) }

    /** Back clears the selection first, like the gallery grid. */
    private val clearSelectionOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = clearSelection()
    }

    private var vaultItems = listOf<VaultItem>()
    private val selectedItems = mutableSetOf<String>()
    private var isLaunchingSystemFlow = false
    private var pendingConsentStaged: List<Pair<VaultItem, Uri>>? = null

    private val deleteRequestLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            isLaunchingSystemFlow = false
            val staged = pendingConsentStaged
            pendingConsentStaged = null

            if (result.resultCode == Activity.RESULT_OK) {
                val count = staged?.size ?: 0
                if (count > 0) {
                    Toast.makeText(
                        this,
                        getString(R.string.privacy_locked_import_success, count),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                loadVault()
            } else {
                // User denied or dismissed consent dialog: ROLLBACK
                staged?.let { items ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        LockedVaultRepository.deleteItems(this@LockedAlbumActivity, items.map { it.first })
                        withContext(Dispatchers.Main) {
                            loadVault()
                        }
                    }
                }
                Toast.makeText(
                    this,
                    R.string.privacy_locked_move_canceled,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    private val pickMediaLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            isLaunchingSystemFlow = false
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val data = result.data!!
                val uris = mutableListOf<Uri>()
                data.clipData?.let { clipData ->
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i).uri?.let { uris.add(it) }
                    }
                } ?: data.data?.let { uris.add(it) }

                if (uris.isNotEmpty()) {
                    importUris(uris)
                }
            }
        }

    private val privateViewerLauncher =
        registerForActivityResult(PrivateViewer.Contract()) { onPrivateViewerResult(it) }

    private val adapter by lazy { VaultAdapter() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        toolbar.setNavigationOnClickListener {
            if (selectedItems.isNotEmpty()) clearSelection() else finish()
        }
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.moveOut -> { unlockSelected(); true }
                R.id.deletePermanently -> { confirmDeleteSelected(); true }
                else -> false
            }
        }
        onBackPressedDispatcher.addCallback(this, clearSelectionOnBack)

        // Same column algorithm and cell layout as the gallery album grid.
        recyclerView.layoutManager = DisplayAwareGridLayoutManager(this, GRID_TARGET_SPAN, GRID_PADDING.px)
        recyclerView.adapter = adapter
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy > 0) fabAdd.shrink() else if (dy < 0) fabAdd.extend()
            }
        })

        fabAdd.setOnClickListener { launchPickMedia() }
        emptyAddButton.setOnClickListener { launchPickMedia() }

        ViewCompat.setOnApplyWindowInsetsListener(recyclerView) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            // Room for the extended FAB above the navigation bar.
            v.updatePadding(bottom = navBars.bottom + 88.px)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(fabAdd) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            (v.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin = navBars.bottom + 16.px
            v.requestLayout()
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        if (!PrivacyLockManager.isSessionUnlocked()) {
            PrivacyPinDialog(this, onCancel = { finish() }) {
                loadVault()
            }.show(forcePrompt = true)
        } else {
            loadVault()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isLaunchingSystemFlow) {
            PrivacyLockManager.lockSession()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        PrivacyLockManager.lockSession()
    }

    private fun launchPickMedia() {
        isLaunchingSystemFlow = true
        val intent = Intent(this, PickerActivity::class.java).apply {
            action = Intent.ACTION_GET_CONTENT
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            type = "*/*"
        }
        pickMediaLauncher.launch(intent)
    }

    private fun importUris(uris: List<Uri>) {
        lifecycleScope.launch {
            val resolvedUris = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    LockedVaultRepository.resolveToMediaStoreUri(this@LockedAlbumActivity, uri)?.let {
                        uri to it
                    }
                }
            }

            if (resolvedUris.isEmpty()) {
                Toast.makeText(
                    this@LockedAlbumActivity,
                    R.string.privacy_locked_move_failed,
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            val staged = withContext(Dispatchers.IO) {
                resolvedUris.mapNotNull { (originalUri, mediaStoreUri) ->
                    LockedVaultRepository.importToVault(this@LockedAlbumActivity, originalUri)?.let { vaultItem ->
                        vaultItem to mediaStoreUri
                    }
                }
            }

            if (staged.isEmpty()) {
                Toast.makeText(
                    this@LockedAlbumActivity,
                    R.string.privacy_locked_move_failed,
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            val mediaStoreUris = staged.map { it.second }
            val canDirectDelete = withContext(Dispatchers.IO) {
                LockedVaultRepository.canDirectDelete(this@LockedAlbumActivity, mediaStoreUris)
            }

            if (canDirectDelete) {
                val deletedCount = withContext(Dispatchers.IO) {
                    var count = 0
                    staged.forEach { (item, mediaStoreUri) ->
                        val deleted = runCatching {
                            contentResolver.delete(mediaStoreUri, null, null) > 0
                        }.getOrDefault(false)
                        if (deleted) {
                            count++
                        } else {
                            LockedVaultRepository.deleteItem(this@LockedAlbumActivity, item)
                        }
                    }
                    count
                }
                if (deletedCount > 0) {
                    Toast.makeText(
                        this@LockedAlbumActivity,
                        getString(R.string.privacy_locked_import_success, deletedCount),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this@LockedAlbumActivity,
                        R.string.privacy_locked_move_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                loadVault()
            } else {
                runCatching {
                    val request = contentResolver.createDeleteRequest(*mediaStoreUris.toTypedArray())
                    pendingConsentStaged = staged
                    isLaunchingSystemFlow = true
                    deleteRequestLauncher.launch(request)
                }.onFailure {
                    withContext(Dispatchers.IO) {
                        LockedVaultRepository.deleteItems(
                            this@LockedAlbumActivity,
                            staged.map { it.first }
                        )
                    }
                    Toast.makeText(
                        this@LockedAlbumActivity,
                        R.string.privacy_locked_move_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    loadVault()
                }
            }
        }
    }

    private fun unlockSelected() {
        val toUnlock = vaultItems.filter { it.id in selectedItems }
        if (toUnlock.isEmpty()) return

        lifecycleScope.launch {
            var restoredCount = 0
            withContext(Dispatchers.IO) {
                toUnlock.forEach { item ->
                    if (LockedVaultRepository.restoreToPublic(this@LockedAlbumActivity, item) != null) {
                        restoredCount++
                    }
                }
            }
            clearSelection()
            loadVault()
            Toast.makeText(
                this@LockedAlbumActivity,
                getString(R.string.privacy_locked_unlocked_success, restoredCount),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun deleteSelected() {
        val toDelete = vaultItems.filter { it.id in selectedItems }
        if (toDelete.isEmpty()) return

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                LockedVaultRepository.deleteItems(this@LockedAlbumActivity, toDelete)
            }
            clearSelection()
            loadVault()
            Toast.makeText(
                this@LockedAlbumActivity,
                getString(R.string.privacy_locked_deleted_success, toDelete.size),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun loadVault() {
        lifecycleScope.launch {
            vaultItems = withContext(Dispatchers.IO) {
                LockedVaultRepository.getVaultItems(this@LockedAlbumActivity)
            }
            adapter.notifyDataSetChanged()
            updateEmptyState()
        }
    }

    private fun updateEmptyState() {
        val empty = vaultItems.isEmpty()
        emptyLayout.isVisible = empty
        recyclerView.isVisible = !empty
    }

    private fun toggleSelection(item: VaultItem) {
        if (selectedItems.contains(item.id)) {
            selectedItems.remove(item.id)
        } else {
            selectedItems.add(item.id)
        }
        updateSelectionState()
        adapter.notifyDataSetChanged()
    }

    private fun clearSelection() {
        selectedItems.clear()
        updateSelectionState()
        adapter.notifyDataSetChanged()
    }

    /** Switches the top app bar between its normal and contextual (selection) form. */
    private fun updateSelectionState() {
        val hasSelection = selectedItems.isNotEmpty()
        clearSelectionOnBack.isEnabled = hasSelection
        if (hasSelection) fabAdd.hide() else fabAdd.show()
        if (hasSelection) {
            if (toolbar.menu.findItem(R.id.moveOut) == null) toolbar.inflateMenu(R.menu.menu_locked_album_selection)
            toolbar.setNavigationIcon(R.drawable.ic_close)
            toolbar.setNavigationContentDescription(android.R.string.cancel)
            toolbar.title = getString(R.string.selection_count, selectedItems.size)
        } else {
            toolbar.menu.clear()
            toolbar.setNavigationIcon(R.drawable.ic_back)
            toolbar.navigationContentDescription = null
            toolbar.setTitle(R.string.privacy_locked_album)
        }
    }

    private fun confirmDeleteSelected() {
        val count = selectedItems.size
        if (count == 0) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.privacy_locked_delete)
            .setMessage(resources.getQuantityString(R.plurals.privacy_locked_delete_confirm, count, count))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> deleteSelected() }
            .show()
    }

    /** Opens the tapped item in the normal viewer, swipeable across the vault (ADR 0002). */
    private fun previewVaultItem(item: VaultItem) {
        val items = vaultItems
        val index = items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        isLaunchingSystemFlow = true
        privateViewerLauncher.launch(
            PrivateViewer.Request(
                PrivateViewer.Source.LOCKED_ALBUM,
                items.map { PrivateMediaProvider.uriFor(this, it.file) },
                index,
            )
        )
    }

    private fun onPrivateViewerResult(result: PrivateViewer.Result?) {
        isLaunchingSystemFlow = false
        result ?: return
        val id = PrivateMediaProvider.vaultIdOf(result.uri) ?: return
        val item = LockedVaultRepository.getVaultItems(this).firstOrNull { it.id == id } ?: return
        lifecycleScope.launch {
            when (result.action) {
                PrivateViewer.Action.MOVE_OUT -> {
                    val restored = withContext(Dispatchers.IO) {
                        LockedVaultRepository.restoreToPublic(this@LockedAlbumActivity, item)
                    }
                    if (restored != null) {
                        Toast.makeText(
                            this@LockedAlbumActivity, R.string.privacy_locked_unlocked_toast, Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                PrivateViewer.Action.DELETE -> {
                    withContext(Dispatchers.IO) { LockedVaultRepository.deleteItem(this@LockedAlbumActivity, item) }
                    Toast.makeText(
                        this@LockedAlbumActivity,
                        getString(R.string.privacy_locked_deleted_success, 1),
                        Toast.LENGTH_SHORT,
                    ).show()
                }

                PrivateViewer.Action.REPLACE -> Unit
            }
            loadVault()
        }
    }

    inner class VaultAdapter : RecyclerView.Adapter<VaultAdapter.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.thumbnail_view, parent, false)
            return ViewHolder(v)
        }

        override fun getItemCount(): Int = vaultItems.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(vaultItems[position])
        }

        /** Mirrors ThumbnailAdapter's cell: tinted tile, inset image and check marks. */
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val thumbnail = view.findViewById<ImageView>(R.id.thumbnailImageView)
            private val videoBadge = view.findViewById<ImageView>(R.id.videoOverlayImageView)
            private val checkIndicator = view.findViewById<ImageView>(R.id.selectionCheckedImageView)

            fun bind(item: VaultItem) {
                val inSelectionMode = selectedItems.isNotEmpty()
                val isSelected = item.id in selectedItems
                videoBadge.isVisible = item.isVideo
                checkIndicator.isVisible = inSelectionMode
                checkIndicator.setImageResource(
                    if (isSelected) R.drawable.ic_check_circle else R.drawable.ic_check_circle_outline
                )
                itemView.setBackgroundColor(
                    if (isSelected) MaterialColors.getColor(
                        itemView, com.google.android.material.R.attr.colorSecondaryContainer
                    ) else Color.TRANSPARENT
                )
                val scale = if (isSelected) .88f else 1f
                thumbnail.scaleX = scale
                thumbnail.scaleY = scale
                val radius = (if (isSelected) 12f else 4f) * itemView.resources.displayMetrics.density
                thumbnail.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, radius)
                    }
                }
                thumbnail.clipToOutline = true
                thumbnail.contentDescription = item.displayName

                Glide.with(itemView.context)
                    .load(item.file)
                    .centerCrop()
                    .into(thumbnail)

                itemView.setOnClickListener {
                    if (selectedItems.isNotEmpty()) {
                        toggleSelection(item)
                    } else {
                        previewVaultItem(item)
                    }
                }

                itemView.setOnLongClickListener {
                    toggleSelection(item)
                    true
                }
            }
        }
    }

    private companion object {
        /** Gallery album grid values (ThumbnailLayoutManager). */
        const val GRID_TARGET_SPAN = 4
        const val GRID_PADDING = 4
    }
}
