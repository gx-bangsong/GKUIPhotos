/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 7: the two-column markup grid must receive taps through the real
 * w800dp layout tree — inflate the actual XML, apply the actual
 * [EditorLayoutSwitcher] constraints, mirror the activity's markup wiring
 * (row moved into `markupVerticalScroll`, strips flexed), build the
 * 3-per-row cells exactly like `updateMarkupToolButtons`, then dispatch
 * real MotionEvents at each cell centre through the root. A failure here
 * means some view in the tree overlaps or swallows the grid's touches —
 * the reported "工具点不了" defect.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w800dp")
class MarkupGridTapTest {

    @Test
    fun twoColumnMarkupCellsReceiveTapsThroughTheRealLayoutTree() {
        val app = RuntimeEnvironment.getApplication()
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse_MediaViewer)
        val root = LayoutInflater.from(context)
            .inflate(R.layout.activity_image_editor, null)
            as androidx.constraintlayout.widget.ConstraintLayout

        // Real two-column constraints (guide at 0.75, crop/overlay end to
        // guide, deck full height) — the same call the activity makes.
        EditorLayoutSwitcher.apply(root, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN)

        val stripContainer = root.findViewById<FrameLayout>(R.id.contextualStripContainer)
        val stripCrop = root.findViewById<View>(R.id.stripCrop)
        val stripAdjust = root.findViewById<View>(R.id.stripAdjust)
        val stripFilters = root.findViewById<View>(R.id.stripFilters)
        val stripMarkup = root.findViewById<LinearLayout>(R.id.stripMarkup)
        val stripTools = root.findViewById<View>(R.id.stripTools)
        val vScroll = root.findViewById<ScrollView>(R.id.markupVerticalScroll)
        val hScroll = root.findViewById<HorizontalScrollView>(R.id.markupToolsScroll)
        val row = root.findViewById<LinearLayout>(R.id.markupToolsRow)

        // Mirror applyDeckPresentation(TWO_COLUMN): the strip container
        // flexes between the tab row and the action bar, the active strip
        // fills it, and the markup row moves into the vertical scroll.
        (stripContainer.layoutParams as LinearLayout.LayoutParams).apply {
            height = 0
            weight = 1f
            stripContainer.layoutParams = this
        }
        (stripMarkup.layoutParams as FrameLayout.LayoutParams).apply {
            height = FrameLayout.LayoutParams.MATCH_PARENT
            stripMarkup.layoutParams = this
        }
        stripCrop.visibility = View.GONE
        stripAdjust.visibility = View.GONE
        stripFilters.visibility = View.GONE
        stripTools.visibility = View.GONE
        stripMarkup.visibility = View.VISIBLE
        DeckPanelOps.placeChild(vScroll, row, 0)
        hScroll.visibility = View.GONE
        vScroll.visibility = View.VISIBLE
        row.orientation = LinearLayout.VERTICAL

