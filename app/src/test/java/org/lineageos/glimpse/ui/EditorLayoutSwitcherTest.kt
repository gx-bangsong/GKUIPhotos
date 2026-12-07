/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.constraintlayout.widget.Guideline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ui.LargeScreenLayout.EditorLayoutMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorLayoutSwitcherTest {

    private val width = 1600
    private val height = 900
    private val deckChildHeight = 200

    private lateinit var root: ConstraintLayout
    private lateinit var crop: View
    private lateinit var overlay: View
    private lateinit var deck: LinearLayout
    private lateinit var guide: Guideline

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        root = ConstraintLayout(context)

        crop = View(context).apply { id = R.id.cropImageView }
        overlay = View(context).apply { id = R.id.annotationOverlayView }
        deck = LinearLayout(context).apply {
            id = R.id.editorBottomDeck
            orientation = LinearLayout.VERTICAL
            addView(
                View(context),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    deckChildHeight,
                ),
            )
        }
        guide = Guideline(context).apply {
            id = R.id.editorSplitGuide
            // Mirrors activity_image_editor.xml: wrap_content + a percent.
            // A bare MATCH_PARENT x MATCH_PARENT guideline LP without a
            // percent leaves mVerticalDimensionFixed=false after validate(),
            // and ConstraintLayout then asks the vertical guideline widget
            // for getAnchor(TOP) — which is null (NPE at
            // applyConstraintsFromLayoutParams:1485) the first time a mode
            // is applied without a percent, i.e. SINGLE_COLUMN first.
            layoutParams = ConstraintLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                orientation = ConstraintLayout.LayoutParams.VERTICAL
                guidePercent = 0.7f
            }
        }

        // Initial single-column constraints, as in activity_image_editor.xml.
        root.addView(
            crop,
            ConstraintLayout.LayoutParams(0, 0).apply {
                startToStart = ConstraintSet.PARENT_ID
                endToEnd = ConstraintSet.PARENT_ID
                topToTop = ConstraintSet.PARENT_ID
                bottomToTop = R.id.editorBottomDeck
            },
        )
        root.addView(
            overlay,
            ConstraintLayout.LayoutParams(0, 0).apply {
                startToStart = ConstraintSet.PARENT_ID
                endToEnd = ConstraintSet.PARENT_ID
                topToTop = ConstraintSet.PARENT_ID
                bottomToTop = R.id.editorBottomDeck
            },
        )
        root.addView(
            deck,
            ConstraintLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomToBottom = ConstraintSet.PARENT_ID
            },
        )
        root.addView(guide, guide.layoutParams)
    }

    private fun layout(w: Int = width, h: Int = height) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
    }

    @Test
    fun shortLandscapePanesKeepFullHeightCanvas() {
        // Ruling ⑥ round 2: at the 800dp gate (800x360) and at the 7T Pro
        // natural pane (832x384) the split keeps the canvas at the full
        // window height — the visible-height floor the real-device check
        // asserts (image fully visible, not ~90dp above the tools deck).
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)

        layout(800, 360)
        assertEquals(0, crop.top)
        assertEquals(360, crop.height)
        assertEquals(360, crop.bottom)
        assertEquals(600, crop.width)
        assertEquals(crop.right, deck.left)
        assertEquals(200, deck.width)
        assertEquals(360, deck.height)
        assertEquals(360 - deckChildHeight, deck.getChildAt(0).top)

        layout(832, 384)
        assertEquals(0, crop.top)
        assertEquals(384, crop.height)
        assertEquals(384, crop.bottom)
        assertEquals(624, crop.width)
        assertEquals(crop.right, deck.left)
        assertEquals(208, deck.width)
        assertEquals(384, deck.height)
        assertEquals(384 - deckChildHeight, deck.getChildAt(0).top)
    }

    @Test
    fun twoColumnModeSplitsCanvasAndToolsAtTheGuide() {
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()

        // Canvas occupies the left 75%, tools the right 25%, both full height.
        assertEquals(0, crop.left)
        assertEquals(0, crop.top)
        assertEquals(height, crop.bottom)
        assertEquals(width, deck.right)
        assertEquals(0, deck.top)
        assertEquals(height, deck.bottom)
        assertEquals(crop.right, deck.left)
        assertEquals(1200, crop.width)
        assertEquals(400, deck.width)
        assertEquals(1200, overlay.right)
        assertEquals(height, overlay.height)

        // Tools column stacks its children at the bottom.
        assertEquals(
            Gravity.BOTTOM,
            deck.gravity and Gravity.VERTICAL_GRAVITY_MASK,
        )
        assertEquals(height - deckChildHeight, deck.getChildAt(0).top)
    }

    @Test
    fun singleColumnModeRestoresFullWidthCanvasOverWrapContentDeck() {
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.SINGLE_COLUMN)
        layout()

        assertEquals(0, crop.left)
        assertEquals(0, crop.top)
        assertEquals(width, crop.width)
        assertEquals(deck.top, crop.bottom)
        assertEquals(height - deckChildHeight, crop.height)
        assertEquals(width, deck.width)
        assertEquals(deckChildHeight, deck.height)
        assertEquals(height, deck.bottom)
        assertEquals(0, deck.getChildAt(0).top)
        assertEquals(
            Gravity.TOP,
            deck.gravity and Gravity.VERTICAL_GRAVITY_MASK,
        )
    }

    @Test
    fun switchingModesKeepsViewInstancesAndMarkupState() {
        crop.tag = "crop-state"
        val cropInstance = crop
        val overlayInstance = overlay
        val deckInstance = deck

        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.SINGLE_COLUMN)
        layout()
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()
        // Re-applying the current mode must not disturb anything either.
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()

        assertSame(cropInstance, root.findViewById(R.id.cropImageView))
        assertSame(overlayInstance, root.findViewById(R.id.annotationOverlayView))
        assertSame(deckInstance, root.findViewById(R.id.editorBottomDeck))
        assertEquals("crop-state", crop.tag)
        assertEquals(4, root.childCount)
        assertSame(root, deck.parent)
        // Still split correctly after the round trip.
        assertEquals(1200, crop.width)
        assertEquals(400, deck.width)
        assertEquals(height - deckChildHeight, deck.getChildAt(0).top)
    }

    @Test
    fun shortSplitScreenPanesUseScrollableTwoColumnWithFullHeightCanvas() {
        // Ruling ⑥ short-window fix: the 25%/50%-height split panes of the
        // 832x384dp reference (96dp / 192dp tall, full width) borrow the
        // large-screen / landscape two-column interface instead of squeezing
        // the canvas above a bottom deck — the photo keeps the full pane
        // height on the left, and the tools column on the right scrolls so
        // Cancel/Save stay reachable.
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)

        DeckScrollWrap.apply(
            deck, EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 96, scrollColumn = true,
        )
        measurePhase(832, 96)
        // Canvas: full pane height, left 75% at the 0.75 guide.
        assertEquals(0, crop.top)
        assertEquals(96, crop.height)
        assertEquals(96, crop.bottom)
        assertEquals(624, crop.width)
        assertEquals(crop.right, deck.left)
        assertEquals(crop.height, overlay.height)
        // Tools column: right 25%, full pane height, wrapped + scrollable.
        assertEquals(208, deck.width)
        assertEquals(96, deck.height)
        assertEquals(96, deck.bottom)
        assertTrue(deck.getChildAt(0) is ScrollView)
        val scroll = deck.getChildAt(0) as ScrollView
        assertEquals(96, scroll.height)
        assertTrue(scroll.canScrollVertically(1))

        // 50% pane: same interface, taller canvas; content still overflows.
        DeckScrollWrap.apply(
            deck, EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 192, scrollColumn = true,
        )
        measurePhase(832, 192)
        assertEquals(0, crop.top)
        assertEquals(192, crop.height)
        assertEquals(192, crop.bottom)
        assertEquals(624, crop.width)
        assertEquals(192, deck.height)
        assertTrue((deck.getChildAt(0) as ScrollView).canScrollVertically(1))

        // Growing out of the short pane unwraps back to the flat column.
        DeckScrollWrap.apply(
            deck, EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 384, scrollColumn = false,
        )
        measurePhase(832, 384)
        assertFalse(deck.getChildAt(0) is ScrollView)
        assertEquals(384, crop.height)
        assertEquals(624, crop.width)
        assertEquals(208, deck.width)
        assertEquals(deckChildHeight, deck.getChildAt(0).height)
    }

    /** layout() with the full failure stack (and tree state) in the message. */
    private fun measurePhase(w: Int, h: Int) {
        try {
            layout(w, h)
        } catch (t: Throwable) {
            val tree = (0 until root.childCount).joinToString { i ->
                val c = root.getChildAt(i)
                "${c.javaClass.simpleName}#${c.id}(lp=${c.layoutParams?.javaClass?.simpleName})"
            } +
                " | deck.children=" + (0 until deck.childCount).joinToString { i ->
                    val c = deck.getChildAt(i)
                    "${c.javaClass.simpleName}(h=${c.layoutParams?.let {
                        (it as? LinearLayout.LayoutParams)?.height
                    }})"
                }
            throw AssertionError("[phase ${w}x$h] tree=$tree :: ${t.stackTraceToString()}")
        }
    }

    private fun addRulerAnchor(rulerHeight: Int, marginBottom: Int): View {
        val ruler = View(root.context).apply { id = R.id.cropRulerAnchor }
        // Inflated anchoring from activity_image_editor.xml: under the photo,
        // bottom-aligned with the canvas.
        root.addView(
            ruler,
            ConstraintLayout.LayoutParams(0, rulerHeight).apply {
                startToStart = R.id.cropImageView
                endToEnd = R.id.cropImageView
                bottomToBottom = R.id.cropImageView
                bottomMargin = marginBottom
            },
        )
        return ruler
    }

    @Test
    fun twoColumnCanvasStopsAboveTheCropRuler() {
        // Round 11: on a 25% phone pane (411x217dp) the ruler covered the
        // bottom of the photo; the canvas now ends where the ruler begins.
        val ruler = addRulerAnchor(rulerHeight = 50, marginBottom = 16)
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN, 0.5f)
        layout(411, 217)

        assertEquals(217 - 16, ruler.bottom)
        assertEquals(ruler.top, crop.bottom)
        assertEquals(ruler.top, overlay.bottom)
        assertEquals(0, crop.top)
        assertEquals(crop.left, ruler.left)
        assertEquals(crop.right, ruler.right)
        assertEquals(crop.right, deck.left)
        assertEquals(217, deck.height)
    }

    @Test
    fun hiddenCropRulerGivesTheCanvasTheFullHeight() {
        // Outside crop the ruler is GONE and the canvas fills the column.
        val ruler = addRulerAnchor(rulerHeight = 50, marginBottom = 16)
        ruler.visibility = View.GONE
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN, 0.5f)
        layout(411, 217)

        assertEquals(0, crop.top)
        assertEquals(217, crop.bottom)
        assertEquals(217, overlay.bottom)
    }

    @Test
    fun singleColumnPutsTheRulerBackUnderTheCanvas() {
        val ruler = addRulerAnchor(rulerHeight = 50, marginBottom = 16)
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.TWO_COLUMN)
        layout()
        EditorLayoutSwitcher.apply(root, EditorLayoutMode.SINGLE_COLUMN)
        layout()

        assertEquals(deck.top, crop.bottom)
        assertEquals(crop.bottom - 16, ruler.bottom)
    }
}
