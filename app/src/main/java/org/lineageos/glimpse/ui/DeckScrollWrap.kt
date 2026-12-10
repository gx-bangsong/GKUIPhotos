/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Scroll wrapping for the editor deck (ruling ⑥ short-window fix).
 *
 * Two roles:
 * - **Single-column compact** ([LargeScreenLayout.needsCompactDeck]): on a
 *   narrow short window the wrap-content deck — contextual strip + category
 *   tabs + Cancel/Save bar — is taller than the whole window, so the canvas
 *   above it collapses. [apply] wraps the deck's children into a single
 *   [ScrollView] capped at [LargeScreenLayout.compactDeckMaxHeightPx] (at
 *   most half the window), and the canvas always keeps >= half the window.
 * - **Two-column scroll column** ([LargeScreenLayout.needsScrollableColumn]):
 *   on a 25%/50%-height split pane (832x96dp / 832x192dp of the 832x384dp
 *   landscape reference) the image editor borrows the large-screen /
 *   landscape two-column interface. The stacked right column is taller than
 *   the pane, so [apply] wraps it into a full-height [ScrollView] — the
 *   switcher's 0dp constraint sizes the deck, the wrapper just fills it —
 *   and tabs, strip and history stay reachable by scrolling. Round 11: the
 *   optional `pinned` child (the Cancel/Save bar) stays outside the scroll,
 *   docked under it, so saving never needs a scroll on a 25% phone pane.
 *
 * `ScrollView` measures its child with `MeasureSpec.UNSPECIFIED` (AOSP
 * `measureChildWithMargins`), so the natural content height overflows any
 * cap and scrolls. Whenever the window is tall enough the wrapper is
 * removed and the original flat deck children are restored in their
 * original order, so the normal presentations are pixel-identical to the
 * unwrapped tree. Deck layout params are never touched: the switcher owns
 * them (wrap-content single, full-height two).
 */
object DeckScrollWrap {
    /**
     * Tag of a scroll wrapper created by this object: remembers the child
     * docked under the scroll and its original index (null when none).
     */
    private class WrapState(val pinned: View?, val pinnedIndex: Int)

    private fun stateOf(deck: LinearLayout): WrapState? =
        (deck.getChildAt(0) as? ScrollView)?.tag as? WrapState

    fun isWrapped(deck: LinearLayout): Boolean = stateOf(deck) != null

    /** The child currently docked below the scroll, or null. */
    fun pinnedChild(deck: LinearLayout): View? = stateOf(deck)?.pinned

    /**
     * Wrap [deck] for a short window or restore the original flat deck.
     *
     * @param mode current editor mode; two-column wraps only while
     *   [scrollColumn] is set (short pane) and otherwise leaves the deck
     *   geometry to [EditorLayoutSwitcher].
     * @param compact whether [LargeScreenLayout.needsCompactDeck] selected
     *   compaction for this window (single-column only).
     * @param windowHeightPx actual root/window height in px (0 before the
     *   first layout; compaction is skipped until a real height exists).
     * @param scrollColumn whether [LargeScreenLayout.needsScrollableColumn]
     *   selected a full-height scroll column for a short two-column pane.
     * @param pinned deck child kept outside the two-column scroll column,
     *   docked under it (the Cancel/Save bar). Ignored by single-column
     *   compaction, whose half-window cap already covers every child.
     */
    fun apply(
        deck: LinearLayout,
        mode: LargeScreenLayout.EditorLayoutMode,
        compact: Boolean,
        windowHeightPx: Int,
        scrollColumn: Boolean = false,
        pinned: View? = null,
    ) {
        when {
            mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN && scrollColumn -> {
                // Only a real deck child can be docked; anything else would
                // re-wrap on every layout pass.
                val inner = (deck.getChildAt(0) as? ScrollView)?.takeIf { isWrapped(deck) }?.getChildAt(0)
                val wanted = pinned?.takeIf { it.parent === deck || (inner != null && it.parent === inner) }
                if (isWrapped(deck) && pinnedChild(deck) !== wanted) unwrap(deck)
                if (!isWrapped(deck)) wrap(deck, wanted)
                val docked = pinnedChild(deck) != null
                // The switcher sizes the two-column deck exactly (0dp
                // constraint): the wrapper takes what the docked bar leaves
                // (weight 1), or the whole column without one.
                val scroll = deck.getChildAt(0) as ScrollView
                val scrollLp = scroll.layoutParams as LinearLayout.LayoutParams
                val height = if (docked) 0 else LinearLayout.LayoutParams.MATCH_PARENT
                val weight = if (docked) 1f else 0f
                if (scrollLp.height != height || scrollLp.weight != weight) {
                    scrollLp.height = height
                    scrollLp.weight = weight
                    scroll.layoutParams = scrollLp
                }
                scroll.isVerticalScrollBarEnabled = false
            }
            mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN -> unwrap(deck)
            compact && windowHeightPx > 0 -> {
                if (isWrapped(deck) && pinnedChild(deck) != null) unwrap(deck)
                if (!isWrapped(deck)) wrap(deck, null)
                val cap = LargeScreenLayout.compactDeckMaxHeightPx(
                    windowHeightPx,
                    deck.paddingBottom,
                )
                val scroll = deck.getChildAt(0) as ScrollView
                val scrollLp = scroll.layoutParams as LinearLayout.LayoutParams
                if (scrollLp.height != cap || scrollLp.weight != 0f) {
                    scrollLp.height = cap
                    scrollLp.weight = 0f
                    scroll.layoutParams = scrollLp
                }
                scroll.isVerticalScrollBarEnabled = false
            }
            else -> unwrap(deck)
        }
    }

    private fun wrap(deck: LinearLayout, pinned: View?) {
        val context = deck.context
        val children = (0 until deck.childCount).map { deck.getChildAt(it) }
        val pinnedIndex = pinned?.let { children.indexOf(it) } ?: -1
        val dock = pinned?.takeIf { pinnedIndex >= 0 }
        val scroll = ScrollView(context).apply {
            tag = WrapState(dock, pinnedIndex)
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT,
            )
        }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        scroll.addView(inner)

        // Move every deck child into the inner column, preserving order and
        // layout params (both parents are vertical LinearLayouts); a pinned
        // child stays in the deck, docked after the scroll.
        children.forEach { deck.removeView(it) }
        children.filter { it !== dock }.forEach { inner.addView(it) }
        deck.addView(scroll)
        dock?.let { deck.addView(it) }
    }

    private fun unwrap(deck: LinearLayout) {
        val state = stateOf(deck) ?: return
        val scroll = deck.getChildAt(0) as ScrollView
        val inner = scroll.getChildAt(0) as LinearLayout
        deck.removeView(scroll)
        state.pinned?.let { deck.removeView(it) }
        while (inner.childCount > 0) {
            val child = inner.getChildAt(0)
            inner.removeViewAt(0)
            deck.addView(child)
        }
        state.pinned?.let { deck.addView(it, state.pinnedIndex.coerceIn(0, deck.childCount)) }
    }
}
