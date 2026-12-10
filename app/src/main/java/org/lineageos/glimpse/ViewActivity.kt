/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.KeyguardManager
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.app.PendingIntent
import android.provider.MediaStore
import android.util.Log
import android.util.Rational
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.util.Consumer
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.PreferenceManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.lineageos.glimpse.datasources.MediaError
import org.lineageos.glimpse.ext.buildEditIntent
import org.lineageos.glimpse.ext.buildShareIntent
import org.lineageos.glimpse.ext.buildUseAsIntent
import org.lineageos.glimpse.ext.createDeleteRequest
import org.lineageos.glimpse.ext.createFavoriteRequest
import org.lineageos.glimpse.ext.createTrashRequest
import org.lineageos.glimpse.ext.fade
import org.lineageos.glimpse.ext.setBarsVisibility
import org.lineageos.glimpse.ext.toolboxChipOpacity
import org.lineageos.glimpse.models.Album
import org.lineageos.glimpse.models.AlbumType
import org.lineageos.glimpse.models.Media
import org.lineageos.glimpse.models.MediaType
import org.lineageos.glimpse.models.MotionPhoto
import org.lineageos.glimpse.models.RequestStatus
import org.lineageos.glimpse.ui.LargeScreenLayout
import org.lineageos.glimpse.ui.applyWideScreenCap
import org.lineageos.glimpse.ui.dialogs.ImageToolboxBottomSheet
import org.lineageos.glimpse.utils.media.EditRoute
import org.lineageos.glimpse.ui.dialogs.MediaInfoBottomSheetDialog
import org.lineageos.glimpse.ui.dialogs.SharePrivacyBottomSheet
import org.lineageos.glimpse.ui.recyclerview.MediaViewerAdapter
import org.lineageos.glimpse.utils.MediaDialogsUtils
import org.lineageos.glimpse.utils.PermissionsChecker
import org.lineageos.glimpse.utils.PermissionsUtils
import org.lineageos.glimpse.utils.media.MediaEdits
import org.lineageos.glimpse.utils.privacy.PrivacyLockManager
import org.lineageos.glimpse.utils.privacy.PrivateViewer
import org.lineageos.glimpse.viewmodels.IntentsViewModel
import org.lineageos.glimpse.viewmodels.IntentsViewModel.ParsedIntent
import org.lineageos.glimpse.viewmodels.LocalPlayerViewModel
import java.text.SimpleDateFormat
import kotlin.math.roundToInt

/**
 * An activity used to view one or mode medias.
 */
class ViewActivity : AppCompatActivity(R.layout.activity_view) {
    // View models
    private val viewModel by viewModels<LocalPlayerViewModel>()
    private val intentsViewModel by viewModels<IntentsViewModel>()

    // Views
    private val adjustButton by lazy { findViewById<MaterialButton>(R.id.adjustButton) }
    private val appBarLayout by lazy { findViewById<AppBarLayout>(R.id.appBarLayout) }
    private val bottomSheetLinearLayout by lazy { findViewById<LinearLayout>(R.id.bottomSheetLinearLayout) }
    private val deleteButton by lazy { findViewById<MaterialButton>(R.id.deleteButton) }
    private val favoriteButton by lazy { findViewById<MaterialButton>(R.id.favoriteButton) }
    private val infoButton by lazy { toolbar.menu.findItem(R.id.info) }
    private val motionPhotoToggleButton by lazy { findViewById<MaterialButton>(R.id.motionPhotoToggleButton) }
    private val shareButton by lazy { findViewById<MaterialButton>(R.id.shareButton) }
    private val privateActionButton by lazy { findViewById<MaterialButton>(R.id.privateActionButton) }

    /** Set when a private screen opened this viewer (ADR 0002); null for gallery use. */
    private val privateSource by lazy { PrivateViewer.sourceOf(intent) }
    private val toolbar by lazy { findViewById<MaterialToolbar>(R.id.toolbar) }
    private val toolboxButton by lazy { findViewById<MaterialButton>(R.id.toolboxButton) }
    private val toolboxActions by lazy { findViewById<View>(R.id.toolboxActions) }
    private val toolboxCapsules by lazy {
        listOf(R.id.toolboxButton, R.id.toolboxCompressButton, R.id.toolboxConvertButton)
            .map { findViewById<MaterialButton>(it) }
    }

    /** Full-size capsule geometry captured from the inflated layout (round 10). */
    private class CapsuleGeometry(
        val text: CharSequence?,
        val paddingStart: Int,
        val paddingTop: Int,
        val paddingEnd: Int,
        val paddingBottom: Int,
        val iconPadding: Int,
        val iconGravity: Int,
        val minWidth: Int,
        val minHeight: Int,
        val insetTop: Int,
        val insetBottom: Int,
    )
    private val capsuleGeometry = mutableMapOf<Int, CapsuleGeometry>()
    private var toolboxActionsBaseBottomMargin = -1
    private var toolboxCapsulesCompact = false
    private var toolboxCapsulesFit = true
    private var toolboxPlacementListenerInstalled = false
    /** [MediaEdits.version] at the last bind; a change means a file was overwritten. */
    private var boundEditsVersion = MediaEdits.version
    private val useAsButton by lazy { toolbar.menu.findItem(R.id.useAs) }
    private val viewPager by lazy { findViewById<ViewPager2>(R.id.viewPager) }

