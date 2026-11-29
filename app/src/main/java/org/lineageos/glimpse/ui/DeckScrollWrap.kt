/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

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
 *   and tabs, strip, history and Cancel/Save all stay reachable by
 *   scrolling.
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
    /** Marker tag identifying a scroll wrapper created by this object. */
    private val WRAP_TAG = Any()

    fun isWrapped(deck: LinearLayout): Boolean =
        deck.childCount == 1 &&
            (deck.getChildAt(0) as? ScrollView)?.tag === WRAP_TAG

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
     */
    fun apply(
        deck: LinearLayout,
        mode: LargeScreenLayout.EditorLayoutMode,
        compact: Boolean,
        windowHeightPx: Int,
        scrollColumn: Boolean = false,
    ) {
        when {
            mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN && scrollColumn -> {
                if (!isWrapped(deck)) wrap(deck)
                // The switcher sizes the two-column deck exactly (0dp
                // constraint), so the wrapper simply fills it.
                val scroll = deck.getChildAt(0) as ScrollView
                val scrollLp = scroll.layoutParams as LinearLayout.LayoutParams
                if (scrollLp.height != LinearLayout.LayoutParams.MATCH_PARENT) {
                    scrollLp.height = LinearLayout.LayoutParams.MATCH_PARENT
                    scroll.layoutParams = scrollLp
                }
                scroll.isVerticalScrollBarEnabled = false
            }
            mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN -> unwrap(deck)
            compact && windowHeightPx > 0 -> {
                if (!isWrapped(deck)) wrap(deck)
                val cap = LargeScreenLayout.compactDeckMaxHeightPx(
                    windowHeightPx,
                    deck.paddingBottom,
                )
                val scroll = deck.getChildAt(0) as ScrollView
                val scrollLp = scroll.layoutParams as LinearLayout.LayoutParams
                if (scrollLp.height != cap) {
                    scrollLp.height = cap
                    scroll.layoutParams = scrollLp
                }
                scroll.isVerticalScrollBarEnabled = false
            }
            else -> unwrap(deck)
        }
    }

    private fun wrap(deck: LinearLayout) {
        val context = deck.context
        val scroll = ScrollView(context).apply {
            tag = WRAP_TAG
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
        // layout params (both parents are vertical LinearLayouts).
        val children = (0 until deck.childCount).map { deck.getChildAt(it) }
        children.forEach { deck.removeView(it) }
        children.forEach { inner.addView(it) }
        deck.addView(scroll)
    }

    private fun unwrap(deck: LinearLayout) {
        if (!isWrapped(deck)) return
        val scroll = deck.getChildAt(0) as ScrollView
        val inner = scroll.getChildAt(0) as LinearLayout
        deck.removeView(scroll)
        while (inner.childCount > 0) {
            val child = inner.getChildAt(0)
            inner.removeViewAt(0)
            deck.addView(child)
        }
    }
}
