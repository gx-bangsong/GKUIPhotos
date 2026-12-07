/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Short-window deck wrapping (ruling ⑥ short-window fix): a narrow
 * single-column pane caps the bottom deck at half the window, a short wide
 * pane wraps the two-column tools column into a full-height scroll — both
 * unwrap back to the original flat children everywhere else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeckScrollWrapTest {

    private lateinit var deck: LinearLayout
    private lateinit var children: List<View>

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        deck = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        children = List(3) { index ->
            View(activity).also {
                deck.addView(
                    it,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 120),
                )
            }
        }
        assertEquals(3, deck.childCount)
    }

    @Test
    fun compactModeWrapsChildrenIntoACappedScrollableColumn() {
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = true, windowHeightPx = 288,
        )

        assertTrue(DeckScrollWrap.isWrapped(deck))
        assertEquals(1, deck.childCount)
        val scroll = deck.getChildAt(0) as ScrollView
        // Cap = half the window (288 / 2); the deck's own layout params
        // stay untouched — wrap-content still measures to the capped scroll.
        assertEquals(144, (scroll.layoutParams as LinearLayout.LayoutParams).height)
        assertEquals(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            (deck.layoutParams as LinearLayout.LayoutParams).height,
        )

        val inner = scroll.getChildAt(0) as LinearLayout
        assertEquals(3, inner.childCount)
        children.forEachIndexed { i, child -> assertSame(child, inner.getChildAt(i)) }

        // Re-applying with the same window size is a no-op (resize safety).
        repeat(2) {
            DeckScrollWrap.apply(
                deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
                compact = true, windowHeightPx = 288,
            )
        }
        assertEquals(1, deck.childCount)
        assertEquals(
            144,
            (deck.getChildAt(0) as ScrollView).layoutParams
                .let { it as LinearLayout.LayoutParams }.height,
        )
    }

    @Test
    fun cappedScrollKeepsTallerDeckContentReachable() {
        // Content is 3 x 120 = 360px against a 144px cap: the overflow must
        // remain scrollable so tabs, strips and Cancel/Save stay reachable.
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = true, windowHeightPx = 288,
        )
        val scroll = deck.getChildAt(0) as ScrollView
        scroll.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(144, View.MeasureSpec.EXACTLY),
        )
        scroll.layout(0, 0, 400, 144)
        assertEquals(144, scroll.height)
        assertTrue(scroll.canScrollVertically(1))
    }

    @Test
    fun leavingCompactRestoresTheOriginalFlatDeck() {
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = true, windowHeightPx = 288,
        )
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = false, windowHeightPx = 384,
        )

        assertFalse(DeckScrollWrap.isWrapped(deck))
        assertEquals(3, deck.childCount)
        children.forEachIndexed { i, child -> assertSame(child, deck.getChildAt(i)) }
    }

    @Test
    fun twoColumnHandsTheDeckBackToTheSwitcherUntouched() {
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = true, windowHeightPx = 288,
        )
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = true, windowHeightPx = 96,
        )

        assertFalse(DeckScrollWrap.isWrapped(deck))
        assertEquals(3, deck.childCount)
        children.forEachIndexed { i, child -> assertSame(child, deck.getChildAt(i)) }
    }

    @Test
    fun twoColumnShortPaneWrapsIntoAFullHeightScrollColumn() {
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 96, scrollColumn = true,
        )

        assertTrue(DeckScrollWrap.isWrapped(deck))
        assertEquals(1, deck.childCount)
        val scroll = deck.getChildAt(0) as ScrollView
        // The switcher sizes the two-column deck exactly (0dp constraint);
        // the wrapper fills it and never touches the deck's own params.
        assertEquals(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (scroll.layoutParams as LinearLayout.LayoutParams).height,
        )
        val inner = scroll.getChildAt(0) as LinearLayout
        assertEquals(3, inner.childCount)
        children.forEachIndexed { i, child -> assertSame(child, inner.getChildAt(i)) }

        // Content is 3 x 120 = 360px against the 96px pane: the overflow
        // (tabs, strip, Cancel/Save) stays reachable by scrolling.
        scroll.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY),
        )
        scroll.layout(0, 0, 400, 96)
        assertEquals(96, scroll.height)
        assertTrue(scroll.canScrollVertically(1))

        // Re-applying with the same pane is a no-op.
        repeat(2) {
            DeckScrollWrap.apply(
                deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
                compact = false, windowHeightPx = 96, scrollColumn = true,
            )
        }
        assertEquals(1, deck.childCount)

        // Leaving the short pane hands the flat deck back to the switcher.
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 384, scrollColumn = false,
        )
        assertFalse(DeckScrollWrap.isWrapped(deck))
        assertEquals(3, deck.childCount)
        children.forEachIndexed { i, child -> assertSame(child, deck.getChildAt(i)) }
    }

    @Test
    fun shortTwoColumnPaneDocksThePinnedBarUnderTheScroll() {
        // Round 11: on a 25% phone pane Cancel/Save must stay visible
        // instead of scrolling below the fold with the tools.
        val bar = children.last()
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 96, scrollColumn = true, pinned = bar,
        )

        assertTrue(DeckScrollWrap.isWrapped(deck))
        assertEquals(2, deck.childCount)
        val scroll = deck.getChildAt(0) as ScrollView
        assertSame(bar, deck.getChildAt(1))
        assertSame(bar, DeckScrollWrap.pinnedChild(deck))
        val scrollLp = scroll.layoutParams as LinearLayout.LayoutParams
        assertEquals(0, scrollLp.height)
        assertEquals(1f, scrollLp.weight)
        val inner = scroll.getChildAt(0) as LinearLayout
        assertEquals(2, inner.childCount)
        assertSame(children[0], inner.getChildAt(0))
        assertSame(children[1], inner.getChildAt(1))

        // The bar keeps its full height at the bottom of a 200px column; the
        // scroll gets the rest and still scrolls the 240px of tools.
        deck.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
        )
        deck.layout(0, 0, 400, 200)
        assertEquals(80, scroll.height)
        assertEquals(80, bar.top)
        assertEquals(200, bar.bottom)
        assertTrue(scroll.canScrollVertically(1))

        // Re-applying is a no-op.
        repeat(2) {
            DeckScrollWrap.apply(
                deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
                compact = false, windowHeightPx = 96, scrollColumn = true, pinned = bar,
            )
        }
        assertEquals(2, deck.childCount)
        assertSame(scroll, deck.getChildAt(0))
    }

    @Test
    fun leavingTheShortPaneRestoresThePinnedBarInPlace() {
        val bar = children[1]
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 96, scrollColumn = true, pinned = bar,
        )
        // Switching to single-column compaction re-wraps without docking.
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
            compact = true, windowHeightPx = 288, pinned = bar,
        )
        assertEquals(1, deck.childCount)
        assertEquals(null, DeckScrollWrap.pinnedChild(deck))
        val inner = (deck.getChildAt(0) as ScrollView).getChildAt(0) as LinearLayout
        children.forEachIndexed { i, child -> assertSame(child, inner.getChildAt(i)) }

        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 96, scrollColumn = true, pinned = bar,
        )
        DeckScrollWrap.apply(
            deck, LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            compact = false, windowHeightPx = 384, scrollColumn = false, pinned = bar,
        )
        assertFalse(DeckScrollWrap.isWrapped(deck))
        assertEquals(3, deck.childCount)
        children.forEachIndexed { i, child -> assertSame(child, deck.getChildAt(i)) }
    }
}
