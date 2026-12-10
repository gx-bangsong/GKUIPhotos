/* Round 10: real multi-window (freeform) panes for the editors and viewer capsules.
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.glimpse.visual

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.google.android.material.button.MaterialButton
import java.io.File
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.GifEditorActivity
import org.lineageos.glimpse.IdPhotoActivity
import org.lineageos.glimpse.ImageEditorActivity
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ViewActivity
import org.lineageos.glimpse.ui.views.CropImageView

/**
 * Opens the GIF editor, the image editor and the media viewer inside real
 * multi-window panes so `Activity.isInMultiWindowMode` is true, just like a
 * 25%/50% split-screen pane on a device. The exported viewer is started by
 * the shell in a freeform window (`am start --windowingMode 5`), the task is
 * resized to the pane bounds (`am task resize`), and the non-exported
 * editors are started from inside that task so they inherit the window:
 *
 * - `quarter`: full width x 25% height (landscape top/bottom 25% analogue),
 * - `half`: full width x 50% height,
 * - `side`: 50% width x full height (left/right split analogue).
 *
 * The emulator runs at density 1.0, so those panes are 720dp wide. The
 * editor checks repeat at [PHONE_DPI] (`wm density`), which makes the panes
 * 385dp wide like the OnePlus 7T Pro the round 12 report came from
 * (smallest width 385dp): `quarter` 385x203dp, `oneplus` 385x252dp (the
 * reported top pane) and `half` 385x407dp.
 *
 * Asserts the canvas-left / tools-right split (75/25, tools column >= 200dp)
 * for both editors and
 * the compact, outline-free, opacity-aware toolbox capsules in the viewer.
 * When the emulator cannot create freeform windows the test records the
 * reason in `split-screen-status.txt` and is skipped instead of failing.
 *
 * The baseline screenshot job compiles this harness against the baseline
 * product sources, so every candidate-only symbol (new view ids, the opacity
 * preference, LargeScreenLayout) is resolved at run time, not compile time.
 */
@RunWith(AndroidJUnit4::class)
class SplitScreenLayoutInstrumentedTest {
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val launched = mutableListOf<Activity>()
    private val insertedImages = mutableListOf<Uri>()
    private val pendingCaptures = mutableListOf<Pair<File, String>>()
    private val status = StringBuilder()
    private var setupStarted = false
    private var oldFreeform: String = "null"
    private var oldResizable: String = "null"
    private var oldOpacity: Int? = null
    private var densityOverridden = false

    private data class Pane(val label: String, val bounds: Rect)

    private fun shell(command: String): String = device.executeShellCommand(command).trim()

    private fun panes(): List<Pane> {
        val w = device.displayWidth
        val h = device.displayHeight
        return listOf(
            Pane("quarter", Rect(0, 0, w, h / 4)),
            Pane("half", Rect(0, 0, w, h / 2)),
            Pane("side", Rect(0, 0, w / 2, h)),
        )
    }