        // Build the grid like updateMarkupToolButtons' two-column branch:
        // rows of three equal-third cells with a 48dp circle and a label.
        val density = context.resources.displayMetrics.density
        val circle = (48 * density).toInt()
        val clicked = mutableSetOf<Int>()
        val downSeen = mutableMapOf<Int, Boolean>()
        row.removeAllViews()
        (0..4).toList().chunked(3).forEach { chunk ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            chunk.forEach { tool ->
                // View.onTouchEvent posts performClick through View.post, which
                // queues forever on a windowless (detached) view — run it inline
                // so the click reflects the real dispatch outcome.
                val cell = object : LinearLayout(context) {
                    override fun post(action: Runnable): Boolean {
                        action.run()
                        return true
                    }
                }.apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    minimumWidth = (56 * density).toInt()
                    minimumHeight = (48 * density).toInt()
                    isClickable = true
                    isFocusable = true
                    tag = tool
                    setOnClickListener { clicked += tool }
                    setOnTouchListener { _, e ->
                        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                            downSeen[tool] = true
                        }
                        false
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f,
                    )
                }
                cell.addView(
                    View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(circle, circle)
                    },
                )
                cell.addView(
                    TextView(context).apply {
                        text = "tool-$tool"
                        textSize = 11f
                    },
                )
                rowLayout.addView(cell)
            }
            row.addView(rowLayout)
        }

        // Lay out at the 832x384dp reference (density 1 in this config).
        root.measure(
            View.MeasureSpec.makeMeasureSpec(832, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(384, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 832, 384)

        // The grid viewport must actually exist before tapping.
        assertTrue("markupVerticalScroll has no height", vScroll.height > 0)
        assertTrue("markup row not in the scroll host", row.parent === vScroll)

        val cells = (0 until row.childCount).flatMap { r ->
            val rowLayout = row.getChildAt(r) as LinearLayout
            (0 until rowLayout.childCount).map { rowLayout.getChildAt(it) }
        }
        assertEquals("expected five tool cells", 5, cells.size)

        // Every cell centre must sit inside both the scroll host and the
        // root — a cell outside its scroll viewport is visible (clipped
        // children off) but can never receive a touch.
        val scrollLoc = offsetIn(root, vScroll)
        cells.forEach { cell ->
            assertTrue("cell not laid out", cell.width > 0 && cell.height > 0)
            val loc = offsetIn(root, cell)
            assertTrue(
                "cell#$cell outside the scroll viewport",
                loc[0] >= scrollLoc[0] - 1 &&
                    loc[1] >= scrollLoc[1] - 1 &&
                    loc[0] + cell.width <= scrollLoc[0] + vScroll.width + 1 &&
                    loc[1] + cell.height <= scrollLoc[1] + vScroll.height + 1,
            )
        }

        // Dispatch real taps through the ROOT so z-order, hit-testing and
        // every intermediate ViewGroup decide who receives the event —
        // exactly what happens on device.
        cells.forEach { cell ->
            val before = clicked.size
            tapThrough(root, cell)
            val tool = cell.tag as Int
            if (clicked.size == before) {
                // CI prints only `Class at file:line` — smuggle the diagnostic
                // through a forged top-frame file name so the console shows it.
                val loc = offsetIn(root, cell)
                val lx = loc[0] + cell.width / 2f
                val ly = loc[1] + cell.height / 2f
                val leaf = hitLeaf(root, lx, ly)
                val leafNm = leaf.javaClass.simpleName + "/" + runCatching {
                    context.resources.getResourceEntryName(leaf.id)
                }.getOrDefault("-")
                val diag = "sw tool=$tool down=${downSeen[tool] == true}" +
                    " leaf=$leafNm tap=$lx,$ly clickable=${cell.isClickable}" +
                    " root=${root.width}x${root.height}"
                val safe = diag.replace(Regex("[^A-Za-z0-9._,=;:$-]"), "_").take(160)
                val forged = AssertionError(safe)
                forged.stackTrace = arrayOf(StackTraceElement("diag", "x", "$safe.kt", 1))
                throw forged
            }
        }
        assertEquals("not all tools received taps", setOf(0, 1, 2, 3, 4), clicked)
    }

    /** Deepest view whose bounds contain (x, y), mirroring ViewGroup hit-testing. */
    private fun hitLeaf(root: View, x: Float, y: Float): View {
        var v = root
        var lx = x
        var ly = y
        while (v is ViewGroup) {
            val g = v
            var next: View? = null
            for (i in g.childCount - 1 downTo 0) {
                val c = g.getChildAt(i)
                if (c.visibility == View.GONE) continue
                val cx = lx - c.left + g.scrollX
                val cy = ly - c.top + g.scrollY
                if (cx >= 0 && cx < c.width && cy >= 0 && cy < c.height) {
                    next = c
                    lx = cx
                    ly = cy
                    break
                }
            }
            if (next == null) break
            v = next
        }
        return v
    }

    /** Accumulated child offsets up to (but excluding) [root]. */
    private fun offsetIn(root: View, target: View): IntArray {
        var x = 0
        var y = 0
        var v: View? = target
        while (v != null && v !== root) {
            x += v.left - v.scrollX
            y += v.top - v.scrollY
            v = v.parent as? View
        }
        return intArrayOf(x, y)
    }

    private fun tapThrough(root: View, target: View) {
        val loc = offsetIn(root, target)
        val x = loc[0] + target.width / 2f
        val y = loc[1] + target.height / 2f
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x, y, 0)
        try {
            root.dispatchTouchEvent(down)
            root.dispatchTouchEvent(up)
        } finally {
            down.recycle()
            up.recycle()
        }
    }
}
