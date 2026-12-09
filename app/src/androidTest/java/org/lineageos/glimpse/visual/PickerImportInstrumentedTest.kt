/* Round 18: the in-app picker used by 导入私密相册 (and by other apps' 选图).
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
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.Toolbar
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.lineageos.glimpse.PickerActivity
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ext.manageMediaPermissionDialogDismissed
import java.io.File

/**
 * Round 18, 导入私密相册:
 *  - the picker opens on all photos (one title bar, a 相册 button on the right);
 *  - an album opened from 相册 shows only its own title bar (no doubled toolbar);
 *  - after picking a photo the bottom 完成 action is fully on screen and returns
 *    the picked photos (it used to sit below the screen edge, so nothing could
 *    be imported).
 */
@RunWith(AndroidJUnit4::class)
class PickerImportInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val images = mutableListOf<Uri>()
    private var oldDialogPreference = false
    private var setupStarted = false
    private val pendingCaptures = mutableListOf<Pair<File, String>>()

    private fun id(name: String): Int = context.resources.getIdentifier(name, "id", context.packageName)

    /**
     * Screenshots are published only when a test fails: MediaStore files them as
     * images, and they would show up in the next test classes' photo grids.
     */
    @get:Rule val publishOnFailure = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description?) = publishCaptures()
        override fun succeeded(description: Description?) {
            pendingCaptures.forEach { (file, _) -> file.delete() }
            pendingCaptures.clear()
        }
    }

    @Before fun setUp() {
        assumeTrue("Picker round 18 is candidate-only",
            InstrumentationRegistry.getArguments().getString("uiVersion") != "baseline")
        setupStarted = true
        val permissions = if (Build.VERSION.SDK_INT >= 33)
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.ACCESS_MEDIA_LOCATION)
        else listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
        permissions.forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        oldDialogPreference = preferences.manageMediaPermissionDialogDismissed
        preferences.manageMediaPermissionDialogDismissed = true
        repeat(6) { index ->
            val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(200, 60 + index * 20, 90))
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "picker_fixture_$index.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            }
            val uri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            images.add(uri)
            try {
                requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @After fun tearDown() {
        if (!setupStarted) return
        try {
            waitForBoundedUiIdle(instrumentation, device, "picker teardown")
        } finally {
            images.forEach { context.contentResolver.delete(it, null, null) }
            PreferenceManager.getDefaultSharedPreferences(context).manageMediaPermissionDialogDismissed =
                oldDialogPreference
        }
    }

    private fun pickIntent() = Intent(context, PickerActivity::class.java).apply {
        // Exactly what LockedAlbumActivity sends.
        action = Intent.ACTION_GET_CONTENT
        type = "*/*"
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    }

    /** Toolbars the user can see (app bars hidden for selection do not count). */
    private fun visibleToolbars(activity: Activity): List<Toolbar> {
        val out = mutableListOf<Toolbar>()
        fun walk(v: View) {
            if (v is Toolbar && v.isShown && v.height > 0) {
                val r = Rect()
                if (v.getGlobalVisibleRect(r) && r.height() > 0) out += v
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun waitThumbnails(what: String) {
        assertTrue("$what: no thumbnails within 30 s",
            device.wait(Until.hasObject(By.res(context.packageName, "thumbnailImageView")), 30_000))
        waitForBoundedUiIdle(instrumentation, device, what)
    }

    private fun <T> onMain(scenario: ActivityScenario<PickerActivity>, block: (PickerActivity) -> T): T {
        var out: T? = null
        scenario.onActivity { out = block(it) }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    /** Select the first photo and check the 完成 action is fully on screen; returns it. */
    private fun selectFirstAndFindDone(scenario: ActivityScenario<PickerActivity>, label: String): View {
        requireNotNull(device.findObject(By.res(context.packageName, "thumbnailImageView"))) {
            "$label: no thumbnail to tap"
        }.click()
        var done: View? = null
        var observed = ""
        var ok = false
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            ok = onMain(scenario) { activity ->
                val primary = activity.findViewById<ViewGroup>(id("selectionSheetPrimary"))
                val cell = primary?.findViewWithTag<View>(R.id.done)
                val rect = Rect()
                val visible = cell != null && cell.isShown && cell.getGlobalVisibleRect(rect)
                val windowHeight = activity.window.decorView.height
                val appBarId = id("pickerAppBarLayout")
                val appBar = if (appBarId != 0) activity.findViewById<View>(appBarId) else null
                observed = "done=${cell != null} shown=${cell?.isShown} visible=$visible " +
                    "rect=$rect cellHeight=${cell?.height} window=$windowHeight " +
                    "pickerAppBar=${appBar?.isShown} toolbars=${visibleToolbars(activity).size}"
                done = cell
                visible && cell != null && rect.height() >= cell.height - 1 && rect.bottom <= windowHeight &&
                    appBar != null && !appBar.isShown
            }
            if (ok) break
            SystemClock.sleep(100)
        }
        capture("picker-$label-selected")
        assertTrue("$label: 完成 must be fully on screen and the picker title bar hidden while picking: $observed", ok)
        return requireNotNull(done)
    }

    /**
     * 完成 returns the checked photo. All photos also holds other tests' images (its
     * first cell need not be ours), so there any readable MediaStore image counts;
     * inside the fixture album it must be one of ours.
     */
    private fun assertPicked(
        scenario: ActivityScenario<PickerActivity>, done: View, label: String, fixtureOnly: Boolean,
    ) {
        onMain(scenario) { check(done.performClick()) { "$label: 完成 not handled" } }
        val result = scenario.result
        assertEquals("$label: picker must return RESULT_OK", Activity.RESULT_OK, result.resultCode)
        val clip = requireNotNull(result.resultData?.clipData) { "$label: no clipData for a multiple pick" }
        assertEquals(1, clip.itemCount)
        val picked = clip.getItemAt(0).uri
        if (fixtureOnly) {
            assertTrue("$label: picked a fixture photo ($picked)", picked.lastPathSegment in
                images.map { it.lastPathSegment })
        } else {
            assertEquals("$label: picked a MediaStore item ($picked)", MediaStore.AUTHORITY, picked.authority)
            requireNotNull(context.contentResolver.openInputStream(picked)) {
                "$label: picked photo is not readable ($picked)"
            }.close()
        }
    }

    @Test fun pickerOpensOnAllPhotosAndPicksWithOneToolbar() {
        ActivityScenario.launchActivityForResult<PickerActivity>(pickIntent()).use { scenario ->
            waitThumbnails("all photos")
            capture("picker-all-photos")
            val (toolbars, albumsButton) = onMain(scenario) { activity ->
                val bars = visibleToolbars(activity)
                val albumsId = id("pickerAlbums")
                bars.size to (albumsId != 0 && bars.any { it.menu.findItem(albumsId)?.isVisible == true })
            }
            assertEquals("all photos: exactly one title bar", 1, toolbars)
            assertTrue("all photos: a 相册 button on the title bar", albumsButton)
            val done = selectFirstAndFindDone(scenario, "all-photos")
            assertPicked(scenario, done, "all photos", fixtureOnly = false)
        }
    }

    @Test fun anAlbumOpenedFromAlbumsHasOnlyItsOwnToolbar() {
        ActivityScenario.launchActivityForResult<PickerActivity>(pickIntent()).use { scenario ->
            waitThumbnails("all photos")
            onMain(scenario) { activity ->
                val albumsId = id("pickerAlbums")
                check(albumsId != 0) { "no 相册 button" }
                val bar = visibleToolbars(activity).first { it.menu.findItem(albumsId) != null }
                check(bar.menu.performIdentifierAction(albumsId, 0)) { "相册 not handled" }
            }
            val album = device.wait(Until.findObject(By.text(ALBUM)), 15_000)
            capture("picker-albums")
            requireNotNull(album) { "album $ALBUM not listed" }.click()
            waitThumbnails("album")
            capture("picker-album")
            val titles = onMain(scenario) { activity -> visibleToolbars(activity).map { it.title?.toString() } }
            assertEquals("album page: only its own title bar, saw $titles", listOf(ALBUM), titles)
            val done = selectFirstAndFindDone(scenario, "album")
            assertPicked(scenario, done, "album", fixtureOnly = true)
        }
    }

    private fun capture(name: String) {
        device.waitForIdle()
        val temp = File(context.cacheDir, "$name.png")
        if (device.takeScreenshot(temp)) pendingCaptures.add(temp to "application/octet-stream")
    }

    private fun publishCaptures() {
        pendingCaptures.forEach { (file, mime) ->
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GlimpseUiTest")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@forEach
            file.inputStream().use { input ->
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
            }
            values.clear(); values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            file.delete()
        }
        pendingCaptures.clear()
    }

    private companion object {
        const val ALBUM = "GlimpsePickerTest"
    }
}
