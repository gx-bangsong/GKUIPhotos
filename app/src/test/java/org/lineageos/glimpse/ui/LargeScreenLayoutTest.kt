/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lineageos.glimpse.ui.LargeScreenLayout.EditorLayoutMode

class LargeScreenLayoutTest {

    @Test
    fun editorModeSplitsOnlyAtTheWidthAndHeightBreakpoints() {
        // Width gate: 800dp, so natural landscape panes keep the split.
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(799, 600))
        assertEquals(EditorLayoutMode.TWO_COLUMN, LargeScreenLayout.editorLayoutMode(800, 360))
        // 7T Pro natural landscape pane (832x384dp).
        assertEquals(EditorLayoutMode.TWO_COLUMN, LargeScreenLayout.editorLayoutMode(832, 384))
        // Fallback height gate: 230dp (GIF/ID editors keep it). A wide but
        // short window keeps their single-column editor.
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(840, 229))
        assertEquals(EditorLayoutMode.TWO_COLUMN, LargeScreenLayout.editorLayoutMode(840, 230))
        // The image editor never falls back: short wide panes borrow the
        // two-column (large-screen/landscape) interface.
        assertEquals(
            EditorLayoutMode.TWO_COLUMN,
            LargeScreenLayout.editorLayoutMode(840, 229, fallBackWhenShort = false),
        )
        assertEquals(
            EditorLayoutMode.TWO_COLUMN,
            LargeScreenLayout.editorLayoutMode(840, 230, fallBackWhenShort = false),
        )
        // Not wide enough / portrait phone stay single-column.
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(599, 900))
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(384, 852))
        assertEquals(EditorLayoutMode.TWO_COLUMN, LargeScreenLayout.editorLayoutMode(1280, 900))
        // Landscape split-screen pane (true split 1067x230): two columns, so
        // the canvas keeps the full window height instead of ~90dp above the
        // tools deck.
        assertEquals(EditorLayoutMode.TWO_COLUMN, LargeScreenLayout.editorLayoutMode(1067, 230))
    }

    @Test
    fun wideWindowGateOpensAt600dp() {
        assertFalse(LargeScreenLayout.isWideWindow(599))
        assertTrue(LargeScreenLayout.isWideWindow(600))
    }

    @Test
    fun gridSpanIsTheFloorOfTheThumbnailPitchWithoutACap() {
        // pitch = 96dp minimum thumbnail + 8dp spacing = 104dp per column
        assertEquals(5, LargeScreenLayout.gridSpanCount(600, 96, 8))
        assertEquals(12, LargeScreenLayout.gridSpanCount(1280, 96, 8))
        // Not enough width for one column: clamp up to the minimum span.
        assertEquals(4, LargeScreenLayout.gridSpanCount(100, 96, 8))
        assertEquals(4, LargeScreenLayout.gridSpanCount(0, 96, 8))
        assertEquals(4, LargeScreenLayout.gridSpanCount(-5, 96, 8))
    }

    @Test
    fun gridSpanRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException::class.java) {
            LargeScreenLayout.gridSpanCount(600, 0, 8)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LargeScreenLayout.gridSpanCount(600, 96, -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LargeScreenLayout.gridSpanCount(600, 96, 8, 0)
        }
    }

    @Test
    fun bottomSheetContentWidthCapsOnlyWhenTheWindowIsWiderThanTheCap() {
        assertEquals(640, LargeScreenLayout.bottomSheetContentWidthPx(1280, 640))
        assertEquals(500, LargeScreenLayout.bottomSheetContentWidthPx(500, 640))
        // Unmeasured window: fall back to the cap itself.
        assertEquals(640, LargeScreenLayout.bottomSheetContentWidthPx(0, 640))
        assertThrows(IllegalArgumentException::class.java) {
            LargeScreenLayout.bottomSheetContentWidthPx(500, 0)
        }
    }

    @Test
    fun splitScreenQuarterAndHalfHeightPanesBorrowTwoColumnForTheImageEditor() {
        // 25% / 50% height panes of the 832x384dp landscape reference
        // (full-width split): the image editor borrows the large-screen /
        // landscape two-column interface instead of falling back — the
        // canvas keeps the full pane height on the left, the tools column
        // on the right scrolls.
        assertEquals(
            EditorLayoutMode.TWO_COLUMN,
            LargeScreenLayout.editorLayoutMode(832, 96, fallBackWhenShort = false),
        )
        assertEquals(
            EditorLayoutMode.TWO_COLUMN,
            LargeScreenLayout.editorLayoutMode(832, 192, fallBackWhenShort = false),
        )
        // GIF/ID keep the height fallback (default).
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(832, 96))
        assertEquals(EditorLayoutMode.SINGLE_COLUMN, LargeScreenLayout.editorLayoutMode(832, 192))

        // Below the old gate height the two-column tools column scrolls so
        // the stacked tabs/strip/Cancel-Save row stays reachable.
        assertTrue(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.TWO_COLUMN, 96))
        assertTrue(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.TWO_COLUMN, 192))
        assertTrue(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.TWO_COLUMN, 229))
        assertFalse(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.TWO_COLUMN, 230))
        assertFalse(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.TWO_COLUMN, 384))
        assertFalse(LargeScreenLayout.needsScrollableColumn(EditorLayoutMode.SINGLE_COLUMN, 96))

        // Narrow windows stay single-column and compact when short (the
        // half-window canvas guard still applies there).
        assertEquals(
            EditorLayoutMode.SINGLE_COLUMN,
            LargeScreenLayout.editorLayoutMode(799, 192, fallBackWhenShort = false),
        )
        assertTrue(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.SINGLE_COLUMN, 96))
        assertTrue(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.SINGLE_COLUMN, 192))
        assertTrue(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.SINGLE_COLUMN, 229))
        assertFalse(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.SINGLE_COLUMN, 230))
        assertFalse(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.TWO_COLUMN, 96))
        // Tall single-column windows (portrait) keep the flat deck.
        assertFalse(LargeScreenLayout.needsCompactDeck(EditorLayoutMode.SINGLE_COLUMN, 852))
    }

    @Test
    fun compactDeckKeepsAtLeastHalfTheWindowAsVisibleCanvas() {
        // The canvas spans [0, windowPx - deckCap): at least half of the
        // window, which is where CropImageView fit-centers the photo.
        for (windowDp in intArrayOf(96, 192, 229)) {
            val windowPx = windowDp * 3 // density 3.0 for the bound math
            val deckCap = LargeScreenLayout.compactDeckMaxHeightPx(windowPx)
            val canvasBottom = windowPx - deckCap
            assertEquals(windowPx / 2, deckCap)
            assertTrue(deckCap in 1 until windowPx)
            assertTrue(canvasBottom >= windowPx / 2)
        }
        // Exact bounds of the reported 25%/50% panes (dp == px at mdpi).
        assertEquals(48, 96 - LargeScreenLayout.compactDeckMaxHeightPx(96))
        assertEquals(96, 192 - LargeScreenLayout.compactDeckMaxHeightPx(192))

        // Deck inset padding (nav bar) is accounted for: the deck total
        // (cap + padding) still fits into half of the window.
        val capWithPadding = LargeScreenLayout.compactDeckMaxHeightPx(288, 24)
        assertEquals(120, capWithPadding)
        assertEquals(144, capWithPadding + 24)
    }

    @Test
    fun dynamicHalfWindowCompactFiresWhenTheNaturalDeckOutgrowsThePane() {
        // Round 6: portrait split panes (~368dp tall) clear the fixed 230dp
        // gate, but the natural single-column deck (~320dp) would leave the
        // photo canvas a sliver — the dynamic trigger caps it instead.
        assertTrue(LargeScreenLayout.deckExceedsHalfWindow(320f, 368))
        assertTrue(LargeScreenLayout.deckExceedsHalfWindow(286f, 384))
        assertTrue(LargeScreenLayout.deckExceedsHalfWindow(185f, 369))
        // A deck that fits in half the window keeps the flat presentation.
        assertFalse(LargeScreenLayout.deckExceedsHalfWindow(184f, 368))
        assertFalse(LargeScreenLayout.deckExceedsHalfWindow(184f, 369))
        // Unmeasured deck (0dp) or an empty window never triggers the cap.
        assertFalse(LargeScreenLayout.deckExceedsHalfWindow(0f, 368))
        assertFalse(LargeScreenLayout.deckExceedsHalfWindow(320f, 0))
    }
}
