/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.util.Consumer
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.lineageos.glimpse.ext.updateMargin
import org.lineageos.glimpse.models.MediaType
import org.lineageos.glimpse.viewmodels.IntentsViewModel

class PickerActivity : AppCompatActivity(R.layout.activity_picker) {
    // View models
    private val intentsViewModel by viewModels<IntentsViewModel>()

    // Views
    private val appBarLayout by lazy { findViewById<AppBarLayout>(R.id.pickerAppBarLayout)!! }
    private val toolbar by lazy { findViewById<MaterialToolbar>(R.id.toolbar)!! }

    private val navController: NavController
        get() = (supportFragmentManager.findFragmentById(R.id.navHostFragment) as NavHostFragment)
            .navController

    /** Title of the all-photos page, from the requested media type. */
    private var pickTitle = R.string.pick_a_media

    // Intents
    private val intentListener = Consumer<Intent> { intentsViewModel.onIntent(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge
        enableEdgeToEdge()

        // Insets
        ViewCompat.setOnApplyWindowInsetsListener(toolbar) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )

            toolbar.updateMargin(
                insets,
                start = true,
                end = true,
            )

            windowInsets
        }

        // The toolbar owns its menu (相册), so it is not the support action bar.
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationContentDescription(androidx.appcompat.R.string.abc_action_bar_up_description)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        // Round 18: open on all photos; 相册 in the title bar goes to the album list.
        toolbar.inflateMenu(R.menu.activity_picker)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.pickerAlbums -> {
                    navController.navigate(R.id.fragment_albums)
                    true
                }

                else -> false
            }
        }
        navController.setGraph(R.navigation.activity_pick, PickerStart.arguments(intent.type))
        navController.addOnDestinationChangedListener { _, destination, arguments ->
            updateChrome(destination.id, arguments)
        }

        intentListener.accept(intent)
        addOnNewIntentListener(intentListener)

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                loadData()
            }
        }
    }

    override fun onDestroy() {
        removeOnNewIntentListener(intentListener)

        super.onDestroy()
    }

    /**
     * One title bar at a time: the picker's own on all photos (with 相册) and on
     * the album list; an album opened from the list shows only its own toolbar.
     */
    private fun updateChrome(destinationId: Int, arguments: Bundle?) {
        val onAllPhotos = destinationId == R.id.albumFragment &&
            arguments?.getBoolean(ARG_HIDE_TOOLBAR) == true
        val onAlbums = destinationId == R.id.albumsFragment
        appBarLayout.isVisible = onAllPhotos || onAlbums
        toolbar.menu.findItem(R.id.pickerAlbums)?.isVisible = onAllPhotos
        toolbar.setTitle(if (onAlbums) R.string.albums_title else pickTitle)
    }

    private suspend fun loadData() {
        intentsViewModel.parsedIntent.collectLatest {
            it?.handle { parsedIntent ->
                when (parsedIntent) {
                    is IntentsViewModel.ParsedIntent.PickIntent -> {
                        pickTitle = when (parsedIntent.mediaType) {
                            MediaType.IMAGE -> R.string.pick_a_photo
                            MediaType.VIDEO -> R.string.pick_a_video
                            else -> R.string.pick_a_media
                        }
                        navController.currentBackStackEntry?.let { entry ->
                            updateChrome(entry.destination.id, entry.arguments)
                        }
                    }

                    else -> {
                        Toast.makeText(
                            this, R.string.intent_action_not_supported, Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                }
            }
        }
    }

    companion object {
        /** AlbumFragment's hide-toolbar argument (see [AlbumFragment.createBundle]). */
        private const val ARG_HIDE_TOOLBAR = "hide_toolbar"
    }
}
