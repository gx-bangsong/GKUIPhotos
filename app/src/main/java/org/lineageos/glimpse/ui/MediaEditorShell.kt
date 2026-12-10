/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.progressindicator.CircularProgressIndicator
import org.lineageos.glimpse.R
import org.lineageos.glimpse.ui.views.CropImageView
import kotlin.math.roundToInt

/**
 * Shared shell of the video and GIF editors (round 15 ④⑤, ADR 0003), on
 * `activity_media_editor.xml`: the canvas, the playback bar, one page of
 * tools per tab above the tab pills, and the docked 取消 / 保存副本 bar
 * (round 16: the Google Photos video editor's order).
 *
 * Owns what the GIF editor used to do by itself: edge-to-edge insets, the
 * two-column split in every split-screen pane (canvas left, tools column
 * >= 200dp right), the action bar following the tools column, and stacking
 * button rows that do not fit a narrow column.
 */
class MediaEditorShell(private val activity: AppCompatActivity) {
    val root: ViewGroup = activity.findViewById(R.id.mediaEditorRoot)
    val preview: FrameLayout = activity.findViewById(R.id.mediaEditorPreview)
    val panel: View = activity.findViewById(R.id.mediaEditorPanel)
    val content: LinearLayout = activity.findViewById(R.id.mediaEditorContent)
    val tabRow: LinearLayout = activity.findViewById(R.id.mediaEditorTabs)
    val pages: FrameLayout = activity.findViewById(R.id.mediaEditorPages)
    val actionBar: View = activity.findViewById(R.id.mediaEditorActionBar)
    val cancel: View = activity.findViewById(R.id.mediaEditorCancel)
    val save: View = activity.findViewById(R.id.mediaEditorSave)
    val crop: CropImageView = activity.findViewById(R.id.mediaEditorCrop)
    val loading: CircularProgressIndicator = activity.findViewById(R.id.mediaEditorLoading)

    /**
     * Round 16: ▷ 0:00 ──●── 1:21 under the canvas. Round 17: hidden on
     * 【视频】/【动图】, where the round ▷ over the canvas plays / pauses.
     */
    val playbar = MediaEditorPlaybar(
        activity.findViewById(R.id.mediaEditorPlaybar),
        activity.findViewById(R.id.mediaEditorCenterPlay),
    )

    /** Button rows stacked vertically when they do not fit the tools column. */
    val fittedRows = mutableListOf<LinearLayout>()

    private var singlePreviewBottomMargin = 0
    private var singlePanelHeight = 0
    private var appliedMode: LargeScreenLayout.EditorLayoutMode? = null
    private var appliedFraction = LargeScreenLayout.CANVAS_FRACTION
    private val density get() = activity.resources.displayMetrics.density

    val isTwoColumn: Boolean
        get() = appliedMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN

    /** Called after a split-mode change, e.g. to re-fit the preview. */
    var onLayoutModeChanged: (() -> Unit)? = null

    init {
        CenteredStripRow.apply(activity.findViewById(R.id.mediaEditorTabsScroll), tabRow, centred = true)
        // Edge-to-edge: the root pads below the status bar and above the
        // navigation bar; the docked action bar sits on the nav inset.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.setPadding(0, status.top, 0, nav.bottom)
            insets
        }
        WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            .isAppearanceLightStatusBars = false

