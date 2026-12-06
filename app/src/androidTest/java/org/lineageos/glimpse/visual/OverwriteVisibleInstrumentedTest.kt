/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.visual

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.ImageEditorActivity
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ViewActivity

/**
 * Ticket 01: after "overwrite original" the viewer must show the edited pixels.
 *
 * User path: viewer shows a pure red photo -> image editor -> grayscale -> Save
 * with the "always overwrite" preference -> back in the viewer. The test samples
 * the viewer's shown image and, separately, decodes the file itself, so a stale
 * viewer (cache) and an unchanged file (failed write) are told apart.
 *
 * Differential loop (diagnosing-bugs): the baseline job runs this harness against
 * the baseline product and only records what it observed (the bug is expected
 * there); the candidate job asserts the fix. Evidence goes to
 * Download/GlimpseUiTest/overwrite-<uiVersion>.txt.
 */
@RunWith(AndroidJUnit4::class)
class OverwriteVisibleInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val device = UiDevice.getInstance(instrumentation)
    private val uiVersion = InstrumentationRegistry.getArguments().getString("uiVersion") ?: "candidate"
    private val isBaseline = uiVersion == "baseline"
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    private val launched = mutableListOf<Activity>()
    private val inserted = mutableListOf<Uri>()
    private val log = StringBuilder()
    private var oldBehavior: String? = null

    @Before fun setUp() {
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        oldBehavior = prefs.getString(SAVE_BEHAVIOR_KEY, null)
        prefs.edit().putString(SAVE_BEHAVIOR_KEY, ALWAYS_OVERWRITE).commit()
    }

    @After fun tearDown() {
        try {
            launched.forEach { activity -> instrumentation.runOnMainSync { activity.finish() } }
            device.waitForIdle(1000)
            publish("overwrite-$uiVersion.txt", log.toString())
        } finally {
            inserted.forEach { resolver.delete(it, null, null) }
            prefs.edit().apply {
                if (oldBehavior == null) remove(SAVE_BEHAVIOR_KEY) else putString(SAVE_BEHAVIOR_KEY, oldBehavior)
            }.commit()
        }
    }

    @Test fun overwrittenPhotoIsShownAfterReturningToViewer() {
        try {
            runUserPath()
        } catch (e: AssertionError) {
            if (!isBaseline) throw e
            // The baseline product may differ in the editor UI; never fail its job.
            log.append("baseline aborted: ").append(e.message).append('\n')
            assumeTrue("baseline only records the symptom (see evidence)", false)
        }
    }

    private fun runUserPath() {
        val uri = insertRedPng()
        val viewer = launchViewer(uri)
        assertTrue("viewer never showed the red source photo",
            waitFor(10_000) { shownCenterColor(viewer)?.let(::isRed) == true })
        log.append("before edit: viewer=").append(hex(shownCenterColor(viewer))).append('\n')

        val editor = startInTask(viewer, ImageEditorActivity.createIntent(viewer, uri, "image/png"),
            ImageEditorActivity::class.java)
        val grayscale = context.getString(R.string.editor_filter_grayscale)
        assertTrue("editor did not build the grayscale filter cell",
            waitFor(15_000) { clickableAncestorOfText(editor.window.decorView, grayscale) != null })
        var clicked = false
        runOnMainWithTimeout(instrumentation, "pick grayscale") {
            clicked = clickableAncestorOfText(editor.window.decorView, grayscale)?.performClick() == true
        }
        assertTrue("grayscale click not handled", clicked)
        // The filtered preview is rebuilt asynchronously; save only once the canvas shows it.
        val canvasId = context.resources.getIdentifier("cropImageView", "id", context.packageName)
        val previewGray = waitFor(10_000) {
            editor.findViewById<View>(canvasId)?.let(::drawnCenterColor)?.let(::isGray) == true
        }
        log.append("editor preview gray before save: ").append(previewGray).append('\n')
        var saved = false
        runOnMainWithTimeout(instrumentation, "save") {
            saved = editor.findViewById<View>(R.id.saveButton)?.performClick() == true
        }
        assertTrue("Save was not handled", saved)
        assertTrue("editor did not finish after saving",
            waitFor(20_000) { editor.isFinishing || editor.isDestroyed })
        waitForBoundedUiIdle(instrumentation, device, "back in viewer")

        val fileGray = decodedCenterColor(uri)?.let(::isGray) == true
        val viewerGray = waitFor(10_000) { shownCenterColor(viewer)?.let(::isGray) == true }
        log.append("after overwrite: file=").append(hex(decodedCenterColor(uri)))
            .append(" fileGray=").append(fileGray)
            .append(" viewer=").append(hex(shownCenterColor(viewer)))
            .append(" viewerGray=").append(viewerGray).append('\n')
            .append("verdict=").append(
                when {
                    !fileGray -> "file-not-overwritten"
                    !viewerGray -> "viewer-stale"
                    else -> "ok"
                }
            ).append('\n')

        if (isBaseline) {
            log.append("baseline: recorded only\n")
            return
        }
        assertTrue("overwrite did not change the file", fileGray)
        assertTrue("viewer still shows the pre-edit photo after overwrite", viewerGray)
    }

    private fun insertRedPng(): Uri {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "overwrite_${UUID.randomUUID()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GlimpseUiTest")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        inserted.add(uri)
        requireNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1) { "fixture was not published" }
        return uri
    }

    private fun launchViewer(uri: Uri): ViewActivity {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "image/png")
            .setClass(context, ViewActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val viewer = instrumentation.startActivitySync(intent) as ViewActivity
        launched.add(viewer)
        waitForBoundedUiIdle(instrumentation, device, "viewer")
        return viewer
    }

    private fun <T : Activity> startInTask(host: Activity, intent: android.content.Intent, type: Class<T>): T {
        val before = resumed()
        runOnMainWithTimeout(instrumentation, "start ${type.simpleName}") { host.startActivity(intent) }
        val activity = waitForResumed(type, before)
        launched.add(0, activity)
        waitForBoundedUiIdle(instrumentation, device, "start ${type.simpleName}")
        return activity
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

    private fun waitFor(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var ok = false
            runOnMainWithTimeout(instrumentation, "poll") { ok = condition() }
            if (ok) return true
            SystemClock.sleep(200)
        }
        return false
    }

    /** Center pixel of the viewer page that is actually on screen (main thread). */
    private fun shownCenterColor(activity: Activity): Int? {
        val view = shownImageView(activity.window.decorView) ?: return null
        if (view.drawable == null) return null
        return drawnCenterColor(view)
    }

    private fun drawnCenterColor(view: View): Int? {
        if (view.width == 0 || view.height == 0) return null
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(view.width / 2, view.height / 2).also { bitmap.recycle() }
    }

    private fun shownImageView(root: View): ImageView? {
        val visible = Rect()
        if (root.id == R.id.imageView && root is ImageView && root.isShown &&
            root.getGlobalVisibleRect(visible) && visible.width() > 0 && visible.height() > 0
        ) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) shownImageView(root.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun clickableAncestorOfText(root: View, text: String): View? {
        if (root is TextView && root.text?.toString() == text) {
            var v: View? = root
            while (v != null && !v.isClickable) v = v.parent as? View
            return v
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) clickableAncestorOfText(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    private fun decodedCenterColor(uri: Uri): Int? = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it)
    }?.let { bitmap -> bitmap.getPixel(bitmap.width / 2, bitmap.height / 2).also { bitmap.recycle() } }

    private fun isRed(c: Int) = Color.red(c) > 200 && Color.green(c) < 60 && Color.blue(c) < 60

    private fun isGray(c: Int): Boolean {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        return abs(r - g) < 24 && abs(g - b) < 24 && abs(r - b) < 24
    }

    private fun hex(c: Int?) = c?.let { String.format("#%08X", it) } ?: "none"

    private fun publish(name: String, text: String) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GlimpseUiTest")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri, "w")?.use { it.write(text.toByteArray()) }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }

    private companion object {
        /** Mirrors EDIT_SAVE_BEHAVIOR_KEY / EditSaveBehavior.ALWAYS_OVERWRITE (both versions). */
        const val SAVE_BEHAVIOR_KEY = "edit_save_behavior"
        const val ALWAYS_OVERWRITE = "always_overwrite"
    }
}
