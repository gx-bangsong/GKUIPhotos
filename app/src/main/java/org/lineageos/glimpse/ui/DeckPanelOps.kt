/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import java.util.WeakHashMap
import org.lineageos.glimpse.R

/**
 * Idempotent child placement for the editor deck (ruling ⑥ round 3).
 *
 * The activity handles configChanges, so rapid rotation back and forth can
 * re-enter [org.lineageos.glimpse.ImageEditorActivity.applyDeckPresentation]
 * with the previous arrangement still (or already) applied. Computing an
 * insertion index from a child that is about to be removed produced stale
 * indexes (`IndexOutOfBoundsException: index=3 count=2` when restoring the
 * crop tools row after a two-column arrangement).
 *
 * [placeChild] therefore always detaches the child from its previous parent
 * first and only then computes the insertion point, clamped to the current
 * `childCount` so every call is safe to repeat in any order.
 */
object DeckPanelOps {

    /** Move [child] to [index] inside [parent]; safe and idempotent. */
    fun placeChild(parent: ViewGroup, child: View, index: Int) {
        if (child.parent === parent && parent.indexOfChild(child) == index) return
        (child.parent as? ViewGroup)?.removeView(child)
        parent.addView(child, index.coerceIn(0, parent.childCount))
    }

    /**
     * Apply the crop strip arrangement for [twoColumn]:
     * - two-column: the free/rotate/flip tool row sits first in the strip
     *   while the 0° angle text + ruler move into [rulerAnchor] pinned under
     *   the photo display area (ruling ⑥ round 3);
     * - single-column: original order restored inside the strip
     *   (angle text, ruler, tool row) and the anchor is left empty.
     *
     * With a null [rulerAnchor] only the strip order is managed. Every path
     * goes through [placeChild], so flipping modes repeatedly (rapid
     * rotation ×4) can never throw or strand a child.
     */
    fun applyCropOrder(
        strip: ViewGroup,
        tools: View,
        angleText: View,
        ruler: View,
        twoColumn: Boolean,
        rulerAnchor: ViewGroup?,
    ) {
        if (twoColumn) {
            placeChild(strip, tools, 0)
            if (rulerAnchor != null) {
                placeChild(rulerAnchor, angleText, 0)
                placeChild(rulerAnchor, ruler, 1)
            }
        } else {
            placeChild(strip, angleText, 0)
            placeChild(strip, ruler, 1)
            placeChild(strip, tools, 2)
        }
    }

    /** First-touch spacing of one crop-row child, for exact single-column restore. */
    private data class CropRowItemState(
        val marginStart: Int,
        val marginEnd: Int,
        val minWidth: Int,
        val paddingStart: Int,
        val paddingEnd: Int,
    )

    private val cropRowOriginals = WeakHashMap<View, List<CropRowItemState>>()

    /**
     * Fit the free/rotate/flip/reset row into the narrow two-column right
     * column on **any** layout tree (round 9).
     *
     * The activity handles configChanges, so a portrait-opened editor keeps
     * the *default* tree after rotating to landscape — where the
     * single-column spacing (14dp margins + 64dp floors + 14dp reset start)
     * makes the row 238dp wide against a 176dp column, forcing a one-off
     * horizontal scroll to reach 重置. In two-column the row is tightened in
     * place (0 margins, 50dp tool floors, 36dp/4dp reset) and any stale
     * HorizontalScrollView offset is cleared; single-column restores the
     * exact first-touch values so portrait stays pixel-identical, and the
     * wide-tree (w800dp) values round-trip unchanged.
     */
    fun applyCropRowSpacing(tools: View, twoColumn: Boolean, density: Float) {
        val row = (tools as? HorizontalScrollView)?.getChildAt(0) as? LinearLayout ?: return
        val originals = cropRowOriginals.getOrPut(row) {
            (0 until row.childCount).map { i ->
                val child = row.getChildAt(i)
                val lp = child.layoutParams as? LinearLayout.LayoutParams
                CropRowItemState(
                    marginStart = lp?.marginStart ?: 0,
                    marginEnd = lp?.marginEnd ?: 0,
                    minWidth = child.minimumWidth,
                    paddingStart = child.paddingLeft,
                    paddingEnd = child.paddingRight,
                )
            }
        }
        for (i in 0 until row.childCount.coerceAtMost(originals.size)) {
            val child = row.getChildAt(i)
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: continue
            val state = originals[i]
            val isReset = child.id == R.id.cropResetButton
            if (twoColumn) {
                lp.marginStart = 0
                lp.marginEnd = 0
                child.minimumWidth = ((if (isReset) 36 else 50) * density).toInt()
                if (isReset) {
                    val pad = (4 * density).toInt()
                    child.setPadding(pad, child.paddingTop, pad, child.paddingBottom)
                }
            } else {
                lp.marginStart = state.marginStart
                lp.marginEnd = state.marginEnd
                child.minimumWidth = state.minWidth
                child.setPadding(
                    state.paddingStart, child.paddingTop, state.paddingEnd, child.paddingBottom,
                )
            }
            child.layoutParams = lp
        }
        tools.scrollTo(0, 0)
    }
}
