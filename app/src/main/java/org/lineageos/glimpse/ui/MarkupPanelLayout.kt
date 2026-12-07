/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible

/**
 * Markup panel arrangement in the image editor (round 12, see GLOSSARY.md for
 * 工具列 / 标记工具 / 工具选项).
 *
 * - Main markup panel in the tools column: the five markup tools sit in a
 *   [GRID_COLUMNS]-wide grid; a short last row keeps the columns.
 * - With a markup tool open, the tools switch in one horizontally scrolling
 *   row; below it come the tool option pill and the options themselves, all
 *   in the scrolling tools column (no nested fixed-height viewport).
 * - Two-column puts the status-bar inset on the whole tools column, so the
 *   column content never slides under the status bar when the category icon
 *   row is hidden.
 *
 * Pure view plumbing so JVM tests can drive the real layout tree.
 */
object MarkupPanelLayout {
    /** Main markup panel grid width in the tools column (2 x 3 for five tools). */
    const val GRID_COLUMNS = 2

    /** Height of a [GridCell.COMPACT] grid cell: small circle with the label beside it. */
    const val COMPACT_CELL_HEIGHT_DP = 36

    /** Main markup panel grid cell style. */
    enum class GridCell {
        /** 48dp circle with the label under it. */
        REGULAR,

        /** [COMPACT_CELL_HEIGHT_DP]-tall row: small circle, label beside it. */
        COMPACT,
    }

    /**
     * Cell style for the main markup panel grid: regular cells when all rows
     * fit in [availableHeightPx] (tools column height left between the
     * category icon row and the bottom bar), otherwise compact cells so a
     * short split pane (OnePlus 7T Pro top pane, ~385x253dp) shows every tool
     * without scrolling. Unmeasured (<= 0) keeps regular cells.
     */
    fun gridCell(
        availableHeightPx: Int,
        itemCount: Int,
        regularCellHeightPx: Int,
        columns: Int = GRID_COLUMNS,
    ): GridCell {
        if (availableHeightPx <= 0 || itemCount <= 0) return GridCell.REGULAR
        val rows = (itemCount + columns - 1) / columns
        return if (rows * regularCellHeightPx <= availableHeightPx) GridCell.REGULAR else GridCell.COMPACT
    }

    /** Whether the markup tools show as the main-panel grid (vs. one scrolling row). */
    fun usesGrid(twoColumn: Boolean, subEditing: Boolean): Boolean = twoColumn && !subEditing

    /**
     * Lay [items] out in rows of [columns] equal cells inside [container].
     * A short last row is padded with empty cells so its items stay under the
     * columns above (贴纸 under 涂鸦 / 文本) instead of stretching or centring.
     */
    fun fillGrid(container: LinearLayout, items: List<View>, columns: Int = GRID_COLUMNS) {
        require(columns > 0)
        container.removeAllViews()
        items.forEach { (it.parent as? ViewGroup)?.removeView(it) }
        items.chunked(columns).forEach { chunk ->
            val row = LinearLayout(container.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            chunk.forEach { item ->
                row.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            repeat(columns - chunk.size) {
                row.addView(View(container.context), LinearLayout.LayoutParams(0, 0, 1f))
            }
            container.addView(row)
        }
    }

    /** The markup views [applyOrder] arranges (ids from activity_image_editor.xml). */
    class Views(
        /** `stripMarkup`. */
        val strip: LinearLayout,
        /** `markupToolsScroll`: horizontal host of the tools row. */
        val toolsScroll: ViewGroup,
        /** `markupToolsRow`: the five markup tools. */
        val toolsRow: LinearLayout,
        /** `markupVerticalScroll`: vertical host of the main-panel grid. */
        val verticalScroll: ViewGroup,
        /** `markupSubtoolsScroll`: the tool option pill. */
        val subtoolsScroll: View,
        /** `markupOptionsScroll`: the options of the selected tool option. */
        val optionsScroll: View,
        /** `markupHistoryBar`: single-column bar that holds the pill. */
        val historyBar: LinearLayout,
    )

    /**
     * Place the markup views for the current layout.
     *
     * @param subEditing whether a markup tool is open.
     * @param fixedOptionsHeightPx single-column options viewport height (the
     *   bottom deck must not resize the photo while options change).
     * @param subtoolsHeightPx height of the tool option pill row.
     */
    fun applyOrder(
        views: Views,
        twoColumn: Boolean,
        subEditing: Boolean,
        fixedOptionsHeightPx: Int,
        subtoolsHeightPx: Int,
    ) {
        val grid = usesGrid(twoColumn, subEditing)
        val host = if (grid) views.verticalScroll else views.toolsScroll
        DeckPanelOps.placeChild(host, views.toolsRow, 0)
        val rowWidth = if (grid) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        val rowLp = views.toolsRow.layoutParams
        if (rowLp == null || rowLp.width != rowWidth) {
            views.toolsRow.layoutParams = FrameLayout.LayoutParams(rowWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        views.toolsRow.orientation = if (grid) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        views.toolsScroll.isVisible = !grid
        views.verticalScroll.isVisible = grid

        if (twoColumn) {
            // Switcher -> tool option pill -> options, all inside the strip.
            placeAfter(views.strip, views.subtoolsScroll, views.toolsScroll, subtoolsHeightPx)
        } else {
            DeckPanelOps.placeChild(views.historyBar, views.subtoolsScroll, 0)
            val lp = views.subtoolsScroll.layoutParams as LinearLayout.LayoutParams
            if (lp.width != 0 || lp.height != LinearLayout.LayoutParams.MATCH_PARENT || lp.weight != 1f) {
                views.subtoolsScroll.layoutParams =
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
        }
        views.historyBar.isVisible = subEditing && !twoColumn

        val optionsLp = views.optionsScroll.layoutParams as LinearLayout.LayoutParams
        val height = if (twoColumn) 0 else fixedOptionsHeightPx
        val weight = if (twoColumn) 1f else 0f
        if (optionsLp.height != height || optionsLp.weight != weight) {
            optionsLp.height = height
            optionsLp.weight = weight
            views.optionsScroll.layoutParams = optionsLp
        }
    }

    private fun placeAfter(parent: LinearLayout, child: View, anchor: View, heightPx: Int) {
        val wanted = parent.indexOfChild(anchor) + 1
        if (child.parent !== parent || parent.indexOfChild(child) != wanted) {
            (child.parent as? ViewGroup)?.removeView(child)
            parent.addView(child, (parent.indexOfChild(anchor) + 1).coerceIn(0, parent.childCount))
        }
        val lp = child.layoutParams as? LinearLayout.LayoutParams
        if (lp == null || lp.width != LinearLayout.LayoutParams.MATCH_PARENT || lp.height != heightPx || lp.weight != 0f) {
            child.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }
    }

    /**
     * Status-bar inset for the tools column. Two-column: the whole column
     * ([deck]) starts below the status bar, whatever its first visible child
     * is. Single-column: the deck sits at the bottom and needs none.
     */
    fun applyStatusInset(
        deck: View,
        iconTabBar: View,
        statusTopPx: Int,
        basePaddingPx: Int,
        twoColumn: Boolean,
    ) {
        val deckTop = if (twoColumn) statusTopPx else 0
        if (deck.paddingTop != deckTop) {
            deck.setPadding(deck.paddingLeft, deckTop, deck.paddingRight, deck.paddingBottom)
        }
        iconTabBar.setPadding(iconTabBar.paddingLeft, basePaddingPx, iconTabBar.paddingRight, basePaddingPx)
    }
}