    // System services
    private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }

    private var lastVideoUriPlayed: Uri? = null

    // PiP native playback controls
    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY -> viewModel.play()
                ACTION_PIP_PAUSE -> viewModel.pause()
            }
            // Refresh actions after state change
            if (isInPipMode()) {
                updatePipParams(viewModel.isPlaying.value)
            }
        }
    }

    // Adapter
    private val mediaViewerAdapter by lazy {
        MediaViewerAdapter(
            localPlayerViewModel = viewModel,
            onNavigate = { forward ->
                viewPager.adapter?.let { adapter ->
                    val currentPosition = viewPager.currentItem

                    val newPosition = if (forward) {
                        currentPosition + 1
                    } else {
                        currentPosition - 1
                    }

                    if (newPosition in 0 until adapter.itemCount) {
                        viewPager.setCurrentItem(newPosition, true)
                    }
                }
            },
        )
    }

    private var lastProcessedMedia: Media? = null

    // Contracts
    private val deleteUriContract =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            val succeeded = it.resultCode != RESULT_CANCELED

            MediaDialogsUtils.showDeleteForeverResultSnackbar(
                this,
                bottomSheetLinearLayout,
                succeeded, 1,
                bottomSheetLinearLayout,
            )
        }

    private val trashUriContract =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            val succeeded = it.resultCode != RESULT_CANCELED

            MediaDialogsUtils.showMoveToTrashResultSnackbar(
                this,
                bottomSheetLinearLayout,
                succeeded, 1,
                bottomSheetLinearLayout,
                lastProcessedMedia?.let { trashedMedia ->
                    { trashMedia(trashedMedia, false) }
                },
            )

            lastProcessedMedia = null
        }

    private val restoreUriFromTrashContract =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            val succeeded = it.resultCode != RESULT_CANCELED

            MediaDialogsUtils.showRestoreFromTrashResultSnackbar(
                this,
                bottomSheetLinearLayout,
                succeeded, 1,
                bottomSheetLinearLayout,
                lastProcessedMedia?.let { trashedMedia ->
                    { trashMedia(trashedMedia, true) }
                },
            )
        }

    private val favoriteContract =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            // Do nothing
        }

    private val onPageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            super.onPageSelected(position)

            this@ViewActivity.viewModel.setMediaPosition(position)
        }
    }

    private val mediaInfoBottomSheetDialogCallbacks = MediaInfoBottomSheetDialog.Callbacks(this)

    // Intents
    private val intentListener = Consumer<Intent> { intentsViewModel.onIntent(it) }

    // Permissions
    private val permissionsChecker = PermissionsChecker(this, PermissionsUtils.mainPermissions)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge
        enableEdgeToEdge()

        // Fix: from PiP return then back should go to MainActivity, not exit to launcher.
        // If ViewActivity is task root (MainActivity was destroyed or PiP moved task),
        // navigate to MainActivity explicitly.
        onBackPressedDispatcher.addCallback(this) {
            handleBackNavigation()
        }

        // Register PiP action receiver
        runCatching {
            val filter = IntentFilter().apply {
                addAction(ACTION_PIP_PLAY)
                addAction(ACTION_PIP_PAUSE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(pipActionReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(pipActionReceiver, filter)
            }
        }

        // We only want to show this activity on top of the keyguard if we're being launched with
        // the ACTION_REVIEW_SECURE intent and the system is currently locked.
        if (keyguardManager.isKeyguardLocked && intent.action == MediaStore.ACTION_REVIEW_SECURE) {
            setShowWhenLocked(true)
        }

        ViewCompat.setOnApplyWindowInsetsListener(bottomSheetLinearLayout) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )

            // Avoid updating the sheets height when they're hidden.
            // Once the system bars will be made visible again, this function
            // will be called again.
            if (!viewModel.fullscreenMode.value) {
                bottomSheetLinearLayout.updatePadding(
                    left = insets.left,
                    right = insets.right,
                    bottom = insets.bottom
                )

                updateSheetsHeight()
            }

            windowInsets
        }

        // Attach the adapter to the view pager
        viewPager.adapter = mediaViewerAdapter

        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.info -> {
                    viewModel.displayedMedia.value?.let {
                        MediaInfoBottomSheetDialog(
                            this@ViewActivity,
                            it,
                            mediaInfoBottomSheetDialogCallbacks,
                            viewModel.secure.value,
                        ).show()
                    }
                    true
                }

                R.id.useAs -> {
                    viewModel.displayedMedia.value?.let {
                        startActivity(Intent.createChooser(buildUseAsIntent(it), null))
                    }
                    true
                }

                R.id.editWithOtherApp -> {
                    viewModel.displayedMedia.value?.let {
                        dismissKeyguardAndRun {
                            startActivity(Intent.createChooser(buildEditIntent(it), null))
                        }
                    }
                    true
                }

                R.id.toolbox -> {
                    // Overflow-menu entry point for the toolbox; for videos this is
                    // the only entry, since the floating capsule is hidden for
                    // videos so it can't cover the progress bar.
                    viewModel.displayedMedia.value?.let {
                        ImageToolboxBottomSheet(this@ViewActivity, this@ViewActivity, it)
                            .also { it.applyWideScreenCap() }.show()
                    }
                    true
                }

                else -> false
            }
        }

        toolbar.setNavigationOnClickListener {
            handleBackNavigation()
        }

        favoriteButton.setOnClickListener {
            viewModel.displayedMedia.value?.let {
                favoriteContract.launch(
                    contentResolver.createFavoriteRequest(
                        !it.isFavorite, it.uri
                    )
                )
            }
        }

        shareButton.setOnClickListener {
            viewModel.displayedMedia.value?.let {
                dismissKeyguardAndRun {
                    // Module 2: for images, offer EXIF stripping before sharing.
                    if (it.mediaType == MediaType.IMAGE) {
                        SharePrivacyBottomSheet(
                            this@ViewActivity,
                            this@ViewActivity,
                            it,
                        ).show()
                    } else {
                        startActivity(
                            Intent.createChooser(
                                buildShareIntent(it),
                                null
                            )
                        )
                    }
                }
            }
        }

        adjustButton.setOnClickListener {
            viewModel.displayedMedia.value?.let {
                dismissKeyguardAndRun {
                    // Modules 4/5/7 + round 15 ④: route editing through Glimpse's
                    // own offline editors — GIF editor, image editor, and the
                    // video editor; other apps are in the overflow menu.
                    when (EditRoute.forMedia(it.mediaType, it.mimeType)) {
                        EditRoute.GIF_EDITOR ->
                            startActivity(GifEditorActivity.createIntent(this@ViewActivity, it.uri))

                        EditRoute.IMAGE_EDITOR -> startActivity(
                            ImageEditorActivity.createIntent(this@ViewActivity, it.uri, it.mimeType)
                        )

                        EditRoute.VIDEO_EDITOR ->
                            startActivity(VideoEditorActivity.createIntent(this@ViewActivity, it.uri))

                        EditRoute.EXTERNAL ->
                            startActivity(Intent.createChooser(buildEditIntent(it), null))
                    }
                }
            }
        }

        // Module 6: offline image/video toolbox.
        toolboxButton.setOnClickListener {
            viewModel.displayedMedia.value?.let {
                ImageToolboxBottomSheet(this@ViewActivity, this@ViewActivity, it)
                    .also { it.applyWideScreenCap() }.show()
            }
        }

        listOf(R.id.toolboxCompressButton to ImageToolboxBottomSheet.Section.COMPRESS,
            R.id.toolboxConvertButton to ImageToolboxBottomSheet.Section.CONVERT).forEach { (button, section) ->
            findViewById<View>(button).setOnClickListener {
                viewModel.displayedMedia.value?.let { media ->
                    ImageToolboxBottomSheet(this@ViewActivity, this@ViewActivity,
                        listOf(media), section = section)
                        .also { it.applyWideScreenCap() }.show()
                }
            }
        }

        deleteButton.setOnClickListener {
            if (privateSource != null) {
                confirmPrivateDelete()
                return@setOnClickListener
            }
            viewModel.displayedMedia.value?.let { media ->
                if (media.isTrashed) {
                    dismissKeyguardAndRun { trashMedia(media, false) }
                } else {
                    showSingleMoveToTrashConfirmation(media)
                }
            }
        }

        deleteButton.setOnLongClickListener {
            val media = viewModel.displayedMedia.value
            if (privateSource != null) false else if (media == null) false else {
                MediaDialogsUtils.openDeleteForeverDialog(this, media.uri) { uris ->
                    deleteUriContract.launch(contentResolver.createDeleteRequest(*uris))
                }
                true
            }
        }

        motionPhotoToggleButton.setOnClickListener {
            viewModel.toggleMotionPhotoEnabled()
        }

        privateActionButton.setOnClickListener {
            when (privateSource) {
                PrivateViewer.Source.LOCKED_ALBUM -> finishWithPrivateAction(PrivateViewer.Action.MOVE_OUT)
                PrivateViewer.Source.ID_FOLDER -> finishWithPrivateAction(PrivateViewer.Action.REPLACE)
                null -> Unit
            }
        }
        applyPrivateMode()

        viewPager.offscreenPageLimit = 2
        viewPager.registerOnPageChangeCallback(onPageChangeCallback)

        intentListener.accept(intent)
        addOnNewIntentListener(intentListener)

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                permissionsChecker.withPermissionsGranted {
                    loadData()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.play()
        // Round 10: the Settings opacity slider may have changed meanwhile.
        applyToolboxCapsuleStyle()
        // Back from an in-place overwrite: the Uri is unchanged, so re-bind the pages
        // to load them with the new Glide signature instead of the cached bitmap.
        if (boundEditsVersion != MediaEdits.version) {
            boundEditsVersion = MediaEdits.version
            mediaViewerAdapter.notifyItemRangeChanged(0, mediaViewerAdapter.itemCount)
        }
    }

    override fun onPause() {
        saveCurrentVideoPosition()

        // Module 1: when leaving while a video is playing (e.g. navigating home),
        // let onUserLeaveHint() take us into PiP rather than pausing immediately.
        if (!isInPipMode() && shouldEnterPip()) {
            // Don't pause; PiP will keep the video playing.
        } else {
            viewModel.pause()
        }

        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()

        // Module 1: auto-enter Picture-in-Picture when the user backgrounds the
        // activity while a video is actively playing.
        if (shouldEnterPip()) {
            enterPipIfNeeded()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)

        viewModel.setPictureInPictureMode(isInPictureInPictureMode)

        // In PiP we hide the chrome (toolbar + bottom sheet) to maximise the
        // video surface; restoring brings it back. Toolbox is handled by
        // updateToolboxVisibility() single source to avoid covering progress bar.
        appBarLayout.fade(!isInPictureInPictureMode)
        bottomSheetLinearLayout.fade(!isInPictureInPictureMode)
        updateToolboxVisibility()

        if (isInPictureInPictureMode) {
            // Ensure native PiP actions (play/pause) are shown
            updatePipParams(viewModel.isPlaying.value)
        }
    }

    /**
     * Module 1: whether the current state is eligible to enter PiP (a video is
     * actively playing on a supported Android version).
     */
    private fun shouldEnterPip(): Boolean {
        // Private files must not keep playing in a floating window outside the app.
        if (privateSource != null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (!packageManager.hasSystemFeature(
                android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE
            )
        ) return false
        val media = viewModel.displayedMedia.value ?: return false
        return media.mediaType == MediaType.VIDEO && viewModel.isPlaying.value
    }

    private fun isInPipMode() =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    private fun buildPipActions(isPlaying: Boolean): List<RemoteAction> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()

        val actions = mutableListOf<RemoteAction>()
        return try {
            if (isPlaying) {
                val pauseIntent = Intent(ACTION_PIP_PAUSE).setPackage(packageName)
                val pausePending = PendingIntent.getBroadcast(
                    this, 1, pauseIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val icon = Icon.createWithResource(this, android.R.drawable.ic_media_pause)
                actions.add(
                    RemoteAction(
                        icon,
                        "Pause",
                        "Pause video",
                        pausePending
                    )
                )
            } else {
                val playIntent = Intent(ACTION_PIP_PLAY).setPackage(packageName)
                val playPending = PendingIntent.getBroadcast(
                    this, 2, playIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val icon = Icon.createWithResource(this, android.R.drawable.ic_media_play)
                actions.add(
                    RemoteAction(
                        icon,
                        "Play",
                        "Play video",
                        playPending
                    )
                )
            }
            actions
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun updatePipParams(isPlaying: Boolean = viewModel.isPlaying.value) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        try {
            val builder = PictureInPictureParams.Builder()

            val media = viewModel.displayedMedia.value
            if (media != null && media.width > 0 && media.height > 0) {
                val rational = Rational(media.width, media.height)
                runCatching { builder.setAspectRatio(rational) }
            }

            val playerView = viewPager.findViewById<View>(
                resources.getIdentifier("playerView", "id", packageName)
            )
            if (playerView != null && playerView.isShown) {
                val bounds = Rect()
                playerView.getGlobalVisibleRect(bounds)
                builder.setSourceRectHint(bounds)
            }

            // Native PiP playback controls
            val actions = buildPipActions(isPlaying)
            if (actions.isNotEmpty()) {
                builder.setActions(actions)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(true)
                builder.setSeamlessResizeEnabled(true)
            }

            setPictureInPictureParams(builder.build())
        } catch (_: Exception) {
            // Best effort
        }
    }

    private fun enterPipIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val builder = PictureInPictureParams.Builder()

        // Use the video aspect ratio when known for a properly sized window.
        val media = viewModel.displayedMedia.value
        if (media != null && media.width > 0 && media.height > 0) {
            val rational = Rational(media.width, media.height)
            runCatching { builder.setAspectRatio(rational) }
        }

        // Source rect hint for a smooth zoom transition into the PiP window.
        val playerView = viewPager.findViewById<View>(
            resources.getIdentifier("playerView", "id", packageName)
        )
        if (playerView != null && playerView.isShown) {
            val bounds = Rect()
            playerView.getGlobalVisibleRect(bounds)
            builder.setSourceRectHint(bounds)
        }

        // Native controls
        val actions = buildPipActions(viewModel.isPlaying.value)
        if (actions.isNotEmpty()) {
            builder.setActions(actions)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(true)
            builder.setSeamlessResizeEnabled(true)
        }

        runCatching {
            enterPictureInPictureMode(builder.build())
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app from a private viewer ends the private session: relock
        // and drop the viewer so returning lands on the PIN prompt of the list.
        if (privateSource != null && !isChangingConfigurations && !isFinishing) {
            PrivacyLockManager.lockSession()
            finish()
        }
    }

    override fun onDestroy() {
        saveCurrentVideoPosition()
        removeOnNewIntentListener(intentListener)
        viewPager.unregisterOnPageChangeCallback(onPageChangeCallback)
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyToolboxCapsuleStyle()
        updateSheetsHeight()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        // Every split-screen pane uses the compact capsules (round 10).
        applyToolboxCapsuleStyle()
        updateSheetsHeight()
    }

    private suspend fun loadData() {
        coroutineScope {
            launch {
                intentsViewModel.parsedIntent.collectLatest { parsedIntent ->
                    parsedIntent?.handle {
                        when (it) {
                            is ParsedIntent.ViewIntent,
                            is ParsedIntent.ReviewIntent,
                            is ParsedIntent.SecureReviewIntent -> {
                                viewModel.setParsedIntent(it)
                            }

                            else -> run {
                                Toast.makeText(
                                    this@ViewActivity,
                                    R.string.intent_action_not_supported,
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        }

                    }
                }
            }

            launch {
                viewModel.mediasWithInitialPosition.collect {
                    when (it) {
                        is RequestStatus.Loading -> {
                            // Do nothing
                        }

                        is RequestStatus.Success -> {
                            val (medias, initialPosition) = it.data

                            mediaViewerAdapter.submitList(medias)

                            initialPosition?.let { position ->
                                viewPager.setCurrentItem(position, false)
                                onPageChangeCallback.onPageSelected(position)

                                viewModel.setMediaPosition(position)
                            }

                            if (medias.isEmpty()) {
                                // Get out of here
                                finish()
                            }
                        }

                        is RequestStatus.Error -> {
                            Log.e(LOG_TAG, "Failed to load medias, error: ${it.error}")

                            mediaViewerAdapter.submitList(listOf())

                            if (it.error == MediaError.NOT_FOUND) {
                                // Get out of here
                                finish()
                            }
                        }
                    }
                }
            }

            launch {
                viewModel.isPlaying.collectLatest { isPlaying ->
                    viewPager.keepScreenOn = isPlaying
                    if (isInPipMode()) {
                        updatePipParams(isPlaying)
                    }
                }
            }

            launch {
                viewModel.fullscreenMode.collectLatest { fullscreenMode ->
                    val inPip = viewModel.isInPictureInPictureMode.value
                    if (!inPip) {
                        appBarLayout.fade(!fullscreenMode)
                        bottomSheetLinearLayout.fade(!fullscreenMode)
                    }
                    updateToolboxVisibility()
                    window.setBarsVisibility(systemBars = !fullscreenMode && !inPip)
                    if (!fullscreenMode && !inPip) {
                        updateSheetsHeight()
                    }
                }
            }

            launch {
                viewModel.isInPictureInPictureMode.collectLatest { inPip ->
                    if (inPip) {
                        appBarLayout.fade(false)
                        bottomSheetLinearLayout.fade(false)
                        updatePipParams(viewModel.isPlaying.value)
                    } else {
                        val fullscreen = viewModel.fullscreenMode.value
                        appBarLayout.fade(!fullscreen)
                        bottomSheetLinearLayout.fade(!fullscreen)
                        window.setBarsVisibility(systemBars = !fullscreen)
                        if (!fullscreen) {
                            updateSheetsHeight()
                        }
                    }
                    updateToolboxVisibility()
                }
            }

            launch {
                viewModel.displayedMedia.collectLatest { displayedMedia ->
                    displayedMedia?.also {
                        toolbar.title = dateFormatter.format(it.dateModified)
                        toolbar.subtitle = timeFormatter.format(it.dateModified)
                    } ?: run {
                        toolbar.title = ""
                        toolbar.subtitle = ""
                    }

                    val isFavorite = displayedMedia?.isFavorite ?: false
                    favoriteButton.isSelected = isFavorite
                    favoriteButton.setText(if (isFavorite) R.string.favorite_remove_short else R.string.favorite_add_short)
                    favoriteButton.contentDescription = getString(if (isFavorite)
                        R.string.file_action_remove_from_favorites else R.string.file_action_add_to_favorites)

                    infoButton.isVisible = displayedMedia != null
                    updateToolboxVisibility()

                    val isTrashed = displayedMedia?.isTrashed ?: false
                    deleteButton.text = when (isTrashed) {
                        true -> getString(R.string.file_action_restore_from_trash)
                        false -> getString(R.string.delete)
                    }
                    deleteButton.contentDescription = getString(if (isTrashed) R.string.file_action_restore_from_trash else R.string.file_action_move_to_trash)
                    deleteButton.setCompoundDrawablesWithIntrinsicBounds(
                        0,
                        when (isTrashed) {
                            true -> R.drawable.ic_restore_from_trash
                            false -> R.drawable.ic_delete
                        },
                        0,
                        0
                    )
                    applyPrivateMode()

                    viewModel.toggleMotionPhotoEnabled(false)
                }
            }

            launch {
                viewModel.displayedMediaToMotionPhoto.collectLatest { (displayedMedia, motionPhoto) ->
                    displayedMedia?.let {
                        updateExoPlayer(it, motionPhoto)
                    }

                    val isPlayingMotionPhoto = motionPhoto != null
                    motionPhotoToggleButton.isSelected = isPlayingMotionPhoto
                    motionPhotoToggleButton.setText(
                        when (isPlayingMotionPhoto) {
                            true -> R.string.motion_photo_show_photo
                            false -> R.string.motion_photo_show_video
                        }
                    )

                    updateSheetsHeight()
                }
            }

            launch {
                viewModel.motionPhoto.collectLatest { motionPhoto ->
                    motionPhotoToggleButton.isVisible = motionPhoto != null
                }
            }

            launch {
                viewModel.secure.collectLatest { secure ->
                    useAsButton.isVisible = !secure && privateSource == null
                }
            }

            launch {
                viewModel.readOnly.collectLatest { readOnly ->
                    favoriteButton.isVisible = !readOnly
                    adjustButton.isVisible = !readOnly
                    toolbar.menu.findItem(R.id.editWithOtherApp)?.isVisible = !readOnly
                    deleteButton.isVisible = !readOnly
                    applyPrivateMode()
                    updateToolboxVisibility()
                }
            }
        }
    }

    /**
     * Update exoPlayer's status.
     * @param media The currently displayed [Media]
     */
    private fun updateExoPlayer(media: Media, motionPhoto: MotionPhoto?) {
        if (media.mediaType == MediaType.VIDEO) {
            if (media.uri != lastVideoUriPlayed) {
                saveCurrentVideoPosition()
                lastVideoUriPlayed = media.uri
                viewModel.setCurrentVideoUri(media.uri)
            }
        } else {
            saveCurrentVideoPosition()
            motionPhoto?.also(viewModel::playMotionPhoto) ?: viewModel.stop()
            lastVideoUriPlayed = null
        }
    }

    private fun saveCurrentVideoPosition() {
        viewModel.saveCurrentVideoPosition(lastVideoUriPlayed)
    }

    private fun showSingleMoveToTrashConfirmation(media: Media) {
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(R.layout.dialog_single_move_to_trash)
        val content = requireNotNull(dialog.findViewById<View>(R.id.singleTrashSheetContent))
        val originalBottomPadding = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or
                WindowInsetsCompat.Type.displayCutout()).bottom
            view.updatePadding(bottom = originalBottomPadding + bottom)
            insets
        }
        requireNotNull(dialog.findViewById<TextView>(R.id.singleTrashMessage)).text =
            resources.getQuantityString(R.plurals.move_file_to_trash_confirm_message, 1, 1)
        requireNotNull(dialog.findViewById<View>(R.id.singleTrashCancel)).setOnClickListener { dialog.dismiss() }
        requireNotNull(dialog.findViewById<View>(R.id.singleTrashConfirm)).setOnClickListener {
            dialog.dismiss()
            dismissKeyguardAndRun { trashMedia(media, true) }
        }
        dialog.setOnShowListener {
            dialog.findViewById<View>(R.id.singleTrashTitle)?.requestFocus()
            ViewCompat.requestApplyInsets(content)
        }
        dialog.show()
    }

    private fun trashMedia(media: Media, trash: Boolean = !media.isTrashed) {
        if (trash) {
            lastProcessedMedia = media
        }

        val contract = when (trash) {
            true -> trashUriContract
            false -> restoreUriFromTrashContract
        }

        contract.launch(
            contentResolver.createTrashRequest(
                trash, media.uri
            )
        )
    }

    private fun updateSheetsHeight() {
        appBarLayout.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        bottomSheetLinearLayout.measure(
            View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED
        )

        viewModel.setSheetsHeight(
            appBarLayout.measuredHeight,
            bottomSheetLinearLayout.measuredHeight,
        )
        updateToolboxCapsulePlacement()
    }

    /**
     * Round 10: the floating toolbox capsules (工具箱/压缩/转换) over the photo.
     *
     * - no outline (the layout's 1dp white stroke is gone),
     * - the Settings "toolbox chip opacity" applies to every capsule,
     * - compact icon-only capsules on every split-screen pane and on short or
     *   narrow windows ([LargeScreenLayout.compactToolboxCapsules]); the label
     *   moves to the content description / tooltip.
     */
    private fun applyToolboxCapsuleStyle() {
        val configuration = resources.configuration
        val compact = LargeScreenLayout.compactToolboxCapsules(
            configuration.screenWidthDp,
            configuration.screenHeightDp,
            isInMultiWindowMode,
        )
        val opacity = PreferenceManager.getDefaultSharedPreferences(this).toolboxChipOpacity
        val density = resources.displayMetrics.density
        val compactPad = (8 * density).roundToInt()
        val compactMinSize = (40 * density).roundToInt()
        toolboxCapsules.forEach { button ->
            val original = capsuleGeometry.getOrPut(button.id) {
                CapsuleGeometry(
                    text = button.text,
                    paddingStart = button.paddingStart,
                    paddingTop = button.paddingTop,
                    paddingEnd = button.paddingEnd,
                    paddingBottom = button.paddingBottom,
                    iconPadding = button.iconPadding,
                    iconGravity = button.iconGravity,
                    minWidth = button.minWidth,
                    minHeight = button.minHeight,
                    insetTop = button.insetTop,
                    insetBottom = button.insetBottom,
                )
            }
            button.strokeWidth = 0
            button.alpha = opacity
            if (compact) {
                button.text = null
                button.contentDescription = original.text
                button.tooltipText = original.text
                button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                button.iconPadding = 0
                button.setPaddingRelative(compactPad, compactPad, compactPad, compactPad)
                button.minWidth = compactMinSize
                button.minimumWidth = compactMinSize
                button.minHeight = compactMinSize
                button.minimumHeight = compactMinSize
                button.insetTop = 0
                button.insetBottom = 0
            } else {
                button.text = original.text
                button.contentDescription = null
                button.tooltipText = null
                button.iconGravity = original.iconGravity
                button.iconPadding = original.iconPadding
                button.setPaddingRelative(
                    original.paddingStart, original.paddingTop,
                    original.paddingEnd, original.paddingBottom,
                )
                button.minWidth = original.minWidth
                button.minimumWidth = original.minWidth
                button.minHeight = original.minHeight
                button.minimumHeight = original.minHeight
                button.insetTop = original.insetTop
                button.insetBottom = original.insetBottom
            }
        }
        if (!toolboxPlacementListenerInstalled) {
            toolboxPlacementListenerInstalled = true
            // Re-place when the action sheet's real height changes (labels
            // wrap in narrow panes) or the window is resized.
            bottomSheetLinearLayout.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) updateToolboxCapsulePlacement()
            }
            findViewById<View>(android.R.id.content).addOnLayoutChangeListener {
                    _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) updateToolboxCapsulePlacement()
            }
        }
        if (compact != toolboxCapsulesCompact) {
            toolboxCapsulesCompact = compact
            updateToolboxCapsulePlacement()
        }
    }

    /**
     * Compact capsules sit just above the measured bottom action sheet
     * instead of the fixed 124dp, and hide when the pane has no room between
     * the top bar and the bottom sheet (e.g. a 25% landscape pane); the
     * overflow menu keeps the toolbox entry there.
     */
    private fun updateToolboxCapsulePlacement() {
        val params = toolboxActions.layoutParams as? FrameLayout.LayoutParams ?: return
        if (toolboxActionsBaseBottomMargin < 0) {
            toolboxActionsBaseBottomMargin = params.bottomMargin
        }
        val density = resources.displayMetrics.density
        val gap = (8 * density).roundToInt()
        // Prefer the laid-out height: the UNSPECIFIED-width measurement in
        // updateSheetsHeight ignores label wrapping in narrow panes.
        val sheetH = bottomSheetLinearLayout.height.takeIf { it > 0 }
            ?: bottomSheetLinearLayout.measuredHeight
        val wantMargin = if (toolboxCapsulesCompact && sheetH > 0) {
            sheetH + gap
        } else {
            toolboxActionsBaseBottomMargin
        }
        if (params.bottomMargin != wantMargin) {
            params.bottomMargin = wantMargin
            toolboxActions.layoutParams = params
        }
        val fit = if (toolboxCapsulesCompact) {
            toolboxActions.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val contentH = findViewById<View>(android.R.id.content).height.takeIf { it > 0 }
                ?: (resources.configuration.screenHeightDp * density).roundToInt()
            LargeScreenLayout.toolboxCapsulesFit(
                windowHeightPx = contentH,
                topBarPx = appBarLayout.height.takeIf { it > 0 } ?: appBarLayout.measuredHeight,
                bottomSheetPx = sheetH,
                rowHeightPx = toolboxActions.measuredHeight,
                gapPx = gap,
            )
        } else {
            true
        }
        if (fit != toolboxCapsulesFit) {
            toolboxCapsulesFit = fit
            updateToolboxVisibility()
        }
    }

    /**
     * Module 6: single source of truth for the floating toolbox capsule.
     * NEW HCI: the capsule is visible for BOTH images and videos, providing
     * quick access to compress/convert/video->GIF. It is hidden only in
     * fullscreen and PiP to maximise surface, and positioned above the
     * player progress bar for videos to avoid covering it.
     * The overflow menu (toolbar) remains as a secondary entry point.
     */
    private fun updateToolboxVisibility() {
        val media = viewModel.displayedMedia.value
        // Keep the latest multi-select/editor action container and its layout;
        // retain the PiP-specific visibility guard from the video changes.
        toolboxActions.isVisible = media != null &&
            media.mediaType != MediaType.VIDEO &&
            !viewModel.readOnly.value &&
            !viewModel.fullscreenMode.value &&
            !viewModel.isInPictureInPictureMode.value &&
            toolboxCapsulesFit
    }

    private fun dismissKeyguardAndRun(runnable: () -> Unit) {
        if (!keyguardManager.isKeyguardLocked) {
            runnable()
            return
        }

        keyguardManager.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    super.onDismissSucceeded()
                    runnable()
                }
            }
        )
    }

    /**
     * Private viewer (ADR 0002): only the source's own actions are offered; share,
     * edit, favourite, use as, info (location) and the toolbox stay hidden.
     */
    private fun applyPrivateMode() {
        val source = privateSource ?: return
        shareButton.isVisible = false
        favoriteButton.isVisible = false
        adjustButton.isVisible = false
        toolbar.menu.findItem(R.id.editWithOtherApp)?.isVisible = false
        useAsButton.isVisible = false
        infoButton.isVisible = false
        toolbar.menu.findItem(R.id.toolbox)?.isVisible = false
        toolboxActions.isVisible = false

        privateActionButton.isVisible = true
        when (source) {
            PrivateViewer.Source.LOCKED_ALBUM -> {
                privateActionButton.setText(R.string.privacy_locked_unlock_public)
                privateActionButton.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_lock_open, 0, 0)
                deleteButton.setText(R.string.privacy_locked_delete)
            }

            PrivateViewer.Source.ID_FOLDER -> {
                privateActionButton.setText(R.string.id_license_replace)
                privateActionButton.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_add_photo_alternate, 0, 0)
                deleteButton.setText(R.string.id_license_delete)
            }
        }
        privateActionButton.contentDescription = privateActionButton.text
        deleteButton.contentDescription = deleteButton.text
        deleteButton.setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_delete, 0, 0)
        deleteButton.isVisible = true
    }

    private fun confirmPrivateDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle(deleteButton.text)
            .setMessage(R.string.privacy_viewer_delete_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> finishWithPrivateAction(PrivateViewer.Action.DELETE) }
            .show()
    }

    /** Hands the action back to the private screen, which owns the files. */
    private fun finishWithPrivateAction(action: PrivateViewer.Action) {
        val media = viewModel.displayedMedia.value ?: return
        setResult(RESULT_OK, PrivateViewer.resultIntent(PrivateViewer.Result(action, media.uri)))
        finish()
    }

    private fun handleBackNavigation() {
        if (isTaskRoot) {
            // Task root after PiP return: launch MainActivity instead of exiting to launcher
            runCatching {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
        }
        finish()
    }

    companion object {
        private val LOG_TAG = ViewActivity::class.simpleName!!

        private val dateFormatter = SimpleDateFormat.getDateInstance()
        private val timeFormatter = SimpleDateFormat.getTimeInstance()

        const val ACTION_PIP_PLAY = "org.lineageos.glimpse.action.PIP_PLAY"
        const val ACTION_PIP_PAUSE = "org.lineageos.glimpse.action.PIP_PAUSE"

        val EXTRA_ALBUM_TYPE = "${ViewActivity::class.qualifiedName}.album_type"
        val EXTRA_ALBUM_URI = "${ViewActivity::class.qualifiedName}.album_uri"
        val EXTRA_MEDIA_TYPE = "${ViewActivity::class.qualifiedName}.media_type"
        val EXTRA_MIME_TYPE = "${ViewActivity::class.qualifiedName}.mime_type"

        fun createBundle(
            albumType: AlbumType? = null,
            albumUri: Uri? = null,
            fileType: MediaType? = null,
            mimeType: String? = null,
        ) = bundleOf(
            EXTRA_ALBUM_TYPE to albumType,
            EXTRA_ALBUM_URI to albumUri,
            EXTRA_MEDIA_TYPE to fileType,
            EXTRA_MIME_TYPE to mimeType,
        )
    }
}