        // The preview clears both the tools panel and the action bar.
        singlePreviewBottomMargin =
            (preview.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin +
                (actionBar.layoutParams?.height ?: 0).coerceAtLeast(0)
        singlePanelHeight = panel.layoutParams.height

        // configChanges: rotation and split-screen re-arrange in place.
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            updateSplitMode((v.width / density).roundToInt(), (v.height / density).roundToInt())
            applyPanelInsets()
        }
    }

    /** Inflate an editor's pages (one child per tab) into the shell. */
    fun inflatePages(@LayoutRes layout: Int): List<View> {
        LayoutInflater.from(activity).inflate(layout, pages, true)
        return (0 until pages.childCount).map { pages.getChildAt(it) }
    }

    /** Put the editor's own preview (image or video surface) under the crop view. */
    fun setPreviewView(view: View) {
        preview.addView(view, 0, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
        ))
    }

    fun onMultiWindowModeChanged() {
        // Entering / leaving split-screen flips the two-column gate even when
        // the pane size stays the same (round 10).
        if (root.width > 0) {
            updateSplitMode((root.width / density).roundToInt(), (root.height / density).roundToInt())
            applyPanelInsets()
        }
    }

    private fun updateSplitMode(widthDp: Int, heightDp: Int) {
        // Every split-screen pane and every wide window is two-column, like
        // the image editor (fallBackWhenShort = false, round 10).
        val mode = LargeScreenLayout.editorLayoutMode(
            widthDp,
            heightDp,
            fallBackWhenShort = false,
            inMultiWindow = activity.isInMultiWindowMode,
        )
        // Narrow panes widen the tools column to >= 200dp.
        val fraction = LargeScreenLayout.canvasFraction(widthDp)
        if (mode == appliedMode &&
            (mode != LargeScreenLayout.EditorLayoutMode.TWO_COLUMN || fraction == appliedFraction)
        ) return
        // Not measured yet: the first real layout pass applies it.
        if (root.width <= 0) return
        val applied = ToolSidePanelSplit.apply(
            root, preview, panel, mode, singlePreviewBottomMargin, singlePanelHeight, fraction,
        )
        if (applied) {
            appliedMode = mode
            appliedFraction = fraction
            onLayoutModeChanged?.invoke()
        }
    }

    /**
     * Keep content clear of the docked action bar: in single column it spans
     * the screen bottom under the panel; in two columns it follows the tools
     * column and the preview keeps the full height.
     */
    private fun applyPanelInsets() {
        val actionBarH = actionBar.height.takeIf { it > 0 } ?: (56 * density).toInt()
        val previewLp = preview.layoutParams as ViewGroup.MarginLayoutParams
        val previewBottom = if (isTwoColumn) 0 else singlePreviewBottomMargin
        if (previewLp.bottomMargin != previewBottom) {
            previewLp.bottomMargin = previewBottom
            preview.layoutParams = previewLp
        }
        val lp = panel.layoutParams as ViewGroup.MarginLayoutParams
        if (lp.topMargin != 0 || lp.bottomMargin != actionBarH) {
            lp.topMargin = 0
            lp.bottomMargin = actionBarH
            panel.layoutParams = lp
        }
        val panelW = panel.layoutParams.width
        val narrowColumn = isTwoColumn && panelW > 0 && panelW < (200 * density).roundToInt()
        val contentPad = ((if (narrowColumn) 8 else 16) * density).roundToInt()
        if (content.paddingLeft != contentPad) {
            content.setPadding(contentPad, contentPad, contentPad, contentPad)
        }
        // Stack a button row vertically, full width, whenever its natural
        // width does not fit the column (no letter-per-line labels).
        val columnW = (if (isTwoColumn && panelW > 0) panelW else root.width) - 2 * contentPad
        if (columnW > 0) fittedRows.forEach { fitControlRow(it, columnW) }
        val abLp = actionBar.layoutParams as? CoordinatorLayout.LayoutParams ?: return
        val wantWidth = if (isTwoColumn && panelW > 0) {
            maxOf(panelW, actionBarNaturalWidth())
        } else {
            ViewGroup.LayoutParams.MATCH_PARENT
        }
        val wantGravity = if (isTwoColumn) Gravity.END or Gravity.BOTTOM else Gravity.BOTTOM
        if (abLp.width != wantWidth || abLp.gravity != wantGravity) {
            abLp.width = wantWidth
            abLp.gravity = wantGravity
            actionBar.layoutParams = abLp
        }
    }

    /** Original (width, height, weight) of each control-row child, for restoring. */
    private val controlRowParams = HashMap<View, Triple<Int, Int, Float>>()

    private fun fitControlRow(row: LinearLayout, availableW: Int) {
        val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val natural = (0 until row.childCount).map { i ->
            val child = row.getChildAt(i)
            child.measure(unspecified, unspecified)
            val lp = child.layoutParams as ViewGroup.MarginLayoutParams
            child.measuredWidth + lp.marginStart + lp.marginEnd
        }
        val stack = LargeScreenLayout.shouldStackControlRow(natural, availableW)
        val wanted = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (row.orientation == wanted) return
        row.orientation = wanted
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            val lp = child.layoutParams as LinearLayout.LayoutParams
            val original = controlRowParams.getOrPut(child) { Triple(lp.width, lp.height, lp.weight) }
            if (stack) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.weight = 0f
            } else {
                lp.width = original.first
                lp.height = original.second
                lp.weight = original.third
            }
            child.layoutParams = lp
        }
    }

    /** Natural width of the 取消 / 保存 row plus the bar's horizontal padding. */
    private fun actionBarNaturalWidth(): Int {
        val bar = actionBar as? ViewGroup ?: return 0
        val row = bar.getChildAt(0) as? ViewGroup ?: return 0
        var contentW = 0
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (child.layoutParams.width == 0) continue // the weighted spacer
            child.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            contentW += child.measuredWidth
        }
        val gap = (8 * density).roundToInt()
        return contentW + gap + bar.paddingLeft + bar.paddingRight
    }
}
