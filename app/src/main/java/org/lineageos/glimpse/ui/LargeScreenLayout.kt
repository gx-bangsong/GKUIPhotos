/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

/**
 * Large-screen breakpoints and layout math (ruling ⑥).
 *
 * Tiers are defined by the app's available window width in dp:
 * - < 600dp: keep the existing single-column behavior.
 * - 600–799dp: the editor stays single-column; only the album grid gains
 *   columns from the available content width.
 * - >= 800dp: the editor splits canvas (~75%) and tools (~25%).
 *
 * Height only gates the fallback for the GIF/ID editors: below 230dp they
 * keep the single-column layout. The image editor never falls back — a
 * short, wide pane (25%/50% split-screen) borrows the same two-column
 * interface as large screens and landscape, with the tools column made
 * scrollable ([needsScrollableColumn]) so Cancel/Save stay reachable.
 *
 * Split-screen (round 10): whenever the activity is in multi-window mode
 * the GIF and image editors are two-column regardless of the pane size —
 * landscape top/bottom, landscape left/right and portrait top/bottom
 * 25%/50% panes all keep the canvas left (~75%) and tools right (~25%).
 *
 * This object is pure Kotlin (no Android view dependencies) so the
 * breakpoint and span math can be unit-tested on the JVM.
 */
object LargeScreenLayout {
    /** Window width below which the existing single-column layout is kept. */
    const val COMPACT_MAX_WIDTH_DP = 600

    /**
     * Window width at or above which the editor may use two columns.
     * 800dp so natural landscape panes like 832x384dp keep the split.
     */
    const val TWO_COLUMN_MIN_WIDTH_DP = 800

    /**
     * Fallback height gate: below this a wide-but-short window falls back
     * to single-column (GIF/ID editors). The image editor instead keeps two
     * columns and scrolls its tools column — see [needsScrollableColumn].
     */
    const val TWO_COLUMN_MIN_HEIGHT_DP = 230

    /** Preferred canvas share of a two-column editor (tools get the rest). */
    const val CANVAS_FRACTION = 0.75f

    /**
     * The canvas never shrinks below this share to widen the tools column.
     * Round 12: the 200dp tools column wins over a half-width canvas (a
     * 385dp phone pane gets a 200dp column and a ~185dp canvas); this floor
     * only kicks in below ~333dp, e.g. portrait left/right panes.
     */
    const val CANVAS_MIN_FRACTION = 0.5f

    /**
     * Minimum tools-column width in dp (round 10 follow-up). 25% of a
     * split-screen pane can be ~100dp, which crushed the right column; the
     * column now keeps at least this width (natural 832dp landscape is
     * unchanged: 25% = 208dp >= 200dp).
     */
    const val TOOLS_COLUMN_MIN_WIDTH_DP = 200

    /**
     * Round 12: below this tools-column width the bottom row of an open
     * markup tool drops its text buttons for ✕ / ✓ icons, so ✕, undo, redo,
     * clear and ✓ fit in one row.
     */
    const val SUB_EDIT_TEXT_BAR_MIN_WIDTH_DP = 320

    /**
     * True when a weighted control row must stack vertically: the sum of its
     * children's measured natural widths exceeds the available width. An
     * unmeasured row (no children or width <= 0) keeps the inflated layout.
     */
    fun shouldStackControlRow(naturalWidthsPx: List<Int>, availableWidthPx: Int): Boolean =
        availableWidthPx > 0 && naturalWidthsPx.isNotEmpty() && naturalWidthsPx.sum() > availableWidthPx

    /**
     * Canvas share of the window width for the two-column editors: 75% when
     * the remaining 25% is at least [TOOLS_COLUMN_MIN_WIDTH_DP], otherwise
     * whatever leaves the tools column that minimum — but never below
     * [CANVAS_MIN_FRACTION]. 832dp -> 0.75, 385dp -> ~0.48, 208dp -> 0.4.
     */
    fun canvasFraction(availableWidthDp: Int): Float {
        if (availableWidthDp <= 0) return CANVAS_FRACTION
        val toolsDp = maxOf(availableWidthDp * (1f - CANVAS_FRACTION), TOOLS_COLUMN_MIN_WIDTH_DP.toFloat())
        return (1f - toolsDp / availableWidthDp).coerceIn(CANVAS_MIN_FRACTION, CANVAS_FRACTION)
    }