    @Before fun setUp() {
        assumeTrue(
            "Split-screen layout checks are candidate-only",
            InstrumentationRegistry.getArguments().getString("uiVersion") != "baseline",
        )
        setupStarted = true
        oldFreeform = shell("settings get global enable_freeform_support")
        oldResizable = shell("settings get global force_resizable_activities")
        shell("settings put global enable_freeform_support 1")
        shell("settings put global force_resizable_activities 1")
        listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        ).forEach { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, it) }
        device.waitForIdle(1000)
        status.append("display=${device.displayWidth}x${device.displayHeight} ")
            .append("density=${context.resources.displayMetrics.density}\n")
    }

    @After fun tearDown() {
        if (!setupStarted) return
        try {
            finishAll()
            publishText("split-screen-status.txt", status.toString())
            publishCaptures()
        } finally {
            insertedImages.forEach { context.contentResolver.delete(it, null, null) }
            oldOpacity?.let {
                PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putInt(OPACITY_KEY, it).commit()
            }
            if (densityOverridden) shell("wm density reset")
            restoreSetting("enable_freeform_support", oldFreeform)
            restoreSetting("force_resizable_activities", oldResizable)
        }
    }

    private fun restoreSetting(name: String, value: String) {
        if (value.isEmpty() || value == "null") {
            shell("settings delete global $name")
        } else {
            shell("settings put global $name $value")
        }
    }

    private fun finishAll() {
        launched.forEach { activity -> instrumentation.runOnMainSync { activity.finish() } }
        launched.clear()
        device.waitForIdle(1000)
    }

    private fun launchFullscreen(intent: Intent): Activity {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        val activity = instrumentation.startActivitySync(intent)
        launched.add(activity)
        waitForBoundedUiIdle(instrumentation, device, "launch fullscreen")
        return activity
    }

    private fun resumedActivities(): List<Activity> {
        var resumed: List<Activity> = emptyList()
        instrumentation.runOnMainSync {
            resumed = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED).toList()
        }
        return resumed
    }

    private fun <T : Activity> waitForResumed(type: Class<T>, before: Collection<Activity>): T {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            resumedActivities().firstOrNull { type.isInstance(it) && it !in before }?.let {
                return type.cast(it)!!
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("${type.simpleName} did not resume within 15 s")
    }

    /**
     * Start the exported viewer for [media] in a freeform window resized to
     * [pane], i.e. a real multi-window pane.
     */
    private fun launchViewerInPane(media: Uri, pane: Pane): ViewActivity {
        val before = resumedActivities()
        val component = "${context.packageName}/${ViewActivity::class.java.name}"
        // 0x18000000 = FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_MULTIPLE_TASK
        val started = shell(
            "am start -W --windowingMode 5 -a ${MediaStore.ACTION_REVIEW} " +
                "-d $media -t image/png -f 0x18000000 -n $component"
        )
        status.append("am start (${pane.label}): ${started.lines().firstOrNull { "Status" in it } ?: started.take(80)}\n")
        val viewer = waitForResumed(ViewActivity::class.java, before)
        launched.add(viewer)
        val b = pane.bounds
        val resized = shell("am task resize ${viewer.taskId} ${b.left} ${b.top} ${b.right} ${b.bottom}")
        if (resized.isNotEmpty()) status.append("am task resize (${pane.label}): ${resized.take(120)}\n")
        waitForBoundedUiIdle(instrumentation, device, "viewer ${pane.label}")
        SystemClock.sleep(500)
        return viewer
    }

    /** Start [intent] from inside [host]'s task, inheriting its window. */
    private fun <T : Activity> startInTask(host: Activity, intent: Intent, type: Class<T>): T {
        val before = resumedActivities()
        runOnMainWithTimeout(instrumentation, "start ${type.simpleName}") { host.startActivity(intent) }
        val activity = waitForResumed(type, before)
        launched.add(0, activity)
        waitForBoundedUiIdle(instrumentation, device, "start ${type.simpleName}")
        return activity
    }

    /** Skip (not fail) when the emulator could not create a multi-window pane. */
    private fun requireMultiWindow(activity: Activity, what: String, pane: Pane) {
        var multiWindow = false
        var size = ""
        runOnMainWithTimeout(instrumentation, "read multi-window state") {
            multiWindow = activity.isInMultiWindowMode
            val config = activity.resources.configuration
            size = "${config.screenWidthDp}x${config.screenHeightDp}dp"
        }
        status.append("$what pane=${pane.label} bounds=${pane.bounds.toShortString()} ")
            .append("multiWindow=$multiWindow window=$size\n")
        assumeTrue(
            "Freeform multi-window unavailable on this emulator ($what ${pane.label})",
            multiWindow,
        )
    }

    /** Poll [condition] on the main thread until it holds or [timeoutMs] passes. */
    private fun waitOnMain(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var ok = false
            runOnMainWithTimeout(instrumentation, "poll") { ok = condition() }
            if (ok) return true
            SystemClock.sleep(100)
        }
        return false
    }

    /** View id that only exists in the candidate sources (see class doc). */
    private fun candidateId(name: String): Int =
        Class.forName("org.lineageos.glimpse.R\$id").getField(name).getInt(null)

    /** Like [candidateId], but 0 when the id does not exist in this build. */
    private fun optionalId(name: String): Int = runCatching { candidateId(name) }.getOrDefault(0)

    /** First shown view among the ids [names] (missing ids are skipped). */
    private fun Activity.shownView(vararg names: String): View? = names
        .map { optionalId(it) }
        .filter { it != 0 }
        .mapNotNull { findViewById<View>(it) }
        .firstOrNull { it.isShown }

    /** Shown view under [root] whose content description is exactly [label]. */
    private fun ViewGroup.exactDescription(label: String): View? {
        val found = ArrayList<View>()
        findViewsWithText(found, label, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
        return found.firstOrNull { it.isShown && it.contentDescription?.toString() == label }
    }

    /**
     * Round 12 tools-column floor: at least 200dp, or 60% of a pane too
     * narrow for that (canvas floor 40%).
     */
    private fun toolsFloorPx(rootWidth: Int, density: Float): Int =
        minOf(toolsMinPx(density), (rootWidth * 0.6f).roundToInt()) - 3

    private val largeScreenLayout: Any by lazy {
        Class.forName("org.lineageos.glimpse.ui.LargeScreenLayout").getField("INSTANCE").get(null)!!
    }

    /**
     * Runs [block] for every pane at the emulator's own density, then for the
     * top/bottom panes at [PHONE_DPI] (capture suffix `-phone`).
     */
    private fun forEachPane(block: (Pane, String) -> Unit) {
        panes().forEach { block(it, "") }
        if (context.resources.displayMetrics.densityDpi == PHONE_DPI) return
        shell("wm density $PHONE_DPI")
        densityOverridden = true
        try {
            device.waitForIdle(2000)
            SystemClock.sleep(1000)
            status.append("density override: ${PHONE_DPI}dpi\n")
            // A portrait phone splits top/bottom only; `oneplus` is the
            // ~31% top pane of the round 12 screenshots.
            val w = device.displayWidth
            val h = device.displayHeight
            (panes().filter { it.label != "side" } + Pane("oneplus", Rect(0, 0, w, h * 31 / 100)))
                .forEach { block(it, "-phone") }
        } finally {
            finishAll()
            shell("wm density reset")
            densityOverridden = false
            device.waitForIdle(2000)
        }
    }

    /** LargeScreenLayout.canvasFraction(widthDp), called reflectively. */
    private fun fractionFor(widthPx: Int, density: Float): Float {
        val widthDp = (widthPx / density).roundToInt()
        return largeScreenLayout.javaClass
            .getMethod("canvasFraction", Int::class.javaPrimitiveType)
            .invoke(largeScreenLayout, widthDp) as Float
    }

    private fun toolsMinPx(density: Float): Int {
        val minDp = largeScreenLayout.javaClass.getField("TOOLS_COLUMN_MIN_WIDTH_DP").getInt(null)
        return (minDp * density).roundToInt()
    }

    /** Split tolerance: config-dp vs measured-root rounding, at most ~2%. */
    private fun tolerance(widthPx: Int): Int = maxOf(3, widthPx / 50)

    /** Is the middle of [view] inside this view (both measured in [root])? */
    private fun View.containsCentreOf(view: View, root: View): Boolean {
        val cx = view.leftIn(root) + view.width / 2
        val cy = view.topIn(root) + view.height / 2
        val l = leftIn(root)
        val t = topIn(root)
        return abs(cx - (l + width / 2)) <= 4 && abs(cy - (t + height / 2)) <= 4
    }

    private fun View.topIn(root: View): Int {
        val a = IntArray(2)
        val b = IntArray(2)
        getLocationInWindow(a)
        root.getLocationInWindow(b)
        return a[1] - b[1]
    }

    private fun View.leftIn(root: View): Int {
        val a = IntArray(2)
        val b = IntArray(2)
        getLocationInWindow(a)
        root.getLocationInWindow(b)
        return a[0] - b[0]
    }

    private fun writeGif(): Uri {
        // 8x8, 4-colour palette, two frames.
        val palette = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE)
        val first = ByteArray(64) { (it % 4).toByte() }
        val second = ByteArray(64) { ((it + 1) % 4).toByte() }
        val bytes = MinimalGif.write(8, 8, palette, listOf(first to 20, second to 20))
        val file = File(context.cacheDir, "split-screen-fixture.gif")
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    private fun writePng(): Uri {
        val file = File(context.cacheDir, "split-screen-fixture.png")
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(60, 120, 200))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        return Uri.fromFile(file)
    }

    private fun insertMediaStorePng(): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "split_screen_fixture.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GlimpseSplitTest")
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        )
        insertedImages.add(uri)
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(200, 120, 60))
            requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            bitmap.recycle()
        }
        return uri
    }

    @Test fun gifEditorIsTwoColumnInEveryMultiWindowPane() {
        val source = writeGif()
        val media = insertMediaStorePng()
        forEachPane { pane, suffix ->
            val host = launchViewerInPane(media, pane)
            val intent = Intent(context, GifEditorActivity::class.java)
                .putExtra(GifEditorActivity.EXTRA_MEDIA_URI, source)
            val editor = startInTask(host, intent, GifEditorActivity::class.java)
            requireMultiWindow(editor, "gif", pane)
            // Round 17: no frame slider; "00:00 / 00:00" appears once decoded.
            assertTrue("GIF editor did not decode the fixture (${pane.label})", waitOnMain(20_000) {
                editor.findViewById<TextView>(candidateId("gifTimeLabel")).text.contains("/")
            })
            var observed = ""
            val split = waitOnMain(5_000) {
                // Round 15 ⑤: the GIF editor uses the shared media editor shell.
                val root = editor.findViewById<ViewGroup>(candidateId("mediaEditorRoot"))
                val preview = editor.findViewById<View>(candidateId("mediaEditorPreview"))
                val panel = editor.findViewById<View>(candidateId("mediaEditorPanel"))
                val tabsShown = editor.findViewById<View>(candidateId("mediaEditorTabs")).isShown
                val density = editor.resources.displayMetrics.density
                val expected = (root.width * fractionFor(root.width, density)).roundToInt()
                val innerHeight = root.height - root.paddingTop - root.paddingBottom
                // Round 17: 【动图】 is the first tab; its one icon row (上一帧,
                // 下一帧, 1X, 导出帧) fits the tools column, 1X on one line.
                val buttons = listOf("gifPrevFrameButton", "gifNextFrameButton", "gifSpeedButton", "gifExportFrameButton")
                    .map { editor.findViewById<View>(candidateId(it)) }
                val panelRight = panel.leftIn(root) + panel.width
                val lines = buttons.joinToString(",") {
                    "${(it as? TextView)?.lineCount ?: 1}@${it.leftIn(root)}+${it.width}"
                }
                observed = "root=${root.width}x${root.height} preview=${preview.width}x${preview.height} " +
                    "panelLeft=${panel.leftIn(root)} panel=${panel.width}x${panel.height} expected=$expected " +
                    "buttonLines=$lines tabs=$tabsShown"
                root.width > 0 && tabsShown &&
                    abs(preview.width - expected) <= tolerance(root.width) &&
                    // The tools column keeps a usable width (>= 200dp unless
                    // the pane is too narrow to give it more than half).
                    panel.width >= toolsFloorPx(root.width, density) &&
                    panel.leftIn(root) >= preview.width - 3 &&
                    buttons.all {
                        it.isShown && it.width > 0 && ((it as? TextView)?.lineCount ?: 1) == 1 &&
                            it.leftIn(root) + it.width <= panelRight + 1
                    } &&
                    // Two-column: the preview keeps the full column height.
                    preview.height >= innerHeight - 3
            }
            status.append("gif ${pane.label}$suffix: $observed split=$split\n")
            capture("split-gif-${pane.label}$suffix")
            assertTrue("GIF editor not two-column in ${pane.label}$suffix: $observed", split)
            assertTrue(
                "GIF control panel must scroll (${pane.label})",
                editor.findViewById<View>(candidateId("mediaEditorPanel")) is ScrollView,
            )
            finishAll()
        }
    }

    /** Round 15 ④: the video editor (canvas left, tools column right) in every pane. */
    @Test fun videoEditorIsTwoColumnInEveryMultiWindowPane() {
        val source = writeVideo()
        val media = insertMediaStorePng()
        val failures = mutableListOf<String>()
        forEachPane { pane, suffix ->
            val host = launchViewerInPane(media, pane)
            val editor = startInTask(host, videoEditorIntent(source), Activity::class.java)
            requireMultiWindow(editor, "video", pane)
            var observed = ""
            val ok = waitOnMain(20_000) {
                val root = editor.findViewById<ViewGroup>(candidateId("mediaEditorRoot"))
                val preview = editor.findViewById<View>(candidateId("mediaEditorPreview"))
                val panel = editor.findViewById<View>(candidateId("mediaEditorPanel"))
                val tabs = editor.findViewById<View>(candidateId("mediaEditorTabs"))
                val timeline = editor.findViewById<View>(candidateId("videoTrimTimeline"))
                val save = editor.findViewById<View>(candidateId("mediaEditorSave"))
                val density = editor.resources.displayMetrics.density
                val expected = (root.width * fractionFor(root.width, density)).roundToInt()
                val innerHeight = root.height - root.paddingTop - root.paddingBottom
                val saveRect = Rect()
                // Round 16: 保存副本 is on screen but grey until there is an edit.
                val saveVisible = save.isShown && !save.isEnabled && save.getGlobalVisibleRect(saveRect)
                // Round 17: on 【视频】 the timeline is the progress bar: no
                // playback bar, a round ▷ on the canvas and "00:00 / 00:03"
                // under the timeline. The tab pills sit below the tools,
                // right above 取消 / 保存副本.
                val playbar = editor.findViewById<View>(optionalId("mediaEditorPlaybar"))
                val centrePlay = editor.findViewById<View>(optionalId("mediaEditorCenterPlay"))
                val timeLabel = editor.findViewById<TextView>(optionalId("videoTimeLabel"))
                // A short pane scrolls only the tool page (its own scroller),
                // so the pills stay fully on screen like in Google Photos.
                val pages = editor.findViewById<View>(optionalId("mediaEditorPagesScroll"))
                    ?: editor.findViewById<View>(candidateId("mediaEditorPages"))
                val tabsTop = tabs.topIn(root)
                val pagesBottom = pages.topIn(root) + pages.height
                val tabsRect = Rect()
                val tabsFullyShown = tabs.getGlobalVisibleRect(tabsRect) && tabsRect.height() >= tabs.height - 1
                val tabsBelow = tabsFullyShown && tabsTop >= pagesBottom - 1 &&
                    tabsTop + tabs.height <= save.topIn(root) + 1
                observed = "root=${root.width}x${root.height} preview=${preview.width}x${preview.height} " +
                    "panelLeft=${panel.leftIn(root)} panel=${panel.width}x${panel.height} expected=$expected " +
                    "tabs=${tabs.isShown} timeline=${timeline.isShown}/${timeline.height} save=$saveVisible " +
                    "playbar=${playbar?.isShown} centrePlay=${centrePlay?.isShown} time=${timeLabel?.text} " +
                    "tabsTop=$tabsTop pagesBottom=$pagesBottom " +
                    "tabsShown=$tabsFullyShown"
                root.width > 0 &&
                    abs(preview.width - expected) <= tolerance(root.width) &&
                    panel.width >= toolsFloorPx(root.width, density) &&
                    panel.leftIn(root) >= preview.width - 3 &&
                    preview.height >= innerHeight - 3 &&
                    tabs.isShown && timeline.isShown && timeline.height > 0 && saveVisible &&
                    playbar != null && !playbar.isShown && centrePlay != null && centrePlay.isShown &&
                    preview.containsCentreOf(centrePlay, root) &&
                    timeLabel?.text?.toString() == "00:00 / 00:03" && tabsBelow
            }
            status.append("video ${pane.label}$suffix: $observed ok=$ok\n")
            capture("split-video-${pane.label}$suffix")
            if (!ok) failures += "video ${pane.label}$suffix: $observed"
            finishAll()
        }
        assertTrue("Video editor wrong:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    /**
     * Round 15 ④: 剪辑 to the first half, 裁剪 1:1 and 静音, then 保存 writes a
     * new MP4 copy (the source is untouched).
     */
    @Test fun videoEditorTrimsCropsAndMutesIntoANewCopy() {
        val source = writeVideo()
        val sourceBytes = File(requireNotNull(source.path)).length()
        val startedSec = System.currentTimeMillis() / 1000 - 1
        val editor = launchFullscreen(videoEditorIntent(source))
        assertTrue("Video editor did not load", waitOnMain(20_000) {
            editor.findViewById<View>(candidateId("videoTrimTimeline")).let { it.isShown && it.width > 0 } &&
                editor.findViewById<TextView>(optionalId("videoTimeLabel"))?.text?.toString() == "00:00 / 00:03"
        })
        capture("video-editor-video-tab")
        // Round 16: 保存副本 stays grey until there is an edit.
        var enabledBeforeEdit = true
        runOnMainWithTimeout(instrumentation, "save before edits") {
            enabledBeforeEdit = editor.findViewById<View>(candidateId("mediaEditorSave")).isEnabled
        }
        assertTrue("保存副本 must be disabled before any edit", !enabledBeforeEdit)
        var muted = false
        runOnMainWithTimeout(instrumentation, "trim and mute") {
            val timeline = editor.findViewById<View>(candidateId("videoTrimTimeline"))
            // Candidate-only class: set the range by reflection.
            timeline.javaClass.getMethod("setEndFraction", Float::class.javaPrimitiveType).invoke(timeline, 0.5f)
            val mute = editor.findViewById<View>(candidateId("videoMuteButton"))
            check(mute.performClick()) { "mute not handled" }
            muted = mute.isSelected
        }
        assertTrue("Mute button does not show the muted state", muted)
        var enabledAfterEdit = false
        runOnMainWithTimeout(instrumentation, "save after edits") {
            enabledAfterEdit = editor.findViewById<View>(candidateId("mediaEditorSave")).isEnabled
        }
        assertTrue("保存副本 must be enabled after an edit", enabledAfterEdit)
        openVideoEditorTab(editor, "media_editor_tab_crop")
        // Round 16: ratios open the image editor's ratio sheet.
        runOnMainWithTimeout(instrumentation, "open ratio sheet") {
            check(editor.findViewById<View>(candidateId("mediaEditorRatioItem")).performClick()) { "ratio item not handled" }
        }
        val square = device.wait(Until.findObject(By.text("1:1")), 5_000)
        requireNotNull(square) { "Ratio sheet with 1:1 did not open" }.click()
        waitForBoundedUiIdle(instrumentation, device, "ratio")
        capture("video-editor-crop-tab")
        // Round 16: 【滤镜】 黑白 is baked into the copy.
        openVideoEditorTab(editor, "media_editor_tab_filters")
        runOnMainWithTimeout(instrumentation, "pick grayscale") {
            val found = ArrayList<View>()
            editor.window.decorView.findViewsWithText(
                found, editor.getString(R.string.editor_filter_grayscale), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION,
            )
            check(found.first { it.isShown }.performClick()) { "grayscale not handled" }
        }
        waitForBoundedUiIdle(instrumentation, device, "filter")
        capture("video-editor-filter-tab")
        runOnMainWithTimeout(instrumentation, "save") {
            check(editor.findViewById<View>(candidateId("mediaEditorSave")).performClick())
        }
        var output: Uri? = null
        val deadline = SystemClock.uptimeMillis() + 90_000
        while (output == null && SystemClock.uptimeMillis() < deadline) {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID),
                "${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.IS_PENDING} = 0 AND " +
                    "${MediaStore.Video.Media.DISPLAY_NAME} LIKE 'Glimpse_VID_%'",
                arrayOf(startedSec.toString()),
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    output = android.content.ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                }
            }
            if (output == null) SystemClock.sleep(500)
        }
        val result = requireNotNull(output) { "No new video was saved within 90 s" }
        insertedImages += result
        val spread = frameColourSpread(result)
        status.append("video export grayscale: max channel spread=$spread\n")
        assertTrue("Grayscale filter not applied: channel spread $spread", spread in 0..18)
        val extractor = android.media.MediaExtractor()
        try {
            extractor.setDataSource(context, result, null)
            val formats = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            val mimes = formats.map { it.getString(android.media.MediaFormat.KEY_MIME).orEmpty() }
            val video = formats[mimes.indexOfFirst { it.startsWith("video/") }]
            val w = video.getInteger(android.media.MediaFormat.KEY_WIDTH)
            val h = video.getInteger(android.media.MediaFormat.KEY_HEIGHT)
            val durationUs = if (video.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                video.getLong(android.media.MediaFormat.KEY_DURATION)
            } else {
                -1L
            }
            status.append("video export: mimes=$mimes size=${w}x$h durationUs=$durationUs\n")
            assertTrue("Exported audio although muted: $mimes", mimes.none { it.startsWith("audio/") })
            assertTrue("1:1 crop not applied: ${w}x$h", abs(w - h) <= 16 && h in 200..260)
            assertTrue("Trim not applied: $durationUs us", durationUs in 1_000_000L..2_000_000L)
        } finally {
            extractor.release()
        }
        assertEquals("Source must stay untouched", sourceBytes, File(requireNotNull(source.path)).length())
    }

    private fun openVideoEditorTab(editor: Activity, labelName: String) {
        runOnMainWithTimeout(instrumentation, "open $labelName") {
            val tabs = editor.findViewById<ViewGroup>(candidateId("mediaEditorTabs"))
            val label = editor.getString(candidateString(labelName))
            val tab = (0 until tabs.childCount).map { tabs.getChildAt(it) }
                .first { (it as? TextView)?.text?.toString() == label }
            check(tab.performClick()) { "$labelName tab not handled" }
        }
        waitForBoundedUiIdle(instrumentation, device, labelName)
    }

    /** Frame half a second in, decoded by the platform. */
    private fun exportedFrame(uri: Uri): Bitmap {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return requireNotNull(retriever.getFrameAtTime(500_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST)) {
                "No frame in the exported video"
            }
        } finally {
            retriever.release()
        }
    }

    /** Largest |R-G| / |G-B| / |R-B| over a grid of the exported frame. */
    private fun frameColourSpread(uri: Uri): Int {
        val frame = exportedFrame(uri)
        var spread = 0
        for (gy in 1..9) for (gx in 1..9) {
            val c = frame.getPixel(frame.width * gx / 10, frame.height * gy / 10)
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            spread = maxOf(spread, abs(r - g), abs(g - b), abs(r - b))
        }
        return spread
    }

    /**
     * Round 16: 拉直 10° on the 0° ruler crops in so the copy has no empty
     * (black) corner, at the 4:3 aspect of the free crop.
     */
    @Test fun videoEditorStraightensWithoutEmptyCorners() {
        val source = writeVideo()
        val startedSec = System.currentTimeMillis() / 1000 - 1
        val editor = launchFullscreen(videoEditorIntent(source))
        assertTrue("Video editor did not load", waitOnMain(20_000) {
            editor.findViewById<TextView>(optionalId("videoTimeLabel"))?.text?.toString() == "00:00 / 00:03"
        })
        openVideoEditorTab(editor, "media_editor_tab_crop")
        assertTrue("Crop frame did not show", waitOnMain(10_000) {
            editor.findViewById<CropImageView>(candidateId("mediaEditorCrop")).let { it.isShown && it.getDisplayBitmap() != null }
        })
        runOnMainWithTimeout(instrumentation, "straighten 10°") {
            val ruler = editor.findViewById<org.lineageos.glimpse.ui.views.AngleRulerView>(candidateId("mediaEditorAngleRuler"))
            ruler.currentAngle = 10f
            requireNotNull(ruler.onAngleChanged) { "ruler not wired" }.invoke(10f)
        }
        waitForBoundedUiIdle(instrumentation, device, "straighten")
        capture("video-editor-straighten")
        var angleText = ""
        runOnMainWithTimeout(instrumentation, "save") {
            angleText = editor.findViewById<TextView>(candidateId("mediaEditorAngleText")).text.toString()
            val save = editor.findViewById<View>(candidateId("mediaEditorSave"))
            check(save.isEnabled && save.performClick()) { "save not enabled after straightening" }
        }
        assertEquals("10°", angleText)
        var output: Uri? = null
        val deadline = SystemClock.uptimeMillis() + 90_000
        while (output == null && SystemClock.uptimeMillis() < deadline) {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID),
                "${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.IS_PENDING} = 0 AND " +
                    "${MediaStore.Video.Media.DISPLAY_NAME} LIKE 'Glimpse_VID_%'",
                arrayOf(startedSec.toString()),
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    output = android.content.ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                }
            }
            if (output == null) SystemClock.sleep(500)
        }
        val result = requireNotNull(output) { "No new video was saved within 90 s" }
        insertedImages += result
        val frame = exportedFrame(result)
        val corners = listOf(2 to 2, frame.width - 3 to 2, 2 to frame.height - 3, frame.width - 3 to frame.height - 3)
            .map { (x, y) -> frame.getPixel(x, y) }
        val brightness = corners.map { maxOf(Color.red(it), Color.green(it), Color.blue(it)) }
        status.append("video straighten: ${frame.width}x${frame.height} corner brightness=$brightness\n")
        // 320x240 at 10°: the largest 4:3 crop is about 263x197.
        assertTrue("Straightened size wrong: ${frame.width}x${frame.height}",
            frame.width in 248..274 && frame.height in 186..208)
        assertTrue("Empty corner in the straightened copy: $brightness", brightness.all { it > 40 })
    }

    /**
     * Round 17: 导出帧 saves the frame under the playhead as a new picture
     * (as shot, without the edits) and the editor stays open; the 1X button
     * steps to 2X and the copy plays in half the time.
     */
    @Test fun videoEditorExportsAFrameAndSpeedsUp() {
        val source = writeVideo()
        val startedSec = System.currentTimeMillis() / 1000 - 1
        val editor = launchFullscreen(videoEditorIntent(source))
        assertTrue("Video editor did not load", waitOnMain(20_000) {
            editor.findViewById<TextView>(optionalId("videoTimeLabel"))?.text?.toString() == "00:00 / 00:03"
        })
        runOnMainWithTimeout(instrumentation, "export frame") {
            check(editor.findViewById<View>(candidateId("videoExportFrameButton")).performClick()) { "导出帧 not handled" }
        }
        var frame: Uri? = null
        val frameDeadline = SystemClock.uptimeMillis() + 20_000
        while (frame == null && SystemClock.uptimeMillis() < frameDeadline) {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DATE_ADDED} >= ? AND ${MediaStore.Images.Media.IS_PENDING} = 0 AND " +
                    "${MediaStore.Images.Media.DISPLAY_NAME} LIKE 'Glimpse_FRAME_%'",
                arrayOf(startedSec.toString()),
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    frame = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                }
            }
            if (frame == null) SystemClock.sleep(300)
        }
        val still = requireNotNull(frame) { "导出帧 saved no picture within 20 s" }
        insertedImages += still
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(still).use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        status.append("video export frame: ${bounds.outWidth}x${bounds.outHeight} ${bounds.outMimeType}\n")
        assertEquals("Frame is not the full 320x240 picture", 320 to 240, bounds.outWidth to bounds.outHeight)
        assertEquals("image/jpeg", bounds.outMimeType)
        var stillOpen = false
        var speedText = ""
        var saveEnabled = false
        runOnMainWithTimeout(instrumentation, "speed 2X") {
            stillOpen = !editor.isFinishing
            val speed = editor.findViewById<TextView>(candidateId("videoSpeedButton"))
            repeat(2) { check(speed.performClick()) { "1X not handled" } }
            speedText = speed.text.toString()
            saveEnabled = editor.findViewById<View>(candidateId("mediaEditorSave")).isEnabled
        }
        assertTrue("导出帧 must keep the editor open", stillOpen)
        assertEquals("2X", speedText)
        assertTrue("保存副本 must be enabled after a speed change", saveEnabled)
        capture("video-editor-speed")
        runOnMainWithTimeout(instrumentation, "save") {
            check(editor.findViewById<View>(candidateId("mediaEditorSave")).performClick())
        }
        var output: Uri? = null
        val deadline = SystemClock.uptimeMillis() + 90_000
        while (output == null && SystemClock.uptimeMillis() < deadline) {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID),
                "${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.IS_PENDING} = 0 AND " +
                    "${MediaStore.Video.Media.DISPLAY_NAME} LIKE 'Glimpse_VID_%'",
                arrayOf(startedSec.toString()),
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    output = android.content.ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                }
            }
            if (output == null) SystemClock.sleep(500)
        }
        val result = requireNotNull(output) { "No new video was saved within 90 s" }
        insertedImages += result
        val extractor = android.media.MediaExtractor()
        try {
            extractor.setDataSource(context, result, null)
            val formats = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            val mimes = formats.map { it.getString(android.media.MediaFormat.KEY_MIME).orEmpty() }
            val video = formats[mimes.indexOfFirst { it.startsWith("video/") }]
            val durationUs = if (video.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                video.getLong(android.media.MediaFormat.KEY_DURATION)
            } else {
                -1L
            }
            status.append("video export 2X: mimes=$mimes durationUs=$durationUs\n")
            assertTrue("2X not applied: $durationUs us", durationUs in 1_200_000L..1_700_000L)
            assertTrue("A sped-up copy keeps no audio: $mimes", mimes.none { it.startsWith("audio/") })
        } finally {
            extractor.release()
        }
    }

    private fun videoEditorIntent(source: Uri): Intent =
        Intent(context, Class.forName("org.lineageos.glimpse.VideoEditorActivity"))
            .putExtra("media_uri", source)

    private fun candidateString(name: String): Int =
        Class.forName("org.lineageos.glimpse.R\$string").getField(name).getInt(null)

    /** 320 x 240, 30 fps, 3 s synthetic H.264 clip in the app cache. */
    private fun writeVideo(): Uri {
        val file = File(context.cacheDir, "split-screen-fixture.mp4")
        if (!file.exists() || file.length() == 0L) {
            SyntheticVideo.encode(
                VideoSpec("video-editor-fixture", 320, 240, 30, 90),
                file,
                SystemClock.uptimeMillis() + 120_000,
            )
        }
        return Uri.fromFile(file)
    }

    /**
     * Round 14 ②: the ID photo editor in a 25%/50% split pane. It used to
     * fall back to the single-column stack there, whose ~230dp control deck
     * is taller than a 203dp quarter pane, so the photo canvas collapsed to
     * nothing. Like the other editors it must show the photo on the left
     * (with a usable crop frame) and the controls in a scrolling column on
     * the right, with Save fully on screen.
     */
    @Test fun idPhotoEditorShowsThePhotoInEveryMultiWindowPane() {
        val media = insertMediaStorePng()
        val failures = mutableListOf<String>()
        forEachPane { pane, suffix ->
            val host = launchViewerInPane(media, pane)
            val intent = Intent(context, IdPhotoActivity::class.java)
                .putExtra(IdPhotoActivity.EXTRA_MEDIA_URI, media)
            val editor = startInTask(host, intent, IdPhotoActivity::class.java)
            requireMultiWindow(editor, "idphoto", pane)
            var observed = ""
            val ok = waitOnMain(15_000) {
                val root = editor.findViewById<View>(R.id.idPhotoRootLayout)
                val preview = editor.findViewById<View>(R.id.previewContainer)
                val crop = editor.findViewById<CropImageView>(R.id.cropImageView)
                val panel = editor.findViewById<View>(R.id.bottomControls)
                val save = editor.findViewById<View>(R.id.bottomSaveButton)
                val density = editor.resources.displayMetrics.density
                val expected = (root.width * fractionFor(root.width, density)).roundToInt()
                val saveRect = Rect()
                val saveVisible = save.isShown && save.getGlobalVisibleRect(saveRect) &&
                    saveRect.height() >= save.height - 1
                val frame = crop.getCropRect()
                val photo = crop.getImageBounds()
                val photoShown = crop.getDisplayBitmap() != null && photo.width() > 0f &&
                    photo.intersects(0f, 0f, crop.width.toFloat(), crop.height.toFloat())
                val innerHeight = root.height - root.paddingTop - root.paddingBottom
                // Round 15 ①: no floating spec badge over the crop frame; the
                // spec is a one-line caption at the top of the tools column.
                val badge = editor.findViewById<View>(R.id.specBadgeCard)
                val captionId = editor.resources.getIdentifier("specCaptionText", "id", editor.packageName)
                val caption = if (captionId != 0) editor.findViewById<TextView>(captionId) else null
                // The whole spec must be readable: one line, nothing ellipsized.
                val captionOk = caption != null && caption.isShown && caption.lineCount == 1 &&
                    caption.layout != null && caption.layout.getEllipsisCount(0) == 0 &&
                    caption.text.contains("mm") && caption.leftIn(root) >= preview.width - 3
                val badgeHidden = !badge.isShown
                observed = "root=${root.width}x${root.height} preview=${preview.width}x${preview.height} " +
                    "crop=${crop.width}x${crop.height} frame=${frame.toShortString()} " +
                    "panelLeft=${panel.leftIn(root)} panel=${panel.width}x${panel.height} " +
                    "expected=$expected save=${saveRect.toShortString()} saveVisible=$saveVisible " +
                    "photoShown=$photoShown badgeHidden=$badgeHidden caption=${caption?.text}/$captionOk"
                root.width > 0 &&
                    abs(preview.width - expected) <= tolerance(root.width) &&
                    panel.leftIn(root) >= preview.width - 3 &&
                    panel.width >= toolsFloorPx(root.width, density) &&
                    // The photo keeps the full column height ...
                    preview.height >= innerHeight - 3 &&
                    // ... and a crop frame at least 48dp tall inside the canvas.
                    frame.height() >= 48 * density && frame.top >= 0f &&
                    frame.bottom <= crop.height + 1f &&
                    photoShown && saveVisible && badgeHidden && captionOk
            }
            status.append("idphoto ${pane.label}$suffix: $observed ok=$ok\n")
            capture("split-idphoto-${pane.label}$suffix")
            if (!ok) failures += "idphoto ${pane.label}$suffix: $observed"
            finishAll()
        }
        assertTrue("ID photo editor wrong:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test fun imageEditorIsTwoColumnInEveryMultiWindowPane() {
        val source = writePng()
        val media = insertMediaStorePng()
        // Collected so every pane (and its captures) runs before failing.
        val failures = mutableListOf<String>()
        forEachPane { pane, suffix ->
            val host = launchViewerInPane(media, pane)
            // Extras only: a file:// Uri in the intent data would trip the
            // StrictMode file-URI exposure check on startActivity.
            val intent = Intent(context, ImageEditorActivity::class.java)
                .putExtra(ImageEditorActivity.EXTRA_MEDIA_URI, source)
                .putExtra(ImageEditorActivity.EXTRA_MIME_TYPE, "image/png")
            val editor = startInTask(host, intent, ImageEditorActivity::class.java)
            requireMultiWindow(editor, "image", pane)
            var observed = ""
            val split = waitOnMain(10_000) {
                val root = editor.findViewById<View>(R.id.editorRootLayout)
                val crop = editor.findViewById<View>(R.id.cropImageView)
                val deck = editor.findViewById<View>(R.id.editorBottomDeck)
                val density = editor.resources.displayMetrics.density
                val guide = (root.width * fractionFor(root.width, density)).roundToInt()
                val cropRight = crop.leftIn(root) + crop.width
                val deckLeft = deck.leftIn(root)
                // Round 11: Save stays fully on screen (docked, not scrolled
                // away) and the 0° ruler sits under the canvas, not on it.
                val save = editor.findViewById<View>(candidateId("saveButton"))
                val saveRect = Rect()
                val saveVisible = save.isShown && save.getGlobalVisibleRect(saveRect) &&
                    saveRect.height() >= save.height - 1
                val ruler = editor.findViewById<View>(candidateId("cropRulerAnchor"))
                val rulerTop = ruler.topIn(root)
                val cropBottom = crop.topIn(root) + crop.height
                val rulerClear = !ruler.isShown || cropBottom <= rulerTop + 1
                observed = "root=${root.width}x${root.height} cropRight=$cropRight deckLeft=$deckLeft " +
                    "deck=${deck.width}x${deck.height} guide=$guide save=${saveRect.toShortString()} " +
                    "saveVisible=$saveVisible cropBottom=$cropBottom rulerTop=$rulerTop " +
                    "rulerShown=${ruler.isShown}"
                root.width > 0 && deck.width > 0 &&
                    cropRight <= guide + tolerance(root.width) &&
                    deckLeft >= guide - tolerance(root.width) &&
                    deck.width >= toolsFloorPx(root.width, density) &&
                    saveVisible && rulerClear
            }
            status.append("image ${pane.label}$suffix: $observed split=$split\n")
            capture("split-image-${pane.label}$suffix")
            if (!split) failures += "split ${pane.label}$suffix: $observed"
            checkMarkupPanels(editor, "${pane.label}$suffix", failures)
            finishAll()
        }
        assertTrue("Image editor wrong:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    /**
     * Round 12, in the tools column of a split pane:
     * - the main markup panel cells are wide enough for their 48dp circles
     *   (the 涂鸦 / 图形 / 文本 circles were clipped left and right);
     * - with 图形 open, the tool switcher starts below the status bar, and
     *   ✕ / undo / redo / clear / ✓ (or their text forms) are all fully on
     *   screen, left to right.
     */
    private fun checkMarkupPanels(editor: Activity, label: String, failures: MutableList<String>) {
        val toolLabels = listOf(
            R.string.editor_markup_doodle,
            R.string.editor_markup_shapes,
            R.string.editor_markup_text,
            R.string.editor_markup_mosaic,
            R.string.editor_markup_sticker,
        ).map { editor.getString(it) }
        runOnMainWithTimeout(instrumentation, "open markup ($label)") {
            editor.findViewById<ViewGroup>(R.id.editorBottomDeck)
                .exactDescription(editor.getString(R.string.editor_tab_markup))
                ?.performClick()
        }
        var gridObserved = ""
        val gridOk = waitOnMain(5_000) {
            val deck = editor.findViewById<ViewGroup>(R.id.editorBottomDeck)
            val circle = (48 * editor.resources.displayMetrics.density).roundToInt()
            val cells = toolLabels.map { deck.exactDescription(it) }
            // Round 12 follow-up: every tool fully on screen without scrolling
            // (贴纸 needed a scroll in the OnePlus pane). The 25% phone pane
            // (~385x220dp) is too short even for compact cells and may scroll.
            val mustFit = label != "quarter-phone"
            val visible = cells.map { cell -> Rect().also { r -> cell?.getGlobalVisibleRect(r) } }
            gridObserved = cells.indices.joinToString { i ->
                cells[i]?.let { "${it.width}x${it.height}-${it.paddingLeft}-${it.paddingRight}@${visible[i].toShortString()}" }
                    ?: "missing"
            }
            cells.all { it != null && it.width - it.paddingLeft - it.paddingRight >= circle - 1 } &&
                (!mustFit || cells.indices.all { i -> visible[i].height() >= cells[i]!!.height - 1 })
        }
        status.append("markup grid $label: cells=$gridObserved ok=$gridOk\n")
        SystemClock.sleep(500) // the screenshot lagged the tab switch in round 12
        capture("split-image-$label-markup")
        if (!gridOk) failures += "markup grid $label: cells=$gridObserved"

        runOnMainWithTimeout(instrumentation, "open shapes ($label)") {
            editor.findViewById<ViewGroup>(R.id.editorBottomDeck).exactDescription(toolLabels[1])?.performClick()
        }
        var subObserved = ""
        val subOk = waitOnMain(5_000) {
            val root = editor.findViewById<View>(R.id.editorRootLayout)
            val density = editor.resources.displayMetrics.density
            val statusTop = ViewCompat.getRootWindowInsets(root)
                ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
            val switcher = editor.shownView("markupToolsScroll", "markupVerticalScroll")
            val switcherTop = switcher?.topIn(root) ?: -1
            val buttons = listOf(
                editor.shownView("subEditCloseIcon", "subEditCancelButton"),
                editor.shownView("subEditUndoButton"),
                editor.shownView("subEditRedoButton"),
                editor.shownView("subEditClearButton"),
                editor.shownView("subEditDoneIcon", "subEditDoneButton"),
            )
            val minTouch = (32 * density).roundToInt()
            val rects = buttons.map { button ->
                Rect().takeIf { r -> button != null && button.getGlobalVisibleRect(r) }
            }
            val buttonsOk = buttons.indices.all { i ->
                val b = buttons[i]
                val r = rects[i]
                b != null && r != null && r.width() >= b.width - 1 && b.width >= minTouch
            } && rects.zipWithNext().all { (a, b) -> a != null && b != null && a.left < b.left }
            subObserved = "statusTop=$statusTop switcherTop=$switcherTop buttons=" +
                buttons.indices.joinToString { i ->
                    "${buttons[i]?.width ?: "missing"}@${rects[i]?.toShortString() ?: "-"}"
                }
            switcher != null && switcherTop >= statusTop - 1 && buttonsOk
        }
        status.append("markup shapes $label: $subObserved ok=$subOk\n")
        capture("split-image-$label-markup-shapes")
        if (!subOk) failures += "markup shapes $label: $subObserved"
    }

    @Test fun viewerCapsulesAreFlatTranslucentAndCompactInMultiWindow() {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        oldOpacity = preferences.getInt(OPACITY_KEY, 100)
        preferences.edit().putInt(OPACITY_KEY, 50).commit()
        val media = insertMediaStorePng()
        fun reviewIntent() = Intent(MediaStore.ACTION_REVIEW).setDataAndType(media, "image/png")
            .setClass(context, ViewActivity::class.java)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val capsuleIds = listOf(R.id.toolboxButton, candidateId("toolboxCompressButton"), candidateId("toolboxConvertButton"))

        // Full-screen phone portrait: full capsules, but flat and translucent.
        val fullscreen = launchFullscreen(reviewIntent())
        var observed = ""
        val fullOk = waitOnMain(10_000) {
            val buttons = capsuleIds.map { fullscreen.findViewById<MaterialButton>(it) }
            observed = buttons.joinToString { "text='${it.text}' stroke=${it.strokeWidth} alpha=${it.alpha}" }
            buttons.all { it.strokeWidth == 0 && abs(it.alpha - 0.5f) < 0.01f && it.text.isNotEmpty() }
        }
        status.append("viewer fullscreen: $observed ok=$fullOk\n")
        capture("split-viewer-fullscreen")
        assertTrue("Full-screen capsules wrong: $observed", fullOk)
        finishAll()

        for (pane in panes()) {
            val viewer = launchViewerInPane(media, pane)
            requireMultiWindow(viewer, "viewer", pane)
            val ok = waitOnMain(10_000) {
                val row = viewer.findViewById<View>(candidateId("toolboxActions"))
                val sheet = viewer.findViewById<View>(R.id.bottomSheetLinearLayout)
                val buttons = capsuleIds.map { viewer.findViewById<MaterialButton>(it) }
                val rowLoc = IntArray(2).also { row.getLocationInWindow(it) }
                val sheetLoc = IntArray(2).also { sheet.getLocationInWindow(it) }
                val rowBottom = rowLoc[1] + row.height
                observed = "row=${row.visibility}/${row.height} rowBottom=$rowBottom sheetTop=${sheetLoc[1]} " +
                    buttons.joinToString { "text='${it.text}' h=${it.height} stroke=${it.strokeWidth} alpha=${it.alpha}" }
                buttons.all { it.strokeWidth == 0 && abs(it.alpha - 0.5f) < 0.01f && it.text.isEmpty() } &&
                    // Either hidden for lack of room, or above the action sheet.
                    (row.visibility != View.VISIBLE || (row.height > 0 && rowBottom <= sheetLoc[1] + 1))
            }
            status.append("viewer ${pane.label}: $observed ok=$ok\n")
            capture("split-viewer-${pane.label}")
            assertTrue("Compact capsules wrong in ${pane.label}: $observed", ok)
            finishAll()
        }
        assertEquals(50, preferences.getInt(OPACITY_KEY, 100))
        checkToolboxInShortPane(media)
    }

    /**
     * Round 12: in the OnePlus-sized top pane (~385x252dp) the 压缩 capsule
     * opened a half-height sheet that repeated its title as a section header
     * and half covered the viewer's bottom bar. It must open fully expanded,
     * titled once.
     */
    private fun checkToolboxInShortPane(media: Uri) {
        if (context.resources.displayMetrics.densityDpi != PHONE_DPI) {
            shell("wm density $PHONE_DPI")
            densityOverridden = true
        }
        try {
            device.waitForIdle(2000)
            SystemClock.sleep(1000)
            val pane = Pane("oneplus", Rect(0, 0, device.displayWidth, device.displayHeight * 31 / 100))
            val viewer = launchViewerInPane(media, pane)
            requireMultiWindow(viewer, "viewer", pane)
            var shown = false
            var windowHeight = 0
            waitOnMain(5_000) {
                shown = viewer.findViewById<View>(candidateId("toolboxCompressButton")).isShown
                shown
            }
            runOnMainWithTimeout(instrumentation, "open compress toolbox") {
                windowHeight = viewer.window.decorView.height
                val button = viewer.findViewById<View>(candidateId("toolboxCompressButton"))
                if (button.isShown) button.performClick()
            }
            if (!shown) {
                // No room for the capsule row in this pane: nothing to open.
                status.append("toolbox oneplus-phone: capsule hidden, skipped\n")
                capture("split-viewer-toolbox-oneplus-phone")
                return
            }
            val title = device.wait(Until.findObject(By.res(Pattern.compile(".*:id/toolboxTitleTextView"))), 5_000)
            SystemClock.sleep(800) // sheet settle animation
            val header = device.findObject(By.res(Pattern.compile(".*:id/compressHeader")))
            val sheet = device.findObject(By.res(Pattern.compile(".*:id/design_bottom_sheet")))
            val sheetBounds = sheet?.visibleBounds
            val observed = "title='${title?.text}' header=${header?.visibleBounds?.toShortString()} " +
                "sheet=${sheetBounds?.toShortString()} window=$windowHeight"
            status.append("toolbox oneplus-phone: $observed\n")
            capture("split-viewer-toolbox-oneplus-phone")
            assertTrue("Toolbox title missing: $observed", title != null)
            assertTrue("Toolbox repeats its title as a header: $observed", header == null)
            assertTrue(
                "Toolbox not fully expanded in a short pane: $observed",
                sheetBounds != null && sheetBounds.height() >= windowHeight * 0.8f,
            )
            device.pressBack()
        } finally {
            finishAll()
            shell("wm density reset")
            densityOverridden = false
            device.waitForIdle(2000)
        }
    }

    private fun capture(name: String) {
        device.waitForIdle(1000)
        val image = File(context.cacheDir, "$name.png")
        if (device.takeScreenshot(image)) pendingCaptures.add(image to "application/octet-stream")
        val hierarchy = File(context.cacheDir, "$name.xml")
        runCatching { device.dumpWindowHierarchy(hierarchy) }
            .onSuccess { pendingCaptures.add(hierarchy to "application/xml") }
    }

    private fun publishText(name: String, text: String) {
        val file = File(context.cacheDir, name)
        file.writeText(text)
        pendingCaptures.add(file to "text/plain")
    }

    private fun publishCaptures() {
        pendingCaptures.forEach { (file, mime) ->
            if (!file.exists()) return@forEach
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GlimpseUiTest")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@forEach
            file.inputStream().use { input ->
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            file.delete()
        }
        pendingCaptures.clear()
    }

    private companion object {
        /** Mirrors the candidate's TOOLBOX_CHIP_OPACITY_KEY (private there). */
        const val OPACITY_KEY = "toolbox_chip_opacity"

        /** 299dpi turns the 720px-wide emulator into a 385dp-wide phone (OnePlus 7T Pro). */
        const val PHONE_DPI = 299
    }
}
