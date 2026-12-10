/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.visual

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import androidx.viewpager2.widget.ViewPager2
import java.io.ByteArrayOutputStream
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.LockedAlbumActivity
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ViewActivity
import org.lineageos.glimpse.utils.privacy.LockedVaultRepository
import org.lineageos.glimpse.utils.privacy.PrivacyLockManager
import org.lineageos.glimpse.utils.privacy.VaultItem

/**
 * Ticket 06: tapping a locked-album photo opens the normal viewer, which swipes
 * across the album, offers only "move out" / "delete permanently", hides share,
 * edit and favourite, and keeps the PIN session when going back to the list.
 *
 * Candidate only: the baseline product still uses the bottom-sheet preview. The
 * candidate-only button id is resolved by name so this compiles against both.
 */
@RunWith(AndroidJUnit4::class)
class PrivateViewerInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val uiVersion = InstrumentationRegistry.getArguments().getString("uiVersion") ?: "candidate"
    private val sources = mutableListOf<Uri>()
    private val vault = mutableListOf<VaultItem>()
    private val launched = mutableListOf<Activity>()

    @Before fun setUp() {
        assumeTrue("baseline still previews in a bottom sheet", uiVersion != "baseline")
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        listOf(Color.RED, Color.BLUE).forEach { color ->
            val source = insertPng(color)
            vault += requireNotNull(LockedVaultRepository.importToVault(context, source)) { "vault import failed" }
        }
        PrivacyLockManager.unlockSession()
    }

    @After fun tearDown() {
        launched.asReversed().forEach { activity -> instrumentation.runOnMainSync { activity.finish() } }
        device.waitForIdle(1000)
        if (vault.isNotEmpty()) LockedVaultRepository.deleteItems(context, vault)
        sources.forEach { context.contentResolver.delete(it, null, null) }
        PrivacyLockManager.lockSession()
    }

    @Test fun lockedAlbumPhotoOpensRestrictedSwipeableViewer() {
        val album = instrumentation.startActivitySync(
            Intent(context, LockedAlbumActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        launched += album
        val grid = album.findViewById<RecyclerView>(R.id.recyclerView)
        assertTrue("vault grid did not show the two items", waitFor { (grid.adapter?.itemCount ?: 0) >= 2 && grid.childCount >= 2 })

        val before = resumed()
        runOnMainWithTimeout(instrumentation, "tap first vault item") { grid.getChildAt(0).performClick() }
        val viewer = waitForResumed(ViewActivity::class.java, before)
        launched += viewer
        waitForBoundedUiIdle(instrumentation, device, "private viewer")

        val pager = viewer.findViewById<ViewPager2>(R.id.viewPager)
        assertTrue("viewer did not load the vault items", waitFor { (pager.adapter?.itemCount ?: 0) == 2 })

        var shown = emptyMap<String, Boolean>()
        val privateActionId = context.resources.getIdentifier("privateActionButton", "id", context.packageName)
        assertTrue("candidate has no private action button", privateActionId != 0)
        assertTrue("viewer controls did not settle", waitFor {
            shown = mapOf(
                "share" to viewer.findViewById<View>(R.id.shareButton).isShown,
                "edit" to viewer.findViewById<View>(R.id.adjustButton).isShown,
                "favorite" to viewer.findViewById<View>(R.id.favoriteButton).isShown,
                "delete" to viewer.findViewById<View>(R.id.deleteButton).isShown,
                "private" to viewer.findViewById<View>(privateActionId).isShown,
            )
            shown["delete"] == true && shown["private"] == true
        })
        assertFalse("share must be hidden: $shown", shown.getValue("share"))
        assertFalse("edit must be hidden: $shown", shown.getValue("edit"))
        assertFalse("favorite must be hidden: $shown", shown.getValue("favorite"))

        // Swipe to the next private item like a user would.
        device.swipe(device.displayWidth * 4 / 5, device.displayHeight / 2,
            device.displayWidth / 5, device.displayHeight / 2, 20)
        assertTrue("swipe did not reach the second vault item", waitFor { pager.currentItem == 1 })

        // Back to the list keeps the private session (no new PIN prompt).
        val beforeBack = resumed()
        device.pressBack()
        waitForResumed(LockedAlbumActivity::class.java, beforeBack - album)
        assertTrue("going back to the list must keep the PIN session", PrivacyLockManager.isSessionUnlocked())
        assertEquals(2, LockedVaultRepository.getVaultItems(context).count { item -> vault.any { it.id == item.id } })
    }

    private fun insertPng(color: Int): Uri {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "private_${UUID.randomUUID()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GlimpseUiTest")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        sources += uri
        requireNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1)
        return uri
    }

    private fun resumed(): List<Activity> {
        var list: List<Activity> = emptyList()
        instrumentation.runOnMainSync {
            list = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).toList()
        }
        return list
    }

    private fun <T : Activity> waitForResumed(type: Class<T>, before: Collection<Activity>): T {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            resumed().firstOrNull { type.isInstance(it) && it !in before }?.let { return type.cast(it)!! }
            SystemClock.sleep(100)
        }
        throw AssertionError("${type.simpleName} did not resume within 15 s")
    }

    private fun waitFor(timeoutMs: Long = 10_000, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var ok = false
            runOnMainWithTimeout(instrumentation, "poll") { ok = condition() }
            if (ok) return true
            SystemClock.sleep(200)
        }
        return false
    }
}