    /**
     * Whether the open-markup-tool bottom row uses icons only (round 12):
     * only in a two-column tools column narrower than
     * [SUB_EDIT_TEXT_BAR_MIN_WIDTH_DP]; full-screen phones and wide columns
     * keep "关闭" / "完成".
     */
    fun compactSubEditBar(mode: EditorLayoutMode, toolsColumnWidthDp: Int): Boolean =
        false && mode == EditorLayoutMode.TWO_COLUMN && toolsColumnWidthDp in 1 until SUB_EDIT_TEXT_BAR_MIN_WIDTH_DP

    /** Maximum width for bottom sheets on wide windows (kept bottom-anchored). */
    const val BOTTOM_SHEET_MAX_WIDTH_DP = 640

    /** Minimum visible thumbnail width for the album grid, in dp. */
    const val GRID_MIN_THUMBNAIL_DP = 96

    /** Minimum album-grid columns (preserves the phone layout). */
    const val GRID_MIN_SPAN = 4

    enum class EditorLayoutMode {
        SINGLE_COLUMN,
        TWO_COLUMN,
    }

    /**
     * Editor mode for the given available window size in dp.
     *
     * @param fallBackWhenShort when true (GIF/ID editors) a wide-but-short
     *   window (< [TWO_COLUMN_MIN_HEIGHT_DP]) falls back to single-column.
     *   The image editor passes false: 25%/50% split-screen panes borrow the
     *   large-screen/landscape two-column interface instead, with a
     *   scrollable tools column ([needsScrollableColumn]).
     * @param inMultiWindow true while the activity is in split-screen /
     *   multi-window mode: the split always selects two columns, whatever
     *   the pane width or height (round 10).
     */
    fun editorLayoutMode(
        availableWidthDp: Int,
        availableHeightDp: Int,
        fallBackWhenShort: Boolean = true,
        inMultiWindow: Boolean = false,
    ): EditorLayoutMode =
        if (inMultiWindow) {
            // Round 10: every split-screen pane (landscape top/bottom,
            // landscape left/right, portrait top/bottom; 25% or 50%) keeps
            // the canvas-left / tools-right interface regardless of width.
            EditorLayoutMode.TWO_COLUMN
        } else if (availableWidthDp >= TWO_COLUMN_MIN_WIDTH_DP &&
            (!fallBackWhenShort || availableHeightDp >= TWO_COLUMN_MIN_HEIGHT_DP)
        ) {
            EditorLayoutMode.TWO_COLUMN
        } else {
            EditorLayoutMode.SINGLE_COLUMN
        }

    /**
     * True when the two-column tools column must scroll: the pane is
     * shorter than [TWO_COLUMN_MIN_HEIGHT_DP], so the stacked column
     * (tabs + strip + history + Cancel/Save) no longer fits and would
     * otherwise clip the bottom row off the window. Split-screen panes
     * ([inMultiWindow]) always scroll: their tools column can be as narrow
     * as ~100dp, where the stacked rows wrap taller than the pane.
     */
    fun needsScrollableColumn(
        mode: EditorLayoutMode,
        availableHeightDp: Int,
        inMultiWindow: Boolean = false,
    ): Boolean =
        mode == EditorLayoutMode.TWO_COLUMN &&
            (inMultiWindow || availableHeightDp < TWO_COLUMN_MIN_HEIGHT_DP)

    /**
     * True when the single-column deck must be compacted so a short window
     * keeps a clearly visible photo canvas (ruling ⑥ short-window fix).
     *
     * Wide short panes now borrow the two-column UI and are never
     * single-column, so this only applies to narrow windows: below the
     * fallback height the wrap-content deck — strip + tabs + action bar —
     * is taller than the window and would otherwise squeeze the canvas
     * (and the photo in it) to zero height.
     */
    fun needsCompactDeck(mode: EditorLayoutMode, availableHeightDp: Int): Boolean =
        mode == EditorLayoutMode.SINGLE_COLUMN &&
            availableHeightDp < TWO_COLUMN_MIN_HEIGHT_DP

    /**
     * Dynamic half-window compact trigger (round 6): true when the deck's
     * natural (uncapped) height takes more than half the window even though
     * the pane clears the fixed [TWO_COLUMN_MIN_HEIGHT_DP] gate.
     *
     * Portrait split panes around 360dp tall are the motivating case: the
     * natural single-column deck (strip + tabs + action bar) measures ~300dp,
     * which passes the 230dp gate yet leaves the photo canvas a ~40dp sliver
     * under the status bar. Capping the deck at [compactDeckMaxHeightPx]
     * (half the window) restores a canvas the same size as the deck.
     * `deckNaturalDp` of 0 (not measured yet) never triggers the cap.
     */
    fun deckExceedsHalfWindow(deckNaturalDp: Float, availableHeightDp: Int): Boolean =
        availableHeightDp > 0 && deckNaturalDp > 0f &&
            deckNaturalDp * 2 > availableHeightDp

    /**
     * Height cap in px for the compacted bottom deck: the deck (including
     * its inset padding) may take at most half of the window, so the canvas
     * above it always keeps >= half of the window height visible — the area
     * where CropImageView fit-centers the photo. With no inset padding this
     * is exactly `windowHeightPx / 2`: 832x96dp -> deck 48dp / canvas 48dp,
     * 832x192dp -> deck 96dp / canvas 96dp.
     */
    fun compactDeckMaxHeightPx(windowHeightPx: Int, deckPaddingPx: Int = 0): Int {
        if (windowHeightPx <= 0) return 0
        return (windowHeightPx - 2 * deckPaddingPx).coerceAtLeast(0) / 2
    }

    /**
     * Height below which the viewer's floating toolbox capsules switch to
     * their compact (icon-only) form outside split-screen. 360dp keeps the
     * full capsules on a regular landscape phone (e.g. 832x384dp).
     */
    const val CAPSULE_COMPACT_MAX_HEIGHT_DP = 360

    /** Width below which the floating toolbox capsules switch to compact. */
    const val CAPSULE_COMPACT_MAX_WIDTH_DP = 360

    /**
     * True when the viewer's floating toolbox capsules (工具箱/压缩/转换)
     * should use the compact icon-only form: every split-screen pane, and
     * any window that is short or narrow on its own (round 10).
     */
    fun compactToolboxCapsules(
        availableWidthDp: Int,
        availableHeightDp: Int,
        inMultiWindow: Boolean,
    ): Boolean =
        inMultiWindow ||
            (availableHeightDp in 1 until CAPSULE_COMPACT_MAX_HEIGHT_DP) ||
            (availableWidthDp in 1 until CAPSULE_COMPACT_MAX_WIDTH_DP)

    /**
     * True when the capsule row fits between the top app bar and the bottom
     * action sheet: `windowHeightPx - topBarPx - bottomSheetPx - gapPx`
     * must hold the row. A 25% landscape pane (~96dp) has no such room, so
     * the row is hidden there — the overflow menu keeps the toolbox entry.
     */
    fun toolboxCapsulesFit(
        windowHeightPx: Int,
        topBarPx: Int,
        bottomSheetPx: Int,
        rowHeightPx: Int,
        gapPx: Int,
    ): Boolean {
        if (windowHeightPx <= 0 || rowHeightPx <= 0) return true
        return windowHeightPx - topBarPx - bottomSheetPx - gapPx >= rowHeightPx
    }

    /** True when the window is wide enough for the capped bottom-sheet treatment. */
    fun isWideWindow(availableWidthDp: Int): Boolean = availableWidthDp >= COMPACT_MAX_WIDTH_DP

    /**
     * Album-grid column count from the available content width.
     *
     * Each column needs at least [minThumbnailWidthPx] of visible thumbnail
     * plus [spacingPx] of inter-item spacing, so the count is
     * `availableWidthPx / (minThumbnailWidthPx + spacingPx)` (floor),
     * clamped up to [minSpan]. No device size is hardcoded.
     */
    fun gridSpanCount(
        availableWidthPx: Int,
        minThumbnailWidthPx: Int,
        spacingPx: Int,
        minSpan: Int = GRID_MIN_SPAN,
    ): Int {
        require(minThumbnailWidthPx > 0) { "minThumbnailWidthPx must be positive" }
        require(spacingPx >= 0) { "spacingPx must not be negative" }
        require(minSpan >= 1) { "minSpan must be at least 1" }
        if (availableWidthPx <= 0) return minSpan
        val cell = minThumbnailWidthPx + spacingPx
        val columns = availableWidthPx / cell
        return columns.coerceAtLeast(minSpan)
    }

    /**
     * Bottom-sheet content width in px: the full window width on narrow
     * windows, capped at [maxWidthPx] on wide ones.
     */
    fun bottomSheetContentWidthPx(windowWidthPx: Int, maxWidthPx: Int): Int {
        require(maxWidthPx > 0) { "maxWidthPx must be positive" }
        if (windowWidthPx <= 0) return maxWidthPx
        return minOf(windowWidthPx, maxWidthPx)
    }
}
