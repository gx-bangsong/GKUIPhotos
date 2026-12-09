/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.glimpse.ext.editSaveBehavior
import org.lineageos.glimpse.ext.createWriteRequest
import org.lineageos.glimpse.models.BrushColorMode
import org.lineageos.glimpse.models.CustomBrush
import org.lineageos.glimpse.models.CustomCropRatioManager
import org.lineageos.glimpse.models.CustomEditorAssetManager
import org.lineageos.glimpse.models.CustomShape
import org.lineageos.glimpse.models.MarkupFonts
import org.lineageos.glimpse.models.CustomShapeParseResult
import org.lineageos.glimpse.ui.CenteredStripRow
import org.lineageos.glimpse.ui.DeckPanelOps
import org.lineageos.glimpse.ui.DeckScrollWrap
import org.lineageos.glimpse.ui.EditorLayoutSwitcher
import org.lineageos.glimpse.ui.LargeScreenLayout
import org.lineageos.glimpse.ui.MarkupPanelLayout
import org.lineageos.glimpse.ui.SubEditBarStyle
import org.lineageos.glimpse.ui.ToolsStripSpacing
import org.lineageos.glimpse.ui.applyWideScreenCap
import org.lineageos.glimpse.ui.views.AngleRulerView
import org.lineageos.glimpse.ui.views.AnnotationItem
import org.lineageos.glimpse.ui.views.AnnotationOverlayView
import org.lineageos.glimpse.ui.views.BrushType
import org.lineageos.glimpse.ui.views.CropImageView
import org.lineageos.glimpse.ui.views.MarkupTool
import org.lineageos.glimpse.ui.views.MosaicEffect
import org.lineageos.glimpse.ui.views.ShapeStyle
import org.lineageos.glimpse.ui.views.ShapeType
import org.lineageos.glimpse.ui.views.TextAlignment
import org.lineageos.glimpse.utils.EditSaveBehavior
import org.lineageos.glimpse.utils.media.AdjustParameters
import org.lineageos.glimpse.utils.media.ImageAdjuster
import org.lineageos.glimpse.utils.media.ImageFilter
import org.lineageos.glimpse.utils.media.ImageToolbox
import org.lineageos.glimpse.utils.media.MediaEdits
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Image Editor aligned directly with Google Photos Editor UI specifications:
 *  - Top-bar-free edge-to-edge black canvas
 *  - Pinned center preview maximizing screen real estate
 *  - Three-tier Google Photos bottom deck:
 *     1. Contextual circular tool strip and slider dial
 *     2. Category pill tabs (裁剪 · 调整 · 滤镜 · 标注 · 工具)
 *     3. Fixed bottom action bar (Cancel text on left, Material 3 Save Copy pill on right)
 */
class ImageEditorActivity : AppCompatActivity(R.layout.activity_image_editor) {

    enum class EditorCategory(val titleRes: Int) {
        CROP(R.string.editor_tab_crop),
        ADJUST(R.string.editor_tab_adjust),
        FILTERS(R.string.editor_tab_filters),
        MARKUP(R.string.editor_tab_markup),
        TOOLS(R.string.editor_tab_tools),
    }

    enum class AdjustParam(val labelRes: Int, val iconRes: Int, val isBipolar: Boolean) {
        CONTRAST(R.string.editor_adjust_contrast, R.drawable.ic_adjust_contrast, true),
        SATURATION(R.string.editor_adjust_saturation, R.drawable.ic_adjust_saturation, true),
        TEMPERATURE(R.string.editor_adjust_temperature, R.drawable.ic_adjust_temperature, true),
        SHARPEN(R.string.editor_adjust_sharpen, R.drawable.ic_adjust_sharpen, false),
    }

    private val cropImageView by lazy { findViewById<CropImageView>(R.id.cropImageView) }
    private val annotationOverlayView by lazy { findViewById<AnnotationOverlayView>(R.id.annotationOverlayView) }
    private val savingOverlay by lazy { findViewById<View>(R.id.savingOverlay) }

    // Bottom Deck & Strips
    private val editorBottomDeck by lazy { findViewById<View>(R.id.editorBottomDeck) }
    private val stripCrop by lazy { findViewById<LinearLayout>(R.id.stripCrop) }
    private val stripAdjust by lazy { findViewById<View>(R.id.stripAdjust) }
    private val stripFilters by lazy { findViewById<View>(R.id.stripFilters) }
    private val stripMarkup by lazy { findViewById<View>(R.id.stripMarkup) }
    private val stripTools by lazy { findViewById<LinearLayout>(R.id.stripTools) }
    private val contextualStripContainer by lazy { findViewById<FrameLayout>(R.id.contextualStripContainer) }

    // Strip Controls: Crop
    private val cropAngleText by lazy { findViewById<TextView>(R.id.cropAngleText) }
    private val cropAngleRuler by lazy { findViewById<AngleRulerView>(R.id.cropAngleRuler) }
    private val cropRatioItem by lazy { findViewById<View>(R.id.cropRatioItem) }
    private val cropRatioGrid by lazy { findViewById<LinearLayout>(R.id.cropRatioGrid) }
    private val cropRatioGridScroll by lazy { findViewById<ScrollView>(R.id.cropRatioGridScroll) }
    private val cropRatioGridTitle by lazy { findViewById<TextView>(R.id.cropRatioGridTitle) }
    private val cropRotateItem by lazy { findViewById<View>(R.id.cropRotateItem) }
    private val cropFlipItem by lazy { findViewById<View>(R.id.cropFlipItem) }
    private val cropFlipIcon by lazy { findViewById<ImageView>(R.id.cropFlipIcon) }
    private val cropResetButton by lazy { findViewById<View>(R.id.cropResetButton) }

    // Strip Controls: Adjust
    private val adjustCarouselScroll by lazy { findViewById<View>(R.id.adjustCarouselScroll) }
    private val adjustToolItemsLayout by lazy { findViewById<LinearLayout>(R.id.adjustToolItemsLayout) }
    private val adjustSliderLayout by lazy { findViewById<View>(R.id.adjustSliderLayout) }
    private val adjustActiveParamTitle by lazy { findViewById<TextView>(R.id.adjustActiveParamTitle) }
    private val adjustValueText by lazy { findViewById<TextView>(R.id.adjustValueText) }
    private val adjustSlider by lazy { findViewById<Slider>(R.id.adjustSlider) }
    private val adjustResetButton by lazy { findViewById<View>(R.id.adjustResetButton) }

    // Strip Controls: Filters
    private val filtersContainer by lazy { findViewById<LinearLayout>(R.id.filtersContainer) }

    // Strip Controls: Markup
    private val markupToolsScroll by lazy { findViewById<HorizontalScrollView>(R.id.markupToolsScroll) }
    private enum class MarkupSubtool {
        BRUSH, WIDTH, COLOR, ADVANCED, SHAPE, STYLE, TEXT, FONT, ALIGNMENT, BACKGROUND,
        EFFECT, STICKER_PRESET, STICKER_CUSTOM
    }
    private val markupSubtoolByTool = mutableMapOf<MarkupTool, MarkupSubtool>()
    private val markupSubtoolsScroll by lazy { findViewById<View>(R.id.markupSubtoolsScroll) }
    private val markupSubtoolsRow by lazy { findViewById<LinearLayout>(R.id.markupSubtoolsRow) }
    private val markupHistoryBar by lazy { findViewById<View>(R.id.markupHistoryBar) }
    private var markupHistoryControls: View? = null
    private val subEditSpacer by lazy { findViewById<View>(R.id.subEditSpacer) }
    private var activeCustomMosaicId: String? = null
    private val markupToolsRow by lazy { findViewById<LinearLayout>(R.id.markupToolsRow) }
    private val markupOptionsScroll by lazy { findViewById<View>(R.id.markupOptionsScroll) }
    private val markupOptionsContent by lazy { findViewById<LinearLayout>(R.id.markupOptionsContent) }

    // Strip Controls: Tools
    private val toolIdPhotoItem by lazy { findViewById<View>(R.id.toolIdPhotoItem) }
    private val toolWatermarkItem by lazy { findViewById<View>(R.id.toolWatermarkItem) }
    private val watermarkIcon by lazy { findViewById<ImageView>(R.id.watermarkIcon) }
    private val watermarkLabel by lazy { findViewById<TextView>(R.id.watermarkLabel) }

    // Deck: Tabs & Action Bar
    private val categoryTabsScroll by lazy { findViewById<View>(R.id.categoryTabsScroll) }
    private val categoryTabsTopDivider by lazy { findViewById<View>(R.id.categoryTabsTopDivider) }
    private val categoryTabsBottomDivider by lazy { findViewById<View>(R.id.categoryTabsBottomDivider) }
    private val categoryTabsContainer by lazy { findViewById<LinearLayout>(R.id.categoryTabsContainer) }

    // Deck: two-column right panel (ruling ⑥ round 2)
    private val iconTabBar by lazy { findViewById<LinearLayout>(R.id.iconTabBar) }
    private val cropToolsScroll by lazy { findViewById<View>(R.id.cropToolsScroll) }
    private val cropRulerAnchor by lazy { findViewById<LinearLayout>(R.id.cropRulerAnchor) }
    private val adjustVerticalScroll by lazy { findViewById<View>(R.id.adjustVerticalScroll) }
    private val adjustVerticalList by lazy { findViewById<LinearLayout>(R.id.adjustVerticalList) }
    private val filtersSingleColumn by lazy { findViewById<View>(R.id.filtersSingleColumn) }
    private val filtersIntensityHost by lazy { findViewById<FrameLayout>(R.id.filtersIntensityHost) }
    private val filtersVerticalScroll by lazy { findViewById<View>(R.id.filtersVerticalScroll) }
    private val filtersVerticalList by lazy { findViewById<LinearLayout>(R.id.filtersVerticalList) }
    private val markupVerticalScroll by lazy { findViewById<ScrollView>(R.id.markupVerticalScroll) }

    /** Last state handed to setCategoryTabsVisible; re-applied when the deck presentation changes. */
    private var categoryTabsShown = true

    /** Latest status-bar inset; keeps the two-column icon tab row tappable below it. */
    private var statusTopInset = 0
    private val regularActionBar by lazy { findViewById<View>(R.id.regularActionBar) }
    private val cancelButton by lazy { findViewById<View>(R.id.cancelButton) }
    private val saveButton by lazy { findViewById<View>(R.id.saveButton) }

    // Sub-edit Action Bar
    private val subEditActionBar by lazy { findViewById<View>(R.id.subEditActionBar) }
    private val subEditCancelButton by lazy { findViewById<TextView>(R.id.subEditCancelButton) }
    private val subEditUndoButton by lazy { findViewById<ImageView>(R.id.subEditUndoButton) }
    private val subEditRedoButton by lazy { findViewById<ImageView>(R.id.subEditRedoButton) }
    private val subEditClearButton by lazy { findViewById<ImageView>(R.id.subEditClearButton) }
    private val subEditDoneButton by lazy { findViewById<View>(R.id.subEditDoneButton) }
    private val subEditCloseIcon by lazy { findViewById<View>(R.id.subEditCloseIcon) }
    private val subEditDoneIcon by lazy { findViewById<View>(R.id.subEditDoneIcon) }

    private var sourceUri: Uri? = null
    private var sourceMimeType: String? = null
    private var baseBitmap: Bitmap? = null
    // baseBitmap (EXIF-normalized) -> current transformed display bitmap pixels.
    private var baseToDisplayBitmap = Matrix()

    /** One editor frame joins the crop's bitmap/rect with its base-space transforms. */
    private class EditorFrame(val crop: CropImageView.CropSnapshot, baseToDisplay: Matrix) {
        val baseToDisplay = Matrix(baseToDisplay)
        val baseToView = Matrix().apply { setConcat(crop.displayToView, this@EditorFrame.baseToDisplay) }
        val baseToOutput = Matrix().apply { setConcat(crop.displayToOutput, this@EditorFrame.baseToDisplay) }
        val displayToBase = Matrix().also { this.baseToDisplay.invert(it) }
    }
    private var cachedEditorFrame: EditorFrame? = null
    // UI-thread lease: a published display bitmap is read-only and never explicitly
    // recycled. This reference pins the exact frame until background encoding finishes.
    private var encodingFrame: EditorFrame? = null
    private var refreshAfterEncoding = false
    private fun editorFrame(): EditorFrame? {
        val crop = cropImageView.cropSnapshot() ?: return null
        val old = cachedEditorFrame
        if (old != null && old.crop === crop && old.baseToDisplay == baseToDisplayBitmap) return old
        return EditorFrame(crop, baseToDisplayBitmap).also { cachedEditorFrame = it }
    }

    private var rotation: Int = 0
    private var fineRotation: Float = 0f
    private var currentFilter: ImageFilter = ImageFilter.NONE

    /** Filter strength 0..100 for the grid's intensity slider (ruling ⑥ round 3). */
    private var filterIntensity: Int = 100

    private val filterEntries = listOf(
        ImageFilter.NONE to R.string.editor_filter_none,
        ImageFilter.WARM to R.string.editor_filter_warm,
        ImageFilter.COOL to R.string.editor_filter_cool,
        ImageFilter.GRAYSCALE to R.string.editor_filter_grayscale,
        ImageFilter.SEPIA to R.string.editor_filter_sepia,
        ImageFilter.INVERT to R.string.editor_filter_invert,
    )
    private var filterThumbnails: Map<ImageFilter, Bitmap>? = null
    private var adjustParameters = AdjustParameters()
    private var activeAdjustParam: AdjustParam? = null

    private var activeCategory = EditorCategory.CROP
    private var isFramingModified = false
    private var isFlippedHorizontal = false
    private var refreshJob: Job? = null
    private var pendingOverwrite: ByteArray? = null

    private val writeRequestContract = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val bytes = pendingOverwrite
            pendingOverwrite = null
            if (bytes != null) overwrite(bytes, requestPermission = false) else showFailed()
        } else {
            pendingOverwrite = null
            hideSaving()
        }
    }

    private val pickMarkupFontLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) { MarkupFonts.importFont(applicationContext, uri) }
            if (id == null) Toast.makeText(this@ImageEditorActivity, R.string.markup_font_import_failed, Toast.LENGTH_LONG).show()
            else showMarkupToolOptions(MarkupTool.TEXT)
        }
    }

    private val pickCustomStickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val asset = CustomEditorAssetManager.importCustomSticker(this, uri)
            val bmp = asset?.loadBitmap() ?: loadStickerBitmap(uri)
            if (bmp != null) {
                annotationOverlayView.addSticker(bmp)
                showMarkupToolOptions(MarkupTool.STICKER)
            } else {
                Toast.makeText(this, R.string.editor_sticker_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun getFileNameFromUri(uri: Uri): String? {
        if (uri.scheme == "content") {
            contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    if (idx != -1) return cursor.getString(idx)
                }
            }
        }
        return uri.path?.substringAfterLast('/')
    }

    private fun brushImportMimeTypes(): Array<String> {
        val types = mutableListOf(
            "image/png", "image/jpeg", "image/webp", "image/gif", "image/bmp",
            "image/x-ms-bmp", "image/vnd.wap.wbmp", "image/heif", "image/heic", "image/svg+xml",
        )
        if (android.os.Build.VERSION.SDK_INT >= 31) types.add("image/avif")
        return types.toTypedArray()
    }

    private val pickBrushTextureLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = getFileNameFromUri(uri)
            val name = fileName?.substringBeforeLast(".") ?: getString(R.string.editor_brush_import)
            val isSvg = fileName?.endsWith(".svg", true) == true ||
                runCatching { contentResolver.getType(uri).equals("image/svg+xml", true) }.getOrDefault(false)
            val brush = CustomEditorAssetManager.importCustomBrush(this, uri, name)
            if (brush != null) {
                annotationOverlayView.activeBrushType = BrushType.CUSTOM_TEXTURE
                annotationOverlayView.activeCustomBrush = brush
                annotationOverlayView.activeCustomBrushTipBitmap = brush.loadTipBitmap()
                annotationOverlayView.activeStrokeWidth = brush.sizeDp * resources.displayMetrics.density
                showMarkupToolOptions(MarkupTool.DOODLE)
            } else {
                Toast.makeText(this, if (isSvg) R.string.editor_brush_svg_failed
                    else R.string.editor_brush_import_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private val pickCustomShapeLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                val name = getFileNameFromUri(uri)?.substringBeforeLast(".") ?: getString(R.string.editor_shape_custom)
                when (val result = CustomEditorAssetManager.importCustomShape(this, content, name)) {
                    is CustomShapeParseResult.Success -> {
                        val shapes = CustomEditorAssetManager.getCustomShapes(this)
                        val imported = shapes.firstOrNull()
                        if (imported != null) {
                            annotationOverlayView.selectedShapeType = ShapeType.CUSTOM
                            annotationOverlayView.activeCustomShape = imported
                            showMarkupToolOptions(MarkupTool.SHAPES)
                        }
                    }
                    is CustomShapeParseResult.Error -> {
                        Toast.makeText(this, shapeErrorMessage(result), Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                Toast.makeText(this, R.string.editor_shape_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val pickMosaicTextureLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val asset = CustomEditorAssetManager.importCustomMosaic(this, uri)
            val bmp = asset?.loadBitmap()
            if (bmp != null) {
                annotationOverlayView.activeMosaicEffect = MosaicEffect.CUSTOM_PATTERN
                annotationOverlayView.activeCustomMosaicPattern = bmp
                activeCustomMosaicId = asset?.id
                showMarkupToolOptions(MarkupTool.MOSAIC)
            }
        }
    }

    private val pickRatioConfigLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                contentResolver.openInputStream(uri)?.reader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                val parsed = CustomCropRatioManager.parseConfigFile(content)
                if (parsed.isNotEmpty()) {
                    parsed.forEach { CustomCropRatioManager.saveRatio(this, it) }
                    val msg = getString(R.string.editor_ratio_import_success, parsed.size)
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.editor_ratio_import_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    class MarkupRetainedState : ViewModel() {
        var document: Any? = null
    }
    private val markupRetainedState by lazy { ViewModelProvider(this).get(MarkupRetainedState::class.java) }

    override fun onDestroy() {
        if (isChangingConfigurations) markupRetainedState.document = annotationOverlayView.retainDocument()
        super.onDestroy()
    }

    /** Last applied editor split mode; guards against redundant constraint re-application. */
    private var appliedEditorMode: LargeScreenLayout.EditorLayoutMode? = null
    /** Last applied two-column canvas share (see [LargeScreenLayout.canvasFraction]). */
    private var appliedCanvasFraction = LargeScreenLayout.CANVAS_FRACTION

    /** Short-window deck compaction state (ruling ⑥ short-window fix). */
    private var appliedCompactDeck: Boolean? = null
    private var appliedDeckWindowPx: Int = 0
    private var appliedDeckPaddingPx: Int = 0
    /** Two-column scrollable-tools state for short panes (ruling ⑥). */
    private var appliedScrollColumn: Boolean? = null
    /**
     * Natural (uncapped) height of the flat single-column deck in dp;
     * drives the dynamic half-window compact trigger (round 6). Recorded
     * only while the deck is laid out flat, so an applied cap never
     * overwrites the real content height with the capped one.
     */
    private var appliedDeckNaturalDp: Float = 0f
    /** One-shot install flag for the icon-tab re-fit listener (round 7). */
    private var iconTabBarFitInstalled = false

    /**
     * Apply the single/two-column editor split for the given available
     * window size in dp (ruling ⑥). No-op while the mode is unchanged, so
     * the root layout listener can call this on every layout pass.
     */
    private fun updateEditorLayoutMode(widthDp: Int, heightDp: Int) {
        // Image editor: width-only split gate — 25%/50% full-width panes
        // borrow the large-screen/landscape two-column interface instead of
        // falling back (GIF/ID editors keep the 230dp height fallback).
        // Round 10: any split-screen pane — landscape top/bottom, landscape
        // left/right or portrait top/bottom, 25% or 50% — is two-column even
        // below the 800dp width gate.
        val multiWindow = isInMultiWindowMode
        val mode = LargeScreenLayout.editorLayoutMode(
            widthDp,
            heightDp,
            fallBackWhenShort = false,
            inMultiWindow = multiWindow,
        )
        // Compact when the pane is below the fixed gate, or (round 6) when
        // the flat deck's natural height would eat more than half the window
        // — portrait split panes clear the 230dp gate yet still collapse the
        // canvas to a sliver without the dynamic trigger.
        val compactDeck = LargeScreenLayout.needsCompactDeck(mode, heightDp) ||
            (mode == LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN &&
                LargeScreenLayout.deckExceedsHalfWindow(appliedDeckNaturalDp, heightDp))
        val scrollColumn = LargeScreenLayout.needsScrollableColumn(mode, heightDp, multiWindow)
        val windowPx = findViewById<View>(R.id.editorRootLayout).height
        val deckPaddingPx = (editorBottomDeck as? LinearLayout)?.paddingBottom ?: 0
        // Re-run when the mode flips, when compaction starts/stops, when the
        // two-column tools column starts/stops scrolling, or (while
        // compacting) when the actual window height or the deck's inset
        // padding changes — the deck cap must track the real split-pane size.
        // Round 10 follow-up: narrow split panes keep a >= 200dp tools column.
        val canvasFraction = LargeScreenLayout.canvasFraction(widthDp)
        val fractionChanged = mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN &&
            canvasFraction != appliedCanvasFraction
        if (mode == appliedEditorMode &&
            !fractionChanged &&
            compactDeck == appliedCompactDeck &&
            scrollColumn == appliedScrollColumn &&
            (!compactDeck ||
                (windowPx == appliedDeckWindowPx && deckPaddingPx == appliedDeckPaddingPx))
        ) {
            return
        }
        if (mode != appliedEditorMode || fractionChanged) {
            appliedEditorMode = mode
            appliedCanvasFraction = canvasFraction
            EditorLayoutSwitcher.apply(findViewById(R.id.editorRootLayout), mode, canvasFraction)
        }
        appliedCompactDeck = compactDeck
        appliedScrollColumn = scrollColumn
        appliedDeckWindowPx = windowPx
        appliedDeckPaddingPx = deckPaddingPx
        applyDeckPresentation(mode, compactDeck, scrollColumn, windowPx)
    }

    /**
     * Re-arrange the bottom deck for the current split mode (ruling ⑥ round 2).
     *
     * The activity handles configChanges itself, so one inflated view tree
     * serves both single- and two-column layouts: the right column swaps the
     * text pill tabs for icon tabs, switches Adjust/Filters to their vertical
     * presentations, stacks markup/tools rows, moves the 0° ruler below the
     * free/rotate/flip row, and lets the strip container flex between the tab
     * row and the fixed Cancel/Save bar. Edit state lives in
     * [adjustParameters] / `currentFilter` / CropImageView /
     * AnnotationOverlayView, so nothing is lost across the switch.
     */
    private fun applyDeckPresentation(
        mode: LargeScreenLayout.EditorLayoutMode,
        compactDeck: Boolean,
        scrollColumn: Boolean,
        windowPx: Int,
    ) {
        val twoColumn = mode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN

        // Short-window guards (ruling ⑥ short-window fix): a wide 25%/50%
        // split pane borrows the two-column interface with a scrollable
        // tools column; a narrow short pane compacts the bottom deck so the
        // canvas keeps half the window. Round 11: Cancel/Save stay docked
        // under the scrolling column instead of scrolling out of view.
        DeckScrollWrap.apply(
            editorBottomDeck as LinearLayout,
            mode,
            compactDeck,
            windowPx,
            scrollColumn,
            pinned = findViewById(R.id.actionBarContainer),
        )

        // Crop (ruling ⑥ round 3): the right column keeps only the
        // free/rotate/flip/reset tool row; the 0° angle text + ruler are
        // pinned under the photo display area. DeckPanelOps detaches first
        // and clamps the insertion index, so rapid rotation re-entry (the
        // old index=3 count=2 IndexOutOfBoundsException) is impossible.
        DeckPanelOps.applyCropOrder(
            stripCrop, cropToolsScroll, cropAngleText, cropAngleRuler, twoColumn, cropRulerAnchor,
        )
        updateCropRulerVisibility()
        // Round 9: fit the crop row into the right column on both layout
        // trees (a portrait-opened activity keeps the default tree after
        // rotating to landscape) and clear any stale scroll offset.
        DeckPanelOps.applyCropRowSpacing(
            cropToolsScroll, twoColumn, resources.displayMetrics.density,
        )
        // Round 15 ⑥: single-column tool rows are centred when they fit and
        // scroll with symmetric side padding when they do not.
        CenteredStripRow.apply(
            cropToolsScroll as HorizontalScrollView, findViewById(R.id.cropToolsRow), centred = !twoColumn,
        )
        CenteredStripRow.apply(
            adjustCarouselScroll as HorizontalScrollView, adjustToolItemsLayout, centred = !twoColumn,
        )

        // Aspect-ratio grid (ruling ⑥ round 4, google-fotos-tablet-design-2):
        // ratios are a peer section of rotate/flip in the right column —
        // never a horizontally scrolled row item. Single-column keeps the
        // row item + bottom-sheet flow.
        cropRatioItem.isVisible = !twoColumn
        cropRatioGridTitle.isVisible = twoColumn
        cropRatioGridScroll.isVisible = twoColumn
        if (twoColumn) buildCropRatioGrid()

        // Adjust: a vertical slider list replaces the carousel + dial sub-edit.
        if (twoColumn) {
            if (activeAdjustParam != null) closeAdjustSlider()
            adjustCarouselScroll.isVisible = false
            adjustSliderLayout.isVisible = false
            adjustVerticalScroll.isVisible = true
            buildAdjustVerticalList()
        } else {
            adjustVerticalScroll.isVisible = false
            adjustCarouselScroll.isVisible = activeAdjustParam == null
            adjustSliderLayout.isVisible = activeAdjustParam != null
        }

        // Filters: vertical preview + name chip list in the right column.
        filtersSingleColumn.isVisible = !twoColumn
        filtersVerticalScroll.isVisible = twoColumn
        setupFilterCards()

        // Markup tools flow vertically inside a scrollable list in the right
        // column; single-column keeps the original horizontal row.
        // Round 12: MarkupPanelLayout owns the grid / switcher / pill / options
        // arrangement for both layouts.
        applyMarkupPanelOrder()
        // Rebuild so the two-column markup grid applies right away when
        // rotating mid-session.
        if (activeCategory == EditorCategory.MARKUP) updateMarkupToolButtons()
        applySubEditBarStyle()

        // Tools strip stacks vertically in the right column.
        stripTools.orientation =
            if (twoColumn) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        // Round 16 ②: 证件照 / 水印 sit in the same cells as the 调整 row.
        ToolsStripSpacing.apply(stripTools, toolsItemWidth(), twoColumn)

        // The strip container flexes between the tab row and the fixed action
        // bar; single-column keeps its original wrap_content behavior.
        val containerLp = contextualStripContainer.layoutParams as LinearLayout.LayoutParams
        if (twoColumn) {
            containerLp.height = 0
            containerLp.weight = 1f
        } else {
            containerLp.height = LinearLayout.LayoutParams.WRAP_CONTENT
            containerLp.weight = 0f
        }
        contextualStripContainer.layoutParams = containerLp

        // Strips fill the flexed container so their lists can scroll.
        listOf(stripCrop, stripAdjust, stripFilters, stripMarkup, stripTools).forEach { strip ->
            val lp = strip.layoutParams as FrameLayout.LayoutParams
            lp.height = if (twoColumn) {
                FrameLayout.LayoutParams.MATCH_PARENT
            } else {
                FrameLayout.LayoutParams.WRAP_CONTENT
            }
            strip.layoutParams = lp
        }

        applyIconTabBarInset()
        applyCategoryTabBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        MarkupFonts.initialize(this)
        swapMarkupToolbarGroups()
        // Round 12: the icon-only ✕ / ✓ of a narrow tools column act exactly
        // like the text buttons they replace.
        subEditCloseIcon.setOnClickListener { subEditCancelButton.performClick() }
        subEditDoneIcon.setOnClickListener { subEditDoneButton.performClick() }
        // Round 12 follow-up: re-pick the markup grid cell style whenever the
        // tools column is laid out (pane resize, tab switch, rotation).
        // Posted: the docked bottom bar may be laid out after the grid host.
        markupVerticalScroll.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            view.post { refreshMarkupGridCell() }
        }

        val configuration = resources.configuration
        updateEditorLayoutMode(configuration.screenWidthDp, configuration.screenHeightDp)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.editorRootLayout)) { _, insets ->
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            cropImageView.updatePadding(top = status.top)
            annotationOverlayView.updatePadding(top = status.top)
            statusTopInset = status.top
            applyIconTabBarInset()
            insets
        }
        findViewById<View>(R.id.editorRootLayout).addOnLayoutChangeListener { rootView, _, top, _, bottom, _, oldTop, _, oldBottom ->
            // Re-evaluate the split whenever the root is laid out; the view
            // width is the authoritative available width for the mode.
            val density = rootView.resources.displayMetrics.density
            // Round 6: a flat single-column deck's laid-out height is its
            // natural height — record it (in dp) before the mode pass so the
            // dynamic half-window compact check below sees fresh content.
            if (appliedEditorMode == LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN &&
                appliedCompactDeck != true &&
                editorBottomDeck.height > 0
            ) {
                appliedDeckNaturalDp = editorBottomDeck.height / density
            }
            updateEditorLayoutMode(
                (rootView.width / density).roundToInt(),
                (rootView.height / density).roundToInt(),
            )
            if (bottom - top != oldBottom - oldTop && activeCategory == EditorCategory.MARKUP) {
                updateMarkupPanelHeight()
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(editorBottomDeck) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.updatePadding(bottom = nav.bottom)
            insets
        }

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        onBackPressedDispatcher.addCallback(this) { handleExitAttempt() }
        cancelButton.setOnClickListener { handleExitAttempt() }
        saveButton.setOnClickListener { onSave() }

        val uri = intent.getParcelableExtra<Uri>(EXTRA_MEDIA_URI)
            ?: intent.data
            ?: run { finish(); return }
        sourceUri = uri
        sourceMimeType = intent.getStringExtra(EXTRA_MIME_TYPE) ?: contentResolver.getType(uri)

        cropImageView.onFramingModified = {
            isFramingModified = true
            // The overlay is a sibling; invalidating the photo does not invalidate it.
            annotationOverlayView.isMarkupRestrictedToCrop =
                activeCategory != EditorCategory.CROP && cropImageView.hasUserModifiedCrop
            annotationOverlayView.invalidate()
        }

        cropImageView.onPreviewGeometryChanged = {
            annotationOverlayView.isMarkupRestrictedToCrop =
                activeCategory != EditorCategory.CROP && cropImageView.hasUserModifiedCrop
            annotationOverlayView.invalidate()
        }

        // Crop Controls
        cropRotateItem.setOnClickListener {
            rotation = (rotation + 90) % 360
            val totalDeg = (rotation + fineRotation).roundToInt()
            cropAngleText.text = "${totalDeg}°"
            refreshBaseBitmap()
        }
        cropAngleRuler.onAngleChanged = { angle ->
            fineRotation = angle
            val totalDeg = (rotation + fineRotation).roundToInt()
            cropAngleText.text = "${totalDeg}°"
            refreshBaseBitmap()
        }
        cropRatioItem.setOnClickListener {
            showRatioBottomSheet()
        }
        cropFlipItem.setOnClickListener {
            isFlippedHorizontal = !isFlippedHorizontal
            updateFlipButtonUI()
            refreshBaseBitmap()
        }
        cropResetButton.setOnClickListener {
            rotation = 0
            fineRotation = 0f
            cropAngleRuler.currentAngle = 0f
            isFlippedHorizontal = false
            isFramingModified = false
            cropAngleText.text = "0°"
            cropImageView.aspectRatio = 0f
            cropImageView.reset()
            showCropRatio(getString(R.string.editor_crop_free))
            updateFlipButtonUI()
            refreshBaseBitmap()
        }

        // Tools Controls
        toolIdPhotoItem.setOnClickListener {
            sourceUri?.let { src ->
                startActivity(IdPhotoActivity.createIntent(this, src, sourceMimeType))
            }
        }
        toolWatermarkItem.setOnClickListener {
            showPrivacyWatermarkDialog()
        }
        updateWatermarkButtonState()

        // Annotation Overlay Callbacks
        cropImageView.clipToOutputBounds = true
        cropImageView.renderEditorGuidesOnOverlay = true
        annotationOverlayView.cropRectProvider = { editorFrame()?.crop?.viewBounds ?: RectF() }
        annotationOverlayView.imageBoundsProvider = {
            if (activeCategory == EditorCategory.CROP) cropImageView.getImageBounds()
            else editorFrame()?.crop?.viewBounds ?: RectF()
        }
        annotationOverlayView.drawPreviewForeground = { cropImageView.drawEditorGuides(it) }
        annotationOverlayView.displayBitmapProvider = { cropImageView.getDisplayBitmap() }
        annotationOverlayView.isPreviewFrameAvailable = {
            if (activeCategory == EditorCategory.CROP) cropImageView.getDisplayBitmap() != null else editorFrame() != null
        }
        annotationOverlayView.imageMatrixProvider = {
            editorFrame()?.baseToView ?: Matrix().apply {
                setConcat(cropImageView.getImageMatrix(), baseToDisplayBitmap)
            }
        }
        annotationOverlayView.displayToBaseMatrixProvider = {
            editorFrame()?.displayToBase ?: Matrix().also { baseToDisplayBitmap.invert(it) }
        }
        annotationOverlayView.baseBoundsProvider = {
            baseBitmap?.let { RectF(0f, 0f, it.width.toFloat(), it.height.toFloat()) } ?: RectF()
        }
        annotationOverlayView.onPreviewGesture = { px, py, x, y, scale ->
            cropImageView.updatePreviewGesture(px, py, x, y, scale)
        }
        annotationOverlayView.onAnnotationChanged = { updateMarkupHistoryButtons() }
        annotationOverlayView.onTextSelectionChanged = { showMarkupToolOptions(MarkupTool.TEXT) }
        annotationOverlayView.onTextEditRequested = { textItem ->
            showTextInputDialog(textItem)
        }
        // Setup Strips
        setupAdjustControls()
        setupFilterCards()
        setupMarkupControls()
        setupCategoryTabs()
        switchCategory(EditorCategory.CROP)
        annotationOverlayView.restoreRetainedDocument(markupRetainedState.document)

        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) { loadBitmap(uri) }
            if (bmp == null) {
                showFailed()
                finish()
                return@launch
            }
            baseBitmap = bmp
            cropImageView.aspectRatio = 0f
            cropImageView.showFaceGuide = false
            refreshBaseBitmap()

            // Precompute filter thumbnail previews (128x128)
            val thumbs = withContext(Dispatchers.Default) {
                val thumbSize = 128
                val maxDim = max(bmp.width, bmp.height)
                val scale = thumbSize.toFloat() / maxDim
                val tw = max((bmp.width * scale).toInt(), 1)
                val th = max((bmp.height * scale).toInt(), 1)
                val scaled = Bitmap.createScaledBitmap(bmp, tw, th, true)
                ImageFilter.values().associateWith { f ->
                    applyFilter(scaled, f)
                }
            }
            filterThumbnails = thumbs
            setupFilterCards()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateEditorLayoutMode(newConfig.screenWidthDp, newConfig.screenHeightDp)
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        // Entering/leaving split-screen flips the two-column gate even when
        // the pane size happens to stay the same (round 10).
        updateEditorLayoutMode(newConfig.screenWidthDp, newConfig.screenHeightDp)
    }

    private fun setupCategoryTabs() {
        categoryTabsContainer.removeAllViews()
        val density = resources.displayMetrics.density

        EditorCategory.values().forEach { category ->
            val tv = TextView(this).apply {
                text = getString(category.titleRes)
                textSize = 13f
                gravity = Gravity.CENTER
                minWidth = (48 * density).toInt()
                minHeight = (48 * density).toInt()
                setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
                val isSelected = category == activeCategory
                if (isSelected) {
                    setBackgroundResource(R.drawable.bg_google_photos_pill_selected)
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                } else {
                    background = null
                    setTextColor(Color.parseColor("#A0A0A0"))
                    typeface = Typeface.DEFAULT
                }
                setOnClickListener {
                    switchCategory(category)
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins((4 * density).toInt(), 0, (4 * density).toInt(), 0)
            }
            categoryTabsContainer.addView(tv, lp)
        }
        setupIconTabBar()
    }

    /**
     * Icon-only tab row shown at the top of the two-column right panel
     * (ruling ⑥ round 2); the text pills stay for single-column layouts.
     */
    private fun setupIconTabBar() {
        iconTabBar.removeAllViews()
        val density = resources.displayMetrics.density

        EditorCategory.values().forEach { category ->
            val selected = category == activeCategory
            val item = FrameLayout(this).apply {
                val touch = (48 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(touch, touch).apply {
                    setMargins((2 * density).toInt(), 0, (2 * density).toInt(), 0)
                }
                isClickable = true
                isFocusable = true
                if (selected) setBackgroundResource(R.drawable.bg_circle_tool_selected)
                contentDescription = getString(category.titleRes)
                setOnClickListener { switchCategory(category) }

                addView(ImageView(this@ImageEditorActivity).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    setPadding(
                        (12 * density).toInt(),
                        (12 * density).toInt(),
                        (12 * density).toInt(),
                        (12 * density).toInt(),
                    )
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageResource(categoryTabIcon(category))
                    imageTintList = ColorStateList.valueOf(
                        if (selected) Color.WHITE else Color.parseColor("#A0A0A0"),
                    )
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            iconTabBar.addView(item)
        }
        // Round 7: shrink the tabs to fit the right column so no circle is
        // ever clipped at the screen edge (208dp column on the 832dp
        // reference); re-fit whenever the row is re-laid out (split resize,
        // rotation, tab rebuild).
        if (!iconTabBarFitInstalled) {
            iconTabBarFitInstalled = true
            iconTabBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                fitIconTabBarItems()
            }
        }
        iconTabBar.post { fitIconTabBarItems() }
    }

    /**
     * Round 7: fit the five category tabs into the available row width —
     * at the 0.75 guide on the 832dp reference the column is 208dp while
     * 5 x (48dp + 4dp margins) + 16dp padding needs 276dp, so the markup
     * circle used to be clipped by the screen edge and the tools tab was
     * pushed off-screen entirely. The item (and its circular background)
     * shrinks only when the row would overflow; the icon padding tracks
     * the item size so the glyph stays centered.
     */
    private fun fitIconTabBarItems() {
        val bar = iconTabBar
        val count = bar.childCount
        if (count == 0) return
        val density = resources.displayMetrics.density
        val hostWidth = (bar.parent as? View)?.width?.takeIf { it > 0 } ?: bar.width
        if (hostWidth <= 0) return
        val margin = (2 * density).toInt()
        val available = hostWidth - bar.paddingLeft - bar.paddingRight
        val size = minOf((48 * density).toInt(), available / count - 2 * margin)
        if (size <= 0) return
        for (i in 0 until count) {
            val item = bar.getChildAt(i)
            val lp = item.layoutParams as LinearLayout.LayoutParams
            if (lp.width != size || lp.height != size) {
                lp.width = size
                lp.height = size
                item.layoutParams = lp
            }
            val icon = (item as? ViewGroup)?.getChildAt(0) as? ImageView ?: continue
            val iconSize = minOf((24 * density).toInt(), size - (8 * density).toInt())
            val pad = ((size - iconSize) / 2).coerceAtLeast(0)
            if (icon.paddingLeft != pad) icon.setPadding(pad, pad, pad, pad)
        }
    }

    private fun categoryTabIcon(category: EditorCategory): Int = when (category) {
        EditorCategory.CROP -> R.drawable.ic_crop_ratio
        EditorCategory.ADJUST -> R.drawable.ic_tune
        EditorCategory.FILTERS -> R.drawable.ic_filters
        EditorCategory.MARKUP -> R.drawable.ic_markup_brush
        EditorCategory.TOOLS -> R.drawable.ic_toolbox
    }

    private fun setCategoryTabsVisible(visible: Boolean) {
        categoryTabsShown = visible
        applyCategoryTabBars()
    }

    /**
     * Show either the text pill tabs (single-column) or the icon tab bar
     * (two-column right panel); both are hidden during sub-editing.
     */
    private fun applyCategoryTabBars() {
        val twoColumn =
            appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN
        val showPills = categoryTabsShown && !twoColumn
        categoryTabsScroll.isVisible = showPills
        categoryTabsTopDivider.isVisible = showPills
        categoryTabsBottomDivider.isVisible = showPills
        iconTabBar.isVisible = categoryTabsShown && twoColumn
    }

    /**
     * Edge-to-edge (ruling ⑥ round 3): the icon tab row is the topmost deck
     * content in the right column, so push it below the status bar — content
     * under the status bar loses its touches there.
     */
    private fun applyIconTabBarInset() {
        val baseTabPadding = (4 * resources.displayMetrics.density).toInt()
        // Round 12: the inset goes on the whole tools column, so an open
        // markup tool (icon row hidden) no longer slides under the status bar.
        MarkupPanelLayout.applyStatusInset(
            editorBottomDeck,
            iconTabBar,
            statusTopInset,
            baseTabPadding,
            appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
        )
        fitIconTabBarItems()
    }

    private fun isMarkupSubEditing(): Boolean =
        activeCategory == EditorCategory.MARKUP && annotationOverlayView.activeTool != MarkupTool.NONE

    /** Single-column options viewport (see [updateMarkupPanelHeight]). */
    private var markupOptionsFixedHeightPx = 0

    private val markupPanelViews by lazy {
        MarkupPanelLayout.Views(
            strip = stripMarkup as LinearLayout,
            toolsScroll = markupToolsScroll,
            toolsRow = markupToolsRow,
            verticalScroll = markupVerticalScroll,
            subtoolsScroll = markupSubtoolsScroll,
            optionsScroll = markupOptionsScroll,
            historyBar = markupHistoryBar as LinearLayout,
        )
    }

    private fun applyMarkupPanelOrder() {
        if (markupOptionsFixedHeightPx <= 0) {
            markupOptionsFixedHeightPx = (96 * resources.displayMetrics.density).toInt()
        }
        MarkupPanelLayout.applyOrder(
            markupPanelViews,
            twoColumn = appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
            subEditing = isMarkupSubEditing(),
            fixedOptionsHeightPx = markupOptionsFixedHeightPx,
            subtoolsHeightPx = (48 * resources.displayMetrics.density).toInt(),
        )
        CenteredStripRow.apply(
            markupToolsScroll,
            markupToolsRow,
            centred = appliedEditorMode != LargeScreenLayout.EditorLayoutMode.TWO_COLUMN,
        )
    }

    /** Main markup panel cell style, see [refreshMarkupGridCell]. */
    private var markupGridCell = MarkupPanelLayout.GridCell.REGULAR

    /**
     * Pick regular or compact markup grid cells from the height the tools
     * column leaves for the grid (between its top and the docked bottom bar),
     * so all five tools fit a short split pane without scrolling. Neither
     * input depends on the cells, so the choice cannot oscillate.
     */
    private fun refreshMarkupGridCell() {
        if (appliedEditorMode != LargeScreenLayout.EditorLayoutMode.TWO_COLUMN) return
        if (!markupVerticalScroll.isShown || isMarkupSubEditing()) return
        val cell = MarkupPanelLayout.gridCell(
            markupGridAvailableHeightPx(),
            MARKUP_TOOL_COUNT,
            regularMarkupCellHeightPx(),
        )
        if (cell == markupGridCell) return
        markupGridCell = cell
        if (activeCategory == EditorCategory.MARKUP) updateMarkupToolButtons()
    }

    /** Grid height left above the bottom bar, as if the tools column were not scrolled. */
    private fun markupGridAvailableHeightPx(): Int {
        val bar = findViewById<View>(R.id.actionBarContainer)
        if (bar == null || !bar.isShown) return 0
        val hostTop = IntArray(2).also { markupVerticalScroll.getLocationInWindow(it) }[1]
        val barTop = IntArray(2).also { bar.getLocationInWindow(it) }[1]
        val deck = editorBottomDeck as LinearLayout
        val scrolled = if (DeckScrollWrap.isWrapped(deck)) (deck.getChildAt(0) as ScrollView).scrollY else 0
        return barTop - (hostTop + scrolled) - markupVerticalScroll.paddingTop - markupVerticalScroll.paddingBottom
    }

    /** Height of a regular grid cell: 48dp circle, 4dp gap and one 11sp label line. */
    private fun regularMarkupCellHeightPx(): Int {
        val density = resources.displayMetrics.density
        val label = TextView(this).apply { textSize = 11f }
        return maxOf(
            resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size),
            ((48 + 4) * density).roundToInt() + label.lineHeight,
        )
    }

    /** Tools-column width in dp for the current two-column split. */
    private fun toolsColumnWidthDp(): Int =
        (resources.configuration.screenWidthDp * (1f - appliedCanvasFraction)).roundToInt()

    private fun applySubEditBarStyle() {
        SubEditBarStyle.apply(
            container = findViewById(R.id.actionBarContainer),
            closeText = subEditCancelButton,
            closeIcon = subEditCloseIcon,
            history = markupHistoryControls as? LinearLayout,
            doneText = subEditDoneButton,
            doneIcon = subEditDoneIcon,
            compact = isMarkupSubEditing() && LargeScreenLayout.compactSubEditBar(
                appliedEditorMode ?: LargeScreenLayout.EditorLayoutMode.SINGLE_COLUMN,
                toolsColumnWidthDp(),
            ),
            density = resources.displayMetrics.density,
        )
    }

    /**
     * Two-column Adjust tab, matching the Google Photos tablet reference
     * (google-fotos-tablet-design-4): one stacked row per parameter with the
     * icon chip on the left and a label-over-slider column that eats the
     * rest of the row width; every parameter stays visible and live at once.
     * The last-touched row's label turns yellow. Rows read and write the
     * shared [adjustParameters], so values survive split and tab switches.
     */
    private val adjustRowLabels = mutableMapOf<AdjustParam, TextView>()
    private var selectedAdjustRow: AdjustParam? = null

    private fun refreshAdjustRowSelection() {
        adjustRowLabels.forEach { (param, label) ->
            label.setTextColor(
                if (param == selectedAdjustRow) Color.parseColor("#FDD663")
                else Color.parseColor("#E0E0E0")
            )
        }
    }

    private fun buildAdjustVerticalList() {
        adjustVerticalList.removeAllViews()
        adjustRowLabels.clear()
        val density = resources.displayMetrics.density

        AdjustParam.values().forEach { param ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                minimumHeight = resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
                setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
            }

            // Icon chip with the circular background, as in design-4.
            val icon = ImageView(this).apply {
                val size = (36 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (12 * density).toInt()
                }
                setBackgroundResource(R.drawable.bg_circle_tool)
                val pad = (8 * density).toInt()
                setPadding(pad, pad, pad, pad)
                setImageResource(param.iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }

            // Label sits above the slider; the column takes all the width the
            // icon leaves over so the slider eats every remaining pixel.
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f,
                )
            }

            val name = TextView(this).apply {
                text = getString(param.labelRes)
                textSize = 13f
                setTextColor(Color.parseColor("#E0E0E0"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                gravity = Gravity.START
                isSingleLine = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }

            val slider = Slider(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                if (param.isBipolar) {
                    valueFrom = -100f
                    valueTo = 100f
                } else {
                    valueFrom = 0f
                    valueTo = 100f
                }
                stepSize = 1f
                value = getAdjustParamValue(param).toFloat()
                // Match the single-column dial slider chrome (activity XML attrs).
                thumbTintList = ColorStateList.valueOf(Color.parseColor("#A8C7FA"))
                setTrackActiveTintList(ColorStateList.valueOf(Color.parseColor("#A8C7FA")))
                setTrackInactiveTintList(ColorStateList.valueOf(Color.parseColor("#383838")))
                addOnChangeListener { _, v, fromUser ->
                    if (!fromUser) return@addOnChangeListener
                    setAdjustParamValue(param, v.toInt())
                    if (selectedAdjustRow != param) {
                        selectedAdjustRow = param
                        refreshAdjustRowSelection()
                    }
                    refreshBaseBitmap(debounceMs = 32)
                }
            }

            column.addView(name)
            column.addView(slider)
            row.addView(icon)
            row.addView(column)
            adjustRowLabels[param] = name
            adjustVerticalList.addView(row)
        }
        refreshAdjustRowSelection()
    }

    /** Localized text for a custom-shape import failure (round 11). */
    private fun shapeErrorMessage(error: CustomShapeParseResult.Error): String {
        val res = when (error.reason) {
            CustomShapeParseResult.Reason.EMPTY -> R.string.editor_shape_error_empty
            CustomShapeParseResult.Reason.TOO_LARGE -> R.string.editor_shape_error_too_large
            CustomShapeParseResult.Reason.NO_PATH_DATA -> R.string.editor_shape_error_no_path
            CustomShapeParseResult.Reason.INVALID_POLYGON -> R.string.editor_shape_error_polygon
            CustomShapeParseResult.Reason.INVALID_PATH -> R.string.editor_shape_error_invalid_path
            CustomShapeParseResult.Reason.INVALID_START -> R.string.editor_shape_error_start
            CustomShapeParseResult.Reason.ARC_UNSUPPORTED -> R.string.editor_shape_error_arc
            CustomShapeParseResult.Reason.UNSUPPORTED_COMMAND -> R.string.editor_shape_error_command
            CustomShapeParseResult.Reason.TOO_MANY_COMMANDS -> R.string.editor_shape_error_too_many
            CustomShapeParseResult.Reason.MISSING_COORDINATES -> R.string.editor_shape_error_coordinates
            CustomShapeParseResult.Reason.MISSING_ARGUMENTS -> R.string.editor_shape_error_arguments
            CustomShapeParseResult.Reason.NO_COMMANDS -> R.string.editor_shape_error_no_commands
            CustomShapeParseResult.Reason.DEGENERATE -> R.string.editor_shape_error_degenerate
        }
        // Extra format arguments are ignored by strings without placeholders.
        return getString(res, error.detail)
    }

    /**
     * Two-column keeps the 0° angle ruler under the photo, but only while
     * cropping (round 11): it used to stay there in every category, and the
     * canvas now stops above it, so other tools get the full height back.
     */
    private fun updateCropRulerVisibility() {
        cropRulerAnchor.isVisible =
            appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN &&
                activeCategory == EditorCategory.CROP
    }

    private fun switchCategory(category: EditorCategory) {
        activeCategory = category
        // All editor categories share the same dark canvas and action-bar colors.
        val foreground = Color.WHITE
        val deckColor = Color.BLACK
        editorBottomDeck.setBackgroundColor(deckColor)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars =
            androidx.core.graphics.ColorUtils.calculateLuminance(deckColor) > 0.5
        (cancelButton as TextView).setTextColor(foreground)
        subEditCancelButton.setTextColor(foreground)
        listOf(subEditUndoButton, subEditRedoButton, subEditClearButton).forEach {
            it.imageTintList = ColorStateList.valueOf(foreground)
        }
        setupCategoryTabs()

        stripCrop.isVisible = category == EditorCategory.CROP
        updateCropRulerVisibility()
        stripAdjust.isVisible = category == EditorCategory.ADJUST
        stripFilters.isVisible = category == EditorCategory.FILTERS
        stripMarkup.isVisible = category == EditorCategory.MARKUP
        stripTools.isVisible = category == EditorCategory.TOOLS

        // Crop guides only in CROP mode
        cropImageView.showCropGuides = (category == EditorCategory.CROP)
        annotationOverlayView.isMarkupRestrictedToCrop =
            activeCategory != EditorCategory.CROP && cropImageView.hasUserModifiedCrop
        annotationOverlayView.isVisible = true
        annotationOverlayView.invalidate()

        // Exit adjust slider if active
        if (activeAdjustParam != null) {
            activeAdjustParam = null
            updateAdjustToolItems()
            adjustCarouselScroll.isVisible = true
            adjustSliderLayout.isVisible = false
        }

        // In Google Photos (e.g. google-photos-markup.jpg), categories start in neutral state:
        // No tool is active, tool options are hidden, Category Tabs bar is visible, Cancel/Save copy action bar is visible.
        annotationOverlayView.activeTool = MarkupTool.NONE
        showMarkupToolOptions(MarkupTool.NONE)
        updateMarkupToolButtons()

        setCategoryTabsVisible(true)
        regularActionBar.isVisible = true
        subEditActionBar.isVisible = false
        markupHistoryBar.isVisible = false
        markupHistoryControls?.isVisible = false
        subEditSpacer.isVisible = true
        applySubEditBarStyle()
    }

    /**
     * Round 18: 比例 is a bare icon (no label, like the video editor), so the
     * chosen ratio goes into its TalkBack name.
     */
    private fun showCropRatio(label: CharSequence) {
        cropRatioItem.contentDescription = "${getString(R.string.editor_crop_aspect_ratios)}: $label"
    }

    /** Round 18: 翻转 has no label any more; the icon turns blue while flipped. */
    private fun updateFlipButtonUI() {
        cropFlipItem.isSelected = isFlippedHorizontal
        cropFlipIcon.imageTintList = ColorStateList.valueOf(
            if (isFlippedHorizontal) Color.parseColor("#A8C7FA") else Color.WHITE
        )
    }

    private fun isDirty(): Boolean {
        return abs(fineRotation) > 0.1f ||
                rotation != 0 ||
                isFlippedHorizontal ||
                currentFilter != ImageFilter.NONE ||
                !adjustParameters.isDefault ||
                annotationOverlayView.hasAnnotations() ||
                !cropImageView.watermarkText.isNullOrBlank() ||
                isFramingModified
    }

    private fun handleExitAttempt() {
        if (activeAdjustParam != null) {
            closeAdjustSlider()
            return
        }
        if (activeCategory == EditorCategory.MARKUP && annotationOverlayView.activeTool != MarkupTool.NONE) {
            exitMarkupSubEdit()
            return
        }
        if (!isDirty()) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.editor_discard_title)
            .setMessage(R.string.editor_discard_message)
            .setPositiveButton(R.string.editor_discard_confirm) { _, _ -> finish() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private class RatioEntry(val label: String, val ratio: Float)

    private fun ratioEntries(): List<RatioEntry> {
        val entries = mutableListOf<RatioEntry>()
        entries.add(RatioEntry(getString(R.string.editor_crop_free), 0f))
        val originalRatio = baseBitmap?.let { bmp ->
            if (bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else null
        }
        if (originalRatio != null && originalRatio > 0.01f) {
            entries.add(RatioEntry(getString(R.string.ratio_original), originalRatio))
        }
        entries.add(RatioEntry(getString(R.string.ratio_square), 1f))
        entries.add(RatioEntry(getString(R.string.ratio_4_3), 4f / 3f))
        entries.add(RatioEntry(getString(R.string.ratio_3_4), 3f / 4f))
        entries.add(RatioEntry(getString(R.string.ratio_16_9), 16f / 9f))
        entries.add(RatioEntry(getString(R.string.ratio_9_16), 9f / 16f))
        entries.add(RatioEntry(getString(R.string.ratio_3_2), 3f / 2f))
        entries.add(RatioEntry(getString(R.string.ratio_2_3), 2f / 3f))
        entries.add(RatioEntry(getString(R.string.ratio_5_7), 5f / 7f))
        return entries
    }

    private fun applyRatioEntry(label: String, ratio: Float) {
        val old = cropImageView.aspectRatio
        if (ratio == 0f) {
            cropImageView.aspectRatio = 0f
            cropImageView.computeCropRect()
            cropImageView.invalidate()
            // Choosing Free must never hide or swap the angle
            // ruler (ruling ⑥ round 3) — it lives in
            // cropRulerAnchor under the photo display area.
            cropAngleText.isVisible = true
            cropAngleRuler.isVisible = true
        } else {
            cropImageView.applyPresetRatio(ratio, old)
        }
        showCropRatio(label)
    }

    /**
     * Two-column aspect-ratio grid (ruling ⑥ round 4, design-2): three
     * chips per row, selected chip in the yellow pill. Row 1 mirrors the
     * reference (Free / Original / Square), presets and custom entries
     * follow; the "+ custom" chip opens the same custom-ratio dialog as the
     * single-column bottom sheet.
     */
    private fun buildCropRatioGrid() {
        cropRatioGrid.removeAllViews()
        val density = resources.displayMetrics.density
        val chipHeight = (48 * density).toInt()
        val cornerRadius = 12 * density

        val entries = mutableListOf<RatioEntry>()
        entries.addAll(ratioEntries())
        CustomCropRatioManager.getSavedRatios(this).forEach { custom ->
            entries.add(RatioEntry(custom.label, custom.ratio))
        }
        entries.add(RatioEntry("+ " + getString(R.string.ratio_custom), -1f))

        entries.chunked(3).forEach { chunk ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
            }
            chunk.forEach { item ->
                val selected = when {
                    item.ratio == -1f -> false
                    item.ratio == 0f -> cropImageView.aspectRatio == 0f
                    else -> abs(cropImageView.aspectRatio - item.ratio) < 0.01f
                }
                val chip = TextView(this).apply {
                    text = item.label
                    textSize = 13f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setTextColor(
                        if (selected) Color.parseColor("#1C1B1F")
                        else Color.parseColor("#B0B0B0")
                    )
                    background = if (selected) {
                        GradientDrawable().apply {
                            setColor(Color.parseColor("#FDD663"))
                            this.cornerRadius = cornerRadius
                        }
                    } else {
                        GradientDrawable().apply {
                            setColor(Color.TRANSPARENT)
                            this.cornerRadius = cornerRadius
                        }
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        0, chipHeight, 1f,
                    ).apply {
                        setMargins(
                            (4 * density).toInt(), (4 * density).toInt(),
                            (4 * density).toInt(), (4 * density).toInt(),
                        )
                    }
                    setOnClickListener {
                        if (item.ratio == -1f) {
                            showCustomRatioDialog()
                        } else {
                            applyRatioEntry(item.label, item.ratio)
                            buildCropRatioGrid()
                        }
                    }
                }
                rowLayout.addView(chip)
            }
            cropRatioGrid.addView(rowLayout)
        }
    }

    private fun showRatioBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val scrollView = androidx.core.widget.NestedScrollView(this)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1C1B1F"))
            setPadding(16, 24, 16, 32)
        }

        data class RatioItem(val label: String, val ratio: Float)
        val originalRatio = baseBitmap?.let { bmp ->
            if (bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else null
        }

        val ratios = mutableListOf<RatioItem>()
        ratios.add(RatioItem(getString(R.string.editor_crop_free), 0f))
        if (originalRatio != null && originalRatio > 0.01f) {
            ratios.add(RatioItem(getString(R.string.ratio_original), originalRatio))
        }
        ratios.add(RatioItem(getString(R.string.ratio_square), 1f))
        ratios.add(RatioItem(getString(R.string.ratio_4_3), 4f / 3f))
        ratios.add(RatioItem(getString(R.string.ratio_3_4), 3f / 4f))
        ratios.add(RatioItem(getString(R.string.ratio_16_9), 16f / 9f))
        ratios.add(RatioItem(getString(R.string.ratio_9_16), 9f / 16f))
        ratios.add(RatioItem(getString(R.string.ratio_3_2), 3f / 2f))
        ratios.add(RatioItem(getString(R.string.ratio_2_3), 2f / 3f))
        ratios.add(RatioItem(getString(R.string.ratio_5_7), 5f / 7f))

        // Custom Presets Header if saved
        val savedCustom = CustomCropRatioManager.getSavedRatios(this)
        if (savedCustom.isNotEmpty()) {
            val header = TextView(this).apply {
                text = getString(R.string.ratio_custom_presets_header)
                textSize = 12f
                setTextColor(Color.parseColor("#8E9192"))
                setPadding(24, 24, 24, 8)
            }
            list.addView(header)

            savedCustom.forEach { custom ->
                val tv = TextView(this).apply {
                    text = custom.label
                    textSize = 15f
                    setPadding(24, 20, 24, 20)
                    val isSelected = abs(cropImageView.aspectRatio - custom.ratio) < 0.01f
                    setTextColor(if (isSelected) Color.parseColor("#A8C7FA") else Color.WHITE)
                    setOnClickListener {
                        val old = cropImageView.aspectRatio
                        cropImageView.applyPresetRatio(custom.ratio, old)
                        showCropRatio(custom.label)
                        dialog.dismiss()
                    }
                    setOnLongClickListener {
                        MaterialAlertDialogBuilder(this@ImageEditorActivity)
                            .setMessage(getString(R.string.editor_ratio_delete_confirm, custom.label))
                            .setPositiveButton(R.string.delete) { _, _ ->
                                CustomCropRatioManager.deleteRatio(this@ImageEditorActivity, custom.ratio)
                                dialog.dismiss()
                                showRatioBottomSheet()
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                        true
                    }
                }
                list.addView(tv)
            }
        }

        ratios.forEach { item ->
            val tv = TextView(this).apply {
                text = item.label
                textSize = 15f
                setPadding(24, 20, 24, 20)
                val isSelected = (item.ratio == 0f && cropImageView.aspectRatio == 0f) ||
                        (item.ratio > 0f && abs(cropImageView.aspectRatio - item.ratio) < 0.01f)
                setTextColor(if (isSelected) Color.parseColor("#A8C7FA") else Color.WHITE)
                setOnClickListener {
                    val old = cropImageView.aspectRatio
                    if (item.ratio == 0f) {
                        cropImageView.aspectRatio = 0f
                        cropImageView.computeCropRect()
                        cropImageView.invalidate()
                        // Choosing Free must never hide or swap the angle
                        // ruler (ruling ⑥ round 3) — it lives in
                        // cropRulerAnchor under the photo display area.
                        cropAngleText.isVisible = true
                        cropAngleRuler.isVisible = true
                    } else {
                        cropImageView.applyPresetRatio(item.ratio, old)
                    }
                    showCropRatio(item.label)
                    dialog.dismiss()
                }
            }
            list.addView(tv)
        }

        val customBtn = TextView(this).apply {
            text = "+ " + getString(R.string.ratio_custom)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A8C7FA"))
            setPadding(24, 24, 24, 20)
            setOnClickListener {
                dialog.dismiss()
                showCustomRatioDialog()
            }
        }
        list.addView(customBtn)

        scrollView.addView(list)
        dialog.setContentView(scrollView)
        dialog.applyWideScreenCap()
        dialog.show()
    }

    private fun showCustomRatioDialog() {
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * density).toInt(), pad, 0)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val widthInput = TextInputEditText(this).apply {
            hint = getString(R.string.ratio_custom_width)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val colonTv = TextView(this).apply {
            text = " : "
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
        }

        val heightInput = TextInputEditText(this).apply {
            hint = getString(R.string.ratio_custom_height)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        row.addView(widthInput)
        row.addView(colonTv)
        row.addView(heightInput)
        container.addView(row)

        val labelInput = TextInputEditText(this).apply {
            hint = getString(R.string.editor_ratio_name_hint)
            setPadding(0, (16 * density).toInt(), 0, (8 * density).toInt())
        }
        container.addView(labelInput)

        val saveCheckBox = android.widget.CheckBox(this).apply {
            text = getString(R.string.ratio_custom_save)
            isChecked = true
            setTextColor(Color.WHITE)
        }
        container.addView(saveCheckBox)

        val importFileBtn = TextView(this).apply {
            text = getString(R.string.editor_ratio_import_file)
            setTextColor(Color.parseColor("#A8C7FA"))
            textSize = 13f
            setPadding(0, (12 * density).toInt(), 0, (8 * density).toInt())
            setOnClickListener {
                pickRatioConfigLauncher.launch("*/*")
            }
        }
        container.addView(importFileBtn)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ratio_custom_title)
            .setView(container)
            .setPositiveButton(R.string.editor_ratio_apply) { _, _ ->
                val w = widthInput.text?.toString()?.toFloatOrNull()
                val h = heightInput.text?.toString()?.toFloatOrNull()
                if (w == null || h == null || !CustomCropRatioManager.validate(w, h)) {
                    Toast.makeText(this, R.string.ratio_custom_error, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val ratio = w / h
                val customName = labelInput.text?.toString()?.takeIf { it.isNotBlank() }
                val label = CustomCropRatioManager.formatLabel(w, h, customName)

                if (saveCheckBox.isChecked) {
                    CustomCropRatioManager.saveRatio(this, CustomCropRatioManager.CustomRatio(label, w, h))
                }

                val old = cropImageView.aspectRatio
                cropImageView.applyPresetRatio(ratio, old)
                showCropRatio(label)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setupAdjustControls() {
        updateAdjustToolItems()

        adjustSlider.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            val param = activeAdjustParam ?: return@addOnChangeListener
            val intVal = value.toInt()
            adjustValueText.text = if (intVal > 0 && param.isBipolar) "+$intVal" else "$intVal"

            setAdjustParamValue(param, intVal)
            refreshBaseBitmap(debounceMs = 32)
        }

        adjustSlider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {}

            override fun onStopTrackingTouch(slider: Slider) {
                refreshBaseBitmap(debounceMs = 0)
                updateAdjustToolItems()
            }
        })

        adjustResetButton.setOnClickListener {
            val param = activeAdjustParam ?: return@setOnClickListener
            adjustSlider.value = 0f
            adjustValueText.text = "0"
            setAdjustParamValue(param, 0)
            refreshBaseBitmap(debounceMs = 0)
            updateAdjustToolItems()
        }
    }

    private fun getAdjustParamValue(param: AdjustParam): Int = when (param) {
        AdjustParam.SATURATION -> adjustParameters.saturation
        AdjustParam.CONTRAST -> adjustParameters.contrast
        AdjustParam.TEMPERATURE -> adjustParameters.temperature
        AdjustParam.SHARPEN -> adjustParameters.sharpen
    }

    private fun setAdjustParamValue(param: AdjustParam, value: Int) {
        adjustParameters = when (param) {
            AdjustParam.SATURATION -> adjustParameters.copy(saturation = value)
            AdjustParam.CONTRAST -> adjustParameters.copy(contrast = value)
            AdjustParam.TEMPERATURE -> adjustParameters.copy(temperature = value)
            AdjustParam.SHARPEN -> adjustParameters.copy(sharpen = value)
        }
    }

    /** Shared caption layout for editor icons and thumbnails. */
    private fun editorToolCaption(labelRes: Int, color: Int): TextView = TextView(this).apply {
        text = getString(labelRes)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        gravity = Gravity.CENTER_HORIZONTAL
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
            resources.getDimension(R.dimen.editor_tool_label_size))
        setTextColor(color)
        setPadding(0, resources.getDimensionPixelSize(R.dimen.editor_tool_label_gap), 0, 0)
    }

    /** Reserve enough width for the widest translated caption, not only the icon. */
    private fun editorToolItemWidth(labelResources: List<Int>, horizontalPadding: Int =
        resources.getDimensionPixelSize(R.dimen.editor_tool_horizontal_padding)): Int {
        val label = editorToolCaption(labelResources.first(), Color.WHITE)
        val textWidth = labelResources.maxOf { label.paint.measureText(getString(it)) }
        return maxOf(resources.getDimensionPixelSize(R.dimen.editor_tool_item_min_width),
            kotlin.math.ceil(textWidth).toInt() + 2 * horizontalPadding)
    }

    /** 调整 row cell width, wide enough for the 【工具】 labels too (round 16 ②). */
    private fun toolsItemWidth(): Int = editorToolItemWidth(
        AdjustParam.values().map { it.labelRes } + listOf(R.string.id_photo_title, R.string.editor_watermark),
        (12 * resources.displayMetrics.density).toInt(),
    )

    private fun updateAdjustToolItems() {
        adjustToolItemsLayout.removeAllViews()
        val density = resources.displayMetrics.density
        // Adjust controls used 12dp on each side; filters and markup used 8dp.
        val itemWidth = editorToolItemWidth(AdjustParam.values().map { it.labelRes }, (12 * density).toInt())

        AdjustParam.values().forEach { param ->
            val isApplied = getAdjustParamValue(param) != 0
            // Avoid View.isSelected shadowing the outer selection value in apply blocks.
            val selectedParam = activeAdjustParam == param

            val itemLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(itemWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                minimumHeight = resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
                isClickable = true
                isFocusable = true
                isSelected = selectedParam
                contentDescription = getString(param.labelRes)
                setOnClickListener {
                    selectAdjustParam(param)
                }
            }

            val iconCircle = FrameLayout(this).apply {
                val size = resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                background = markupBackground(selectedParam, circle = true)

                val iv = ImageView(this@ImageEditorActivity).apply {
                    val iconSize = resources.getDimensionPixelSize(R.dimen.editor_tool_icon_size)
                    layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                        gravity = Gravity.CENTER
                    }
                    setImageResource(param.iconRes)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = ColorStateList.valueOf(
                        Color.WHITE
                    )
                }
                addView(iv)

                // Google Photos applied indicator dot
                if (isApplied && !selectedParam) {
                    val dot = View(this@ImageEditorActivity).apply {
                        val dotSize = (8 * density).toInt()
                        layoutParams = FrameLayout.LayoutParams(dotSize, dotSize).apply {
                            gravity = Gravity.TOP or Gravity.END
                            setMargins(0, (4 * density).toInt(), (4 * density).toInt(), 0)
                        }
                        setBackgroundResource(R.drawable.bg_circle_tool_selected)
                    }
                    addView(dot)
                }
            }

            val label = editorToolCaption(param.labelRes,
                if (isApplied || selectedParam) Color.WHITE else Color.parseColor("#B0B0B0")).apply {
                // A fixed measured column and text gravity align every translated
                // caption with the independently centered 48dp icon target.
                layoutParams = LinearLayout.LayoutParams(itemWidth, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                gravity = Gravity.CENTER_HORIZONTAL
                textAlignment = View.TEXT_ALIGNMENT_GRAVITY
                setSingleLine(true)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }

            itemLayout.addView(iconCircle)
            itemLayout.addView(label)
            adjustToolItemsLayout.addView(itemLayout)
        }
    }

    private fun selectAdjustParam(param: AdjustParam) {
        activeAdjustParam = param
        updateAdjustToolItems()

        adjustCarouselScroll.isVisible = false
        adjustSliderLayout.isVisible = true

        // Category Tabs automatically disappear in sub-editing mode
        setCategoryTabsVisible(false)
        regularActionBar.isVisible = false
        subEditActionBar.isVisible = true
        subEditUndoButton.isVisible = false
        subEditRedoButton.isVisible = false
        subEditClearButton.isVisible = false
        subEditCancelButton.setText(R.string.cancel)
        subEditCancelButton.contentDescription = getString(R.string.cancel)
        subEditCancelButton.isEnabled = true
        subEditCancelButton.alpha = 1f

        val initialVal = getAdjustParamValue(param)
        subEditCancelButton.setOnClickListener {
            // Revert slider change
            setAdjustParamValue(param, initialVal)
            refreshBaseBitmap()
            closeAdjustSlider()
        }
        subEditDoneButton.setOnClickListener {
            closeAdjustSlider()
        }

        adjustActiveParamTitle.text = getString(param.labelRes)

        if (param.isBipolar) {
            adjustSlider.valueFrom = -100f
            adjustSlider.valueTo = 100f
            adjustSlider.stepSize = 1f
        } else {
            adjustSlider.valueFrom = 0f
            adjustSlider.valueTo = 100f
            adjustSlider.stepSize = 1f
        }

        val curVal = initialVal
        adjustSlider.value = curVal.toFloat()
        adjustValueText.text = if (curVal > 0 && param.isBipolar) "+$curVal" else "$curVal"
    }

    private fun closeAdjustSlider() {
        activeAdjustParam = null
        updateAdjustToolItems()
        adjustCarouselScroll.isVisible = true
        adjustSliderLayout.isVisible = false
        // Category Tabs bar reappears when exiting sub-editing mode
        setCategoryTabsVisible(true)
        regularActionBar.isVisible = true
        subEditActionBar.isVisible = false
    }

    private fun setupFilterCards() {
        filtersContainer.removeAllViews()
        filtersVerticalList.removeAllViews()
        filtersIntensityHost.removeAllViews()
        filtersIntensityHost.isVisible = false
        val density = resources.displayMetrics.density

        // Right column (ruling ⑥ round 3): one row of three square preview
        // cells, with the intensity slider under the selected row.
        if (filtersVerticalScroll.isVisible) {
            buildFilterGrid(density)
            return
        }

        val itemWidth = editorToolItemWidth(filterEntries.map { it.second })
        filterEntries.forEach { (filter, labelRes) ->
            val cell = buildFilterCell(filter, labelRes, density, 56)
            cell.layoutParams = LinearLayout.LayoutParams(
                itemWidth, LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            filtersContainer.addView(cell)
        }
        // Single column (portrait phones): the same strength slider the grid shows
        // under the selected row, placed above the chips; "None" has no strength.
        if (currentFilter != ImageFilter.NONE) {
            filtersIntensityHost.addView(buildFilterIntensityRow(density))
            filtersIntensityHost.isVisible = true
        }
    }

    /** Three-column grid of square previews (Google Photos tablet style). */
    private fun buildFilterGrid(density: Float) {
        // Round 6: fixed 64dp previews touched each other in the narrow
        // two-column pane (~59dp cells at the 0.75 guide). Size the card to
        // the real cell share minus a 14dp gap, and space the cells/rows.
        val gapDp = 14
        val listWdp = filtersVerticalList.width / density
        if (listWdp <= 0f) {
            // The first build can run from onCreate before the first layout
            // pass; a fixed 64dp fallback overflows the real ~52dp cells
            // (neighbouring borders touch and the card radius is clipped)
            // until something rebuilds the grid. Size the cards from the
            // real width as soon as the list has been laid out (round 9).
            filtersVerticalList.addOnLayoutChangeListener(
                object : View.OnLayoutChangeListener {
                    override fun onLayoutChange(
                        v: View, l: Int, t: Int, r: Int, b: Int,
                        ol: Int, ot: Int, or_: Int, ob: Int,
                    ) {
                        v.removeOnLayoutChangeListener(this)
                        setupFilterCards()
                    }
                },
            )
            return
        }
        val cardSizeDp = minOf(64, (listWdp / 3 - gapDp).toInt().coerceAtLeast(40))
        val marginPx = (6 * density).toInt()
        val rowMarginPx = (8 * density).toInt()
        var row: LinearLayout? = null
        filterEntries.forEachIndexed { index, (filter, labelRes) ->
            if (index % 3 == 0) {
                val created = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        bottomMargin = rowMarginPx
                    }
                }
                filtersVerticalList.addView(created)
                row = created
            }
            val currentRow = row ?: return@forEachIndexed
            val cell = buildFilterCell(filter, labelRes, density, cardSizeDp)
            cell.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f,
            ).apply {
                setMargins(marginPx, 0, marginPx, 0)
            }
            currentRow.addView(cell)
        }

        // The strength slider sits directly under the selected filter's row.
        if (currentFilter != ImageFilter.NONE) {
            val selectedIndex = filterEntries.indexOfFirst { it.first == currentFilter }
            if (selectedIndex >= 0) {
                filtersVerticalList.addView(
                    buildFilterIntensityRow(density),
                    (selectedIndex / 3) + 1,
                )
            }
        }
    }

    /** Square preview + caption cell shared by the chips row and the grid. */
    private fun buildFilterCell(
        filter: ImageFilter,
        labelRes: Int,
        density: Float,
        cardSizeDp: Int,
    ): LinearLayout {
        val isSelected = currentFilter == filter
        val itemLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                currentFilter = filter
                setupFilterCards()
                refreshBaseBitmap()
            }
        }

        val card = MaterialCardView(this).apply {
            radius = 8 * density
            val cardSize = (cardSizeDp * density).toInt()
            layoutParams = LinearLayout.LayoutParams(cardSize, cardSize)
            cardElevation = 0f
            strokeWidth = if (isSelected) (2.5f * density).toInt() else 0
            strokeColor = Color.parseColor("#A8C7FA")
            setCardBackgroundColor(Color.parseColor("#222222"))

            val thumb = filterThumbnails?.get(filter)
            if (thumb != null) {
                val iv = ImageView(this@ImageEditorActivity).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(thumb)
                }
                addView(iv)

                if (isSelected) {
                    val checkBadge = ImageView(this@ImageEditorActivity).apply {
                        val badgeSize = (20 * density).toInt()
                        layoutParams = FrameLayout.LayoutParams(badgeSize, badgeSize).apply {
                            gravity = Gravity.BOTTOM or Gravity.END
                            setMargins(0, 0, (4 * density).toInt(), (4 * density).toInt())
                        }
                        setBackgroundResource(R.drawable.bg_circle_tool_selected)
                        setImageResource(R.drawable.ic_check)
                        imageTintList = ColorStateList.valueOf(Color.parseColor("#001D35"))
                        setPadding((2 * density).toInt(), (2 * density).toInt(), (2 * density).toInt(), (2 * density).toInt())
                    }
                    addView(checkBadge)
                }
            } else {
                val iv = ImageView(this@ImageEditorActivity).apply {
                    val iconSize = (24 * density).toInt()
                    layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                        gravity = Gravity.CENTER
                    }
                    setImageResource(if (isSelected) R.drawable.ic_check else R.drawable.ic_image)
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                }
                addView(iv)
            }
        }

        val label = editorToolCaption(labelRes,
            if (isSelected) Color.WHITE else Color.parseColor("#A0A0A0"))

        itemLayout.addView(card)
        itemLayout.addView(label)
        return itemLayout
    }

    /** Strength slider rendered under the selected filter's grid row. */
    private fun buildFilterIntensityRow(density: Float): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setPadding(
                (4 * density).toInt(), 0,
                (4 * density).toInt(), (4 * density).toInt(),
            )

            addView(TextView(this@ImageEditorActivity).apply {
                text = getString(R.string.editor_filter_intensity)
                textSize = 12f
                setTextColor(Color.parseColor("#A0A0A0"))
                layoutParams = LinearLayout.LayoutParams(
                    (52 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })

            addView(Slider(this@ImageEditorActivity).apply {
                contentDescription = getString(R.string.editor_filter_intensity)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f,
                ).apply { marginStart = (4 * density).toInt() }
                valueFrom = 0f
                valueTo = 100f
                stepSize = 1f
                value = filterIntensity.toFloat()
                thumbTintList = ColorStateList.valueOf(Color.parseColor("#A8C7FA"))
                setTrackActiveTintList(ColorStateList.valueOf(Color.parseColor("#A8C7FA")))
                setTrackInactiveTintList(ColorStateList.valueOf(Color.parseColor("#383838")))
                addOnChangeListener { _, v, fromUser ->
                    if (!fromUser) return@addOnChangeListener
                    filterIntensity = v.toInt()
                    refreshBaseBitmap(debounceMs = 32)
                }
            })
        }

    private fun setupMarkupControls() {
        updateMarkupToolButtons()
    }

    private fun markupBackground(selected: Boolean, circle: Boolean = false): android.graphics.drawable.Drawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = if (circle) android.graphics.drawable.GradientDrawable.OVAL else android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 24f * resources.displayMetrics.density
            // Match the editor's selected category and neutral tool backgrounds.
            setColor(Color.parseColor(if (selected) "#383838" else "#282A2C"))
        }

    private fun updateMarkupToolButtons() {
        // Host the row first (grid vs. one scrolling row, round 12).
        applyMarkupPanelOrder()
        markupToolsRow.removeAllViews()
        val density = resources.displayMetrics.density

        val tools = listOf(
            MarkupTool.DOODLE to (R.string.editor_markup_doodle to R.drawable.ic_markup_brush),
            MarkupTool.SHAPES to (R.string.editor_markup_shapes to R.drawable.ic_markup_shapes),
            MarkupTool.TEXT to (R.string.editor_markup_text to R.drawable.ic_markup_text),
            MarkupTool.MOSAIC to (R.string.editor_markup_mosaic to R.drawable.ic_markup_mosaic),
            MarkupTool.STICKER to (R.string.editor_markup_sticker to R.drawable.ic_markup_sticker),
        )

        // Reserve the same width for every tool, using the widest bold label so
        // changing selection does not shift adjacent tools in any locale.
        val compact = activeCategory == EditorCategory.MARKUP && annotationOverlayView.activeTool != MarkupTool.NONE
        val measuringLabel = TextView(this).apply {
            textSize = if (compact) 14f else 11f
            setTypeface(null, Typeface.BOLD)
        }
        val itemWidth = maxOf(resources.getDimensionPixelSize(R.dimen.editor_tool_item_min_width),
            kotlin.math.ceil(tools.maxOf { measuringLabel.paint.measureText(getString(it.second.first)) }).toInt() +
                2 * resources.getDimensionPixelSize(R.dimen.editor_tool_horizontal_padding))

        // Two-column (ruling ⑥ round 4, google-fotos-tablet-design-6): the
        // sub-tools flow as a grid, three per row (Pen/Highlighter/Text…);
        // the option rows below (mosaic strength, palettes) are untouched.
        val twoColumn = appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN
        // Round 12: grid only for the main panel; an open tool switches in one row.
        val grid = MarkupPanelLayout.usesGrid(twoColumn, compact)
        // Short split pane: circle with the label beside it, so all rows fit.
        val compactCells = grid && markupGridCell == MarkupPanelLayout.GridCell.COMPACT
        val builtItems = mutableListOf<LinearLayout>()

        tools.forEach { (tool, pair) ->
            val (labelRes, iconRes) = pair
            val selected = annotationOverlayView.activeTool == tool
            val itemLayout = LinearLayout(this).apply {
                orientation = if (compactCells) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                // Compact cells start-align so the circles line up in columns.
                gravity = if (compactCells) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    itemWidth, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                // Grid cells are equal shares of the strip (round 12: halves
                // of a >= 200dp tools column): keep the floor and the side
                // padding below that share so minimumWidth can never re-inflate
                // the row past the viewport and clip a cell.
                minimumWidth = if (grid) {
                    (56 * density).toInt()
                } else {
                    resources.getDimensionPixelSize(R.dimen.editor_tool_item_min_width)
                }
                minimumHeight = if (compactCells) {
                    (MarkupPanelLayout.COMPACT_CELL_HEIGHT_DP * density).toInt()
                } else {
                    resources.getDimensionPixelSize(R.dimen.editor_tool_touch_size)
                }
                val cellPadH = if (grid) 4 else 8
                // Compact cells keep only the start padding: the label needs
                // the width (84dp half of a 200dp tools column).
                val cellPadEnd = if (compactCells) 0 else cellPadH
                setPadding((cellPadH * density).toInt(), 0, (cellPadEnd * density).toInt(), 0)
                isClickable = true
                isFocusable = true
                isSelected = selected
                if (compact && selected) background = markupBackground(true)
                contentDescription = getString(labelRes)
                val outValue = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                foreground = getDrawable(outValue.resourceId)
                setOnClickListener {
                    selectMarkupTool(tool)
                }
            }

            val circle = FrameLayout(this).apply {
                val size = ((if (compact) 24 else if (compactCells) 28 else 48) * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size)
                background = markupBackground(selected, circle = true)

                val iv = ImageView(this@ImageEditorActivity).apply {
                    val iconSize = ((if (compact) 20 else if (compactCells) 18 else 24) * density).toInt()
                    layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                        gravity = Gravity.CENTER
                    }
                    setImageResource(iconRes)
                    imageTintList = ColorStateList.valueOf(
                        if (compact && !selected) Color.parseColor("#B0B0B0") else Color.WHITE
                    )
                }
                addView(iv)
            }

            val label = TextView(this).apply {
                text = getString(labelRes)
                layoutParams = if (compactCells) {
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { marginStart = (4 * density).toInt() }
                } else {
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
                gravity = Gravity.CENTER
                setSingleLine(true)
                ellipsize = android.text.TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                textSize = if (compact) 14f else 11f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else Color.parseColor(if (compact) "#A0A0A0" else "#B0B0B0"))
                setPadding(0, if (compact || compactCells) 0 else (4 * density).toInt(), 0, 0)
            }

            if (!compact) itemLayout.addView(circle)
            itemLayout.addView(label)
            builtItems += itemLayout
        }

        if (grid) {
            MarkupPanelLayout.fillGrid(markupToolsRow, builtItems)
        } else {
            builtItems.forEach { markupToolsRow.addView(it) }
            val selectedItem = builtItems.firstOrNull { it.isSelected }
            if (selectedItem != null) markupToolsScroll.post {
                markupToolsScroll.smoothScrollTo(
                    selectedItem.left - (markupToolsScroll.width - selectedItem.width) / 2, 0
                )
            }
        }
    }

    private fun updateMarkupHistoryButtons() {
        val undo = annotationOverlayView.canUndo()
        val redo = annotationOverlayView.canRedo()
        val clear = annotationOverlayView.hasAnnotations()
        subEditUndoButton.isEnabled = undo
        subEditUndoButton.alpha = if (undo) 1f else 0.4f
        subEditRedoButton.isEnabled = redo
        subEditRedoButton.alpha = if (redo) 1f else 0.4f
        subEditClearButton.isEnabled = clear
        subEditClearButton.alpha = if (clear) 1f else 0.4f
    }

    /** Keep Close/Done fixed; exchange the middle subtool and history groups. */
    private fun swapMarkupToolbarGroups() {
        val top = markupHistoryBar as LinearLayout
        val bottom = subEditActionBar as LinearLayout
        val controls = markupSubtoolsScroll
        val index = bottom.indexOfChild(controls)
        check(index >= 0)
        bottom.removeView(controls)
        val history = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (button in listOf(subEditUndoButton, subEditRedoButton, subEditClearButton)) {
            top.removeView(button)
            history.addView(button)
        }
        history.isVisible = false
        markupHistoryControls = history
        bottom.addView(history, index, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        top.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
    }

    private fun selectMarkupTool(tool: MarkupTool) {

        annotationOverlayView.activeTool = tool
        updateMarkupToolButtons()
        showMarkupToolOptions(tool)

        if (tool != MarkupTool.NONE) {
            // Only the editor-level categories disappear; all five Markup tools remain available.
            setCategoryTabsVisible(false)
            regularActionBar.isVisible = false
            subEditActionBar.isVisible = true
            // markupHistoryBar visibility: MarkupPanelLayout.applyOrder.
            markupHistoryControls?.isVisible = true
            subEditSpacer.isVisible = false

            subEditCancelButton.setText(R.string.editor_markup_close)
            subEditCancelButton.contentDescription = getString(R.string.editor_markup_close)
            subEditCancelButton.isEnabled = true
            subEditCancelButton.alpha = 1f
            subEditCancelButton.setOnClickListener { exitMarkupSubEdit() }
            subEditUndoButton.isVisible = true
            subEditRedoButton.isVisible = true
            subEditClearButton.isVisible = true
            applySubEditBarStyle()
            updateMarkupHistoryButtons()
            subEditUndoButton.setOnClickListener {
                if (annotationOverlayView.undo()) showMarkupToolOptions(annotationOverlayView.activeTool)
            }
            subEditRedoButton.setOnClickListener {
                if (annotationOverlayView.redo()) showMarkupToolOptions(annotationOverlayView.activeTool)
            }
            subEditClearButton.setOnClickListener { annotationOverlayView.clear() }
            subEditDoneButton.setOnClickListener {
                exitMarkupSubEdit()
            }
        } else {
            exitMarkupSubEdit()
        }
    }

    private fun exitMarkupSubEdit() {
        annotationOverlayView.activeTool = MarkupTool.NONE
        updateMarkupToolButtons()
        showMarkupToolOptions(MarkupTool.NONE)
        setCategoryTabsVisible(true)
        regularActionBar.isVisible = true
        subEditActionBar.isVisible = false
        markupHistoryBar.isVisible = false
        markupHistoryControls?.isVisible = false
        subEditSpacer.isVisible = true
        applySubEditBarStyle()
    }

    /** Each section owns its own scroll direction; sliders never live in a horizontal scroller. */
    private fun addMarkupSection(title: Int, horizontal: Boolean, showTitle: Boolean = true, build: () -> Unit) {
        val start = markupOptionsContent.childCount
        build()
        val children = mutableListOf<View>()
        while (markupOptionsContent.childCount > start) {
            val child = markupOptionsContent.getChildAt(start)
            markupOptionsContent.removeViewAt(start)
            children.add(child)
        }
        if (children.isEmpty()) return
        val density = resources.displayMetrics.density
        val section = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (showTitle) section.addView(TextView(this).apply {
            text = getString(title)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelMedium)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
        })
        if (horizontal) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            children.forEach { child -> row.addView(child) }
            val scroller = HorizontalScrollView(this).apply {
                // Preserve horizontal scrolling and the edge hint without a persistent thumb.
                isHorizontalScrollBarEnabled = false
                isHorizontalFadingEdgeEnabled = true
                setFadingEdgeLength((20 * density).toInt())
                addView(row)
            }
            section.addView(scroller, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            scroller.post {
                fun selectedIn(view: View): View? {
                    if ((view is Chip && view.isChecked) || (view is MaterialCardView && view.isSelected)) return view
                    if (view is android.view.ViewGroup) {
                        for (i in 0 until view.childCount) selectedIn(view.getChildAt(i))?.let { return it }
                    }
                    return null
                }
                val selected = selectedIn(row)
                if (selected != null) {
                    val bounds = android.graphics.Rect()
                    selected.getDrawingRect(bounds)
                    row.offsetDescendantRectToMyCoords(selected, bounds)
                    val left = scroller.scrollX
                    val right = left + scroller.width
                    if (bounds.left < left || bounds.right > right) {
                        scroller.scrollTo((bounds.centerX() - scroller.width / 2).coerceAtLeast(0), 0)
                    }
                }
            }
        } else {
            children.forEach { child -> section.addView(child, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)) }
        }
        markupOptionsContent.addView(section)
    }

    private fun updateMarkupPanelHeight() {
        val screenHeight = findViewById<View>(R.id.editorRootLayout).height.takeIf { it > 0 }
            ?: resources.displayMetrics.heightPixels
        // Keep the viewport independent of the selected tool and expanded sections.
        // Otherwise the deck resizes the image and its annotation coordinate mapping.
        // A compact fixed viewport avoids a large empty gap for single-row pages.
        // Longer pages remain internally scrollable, including at larger font scales.
        // Round 12: two-column lets the options flow in the scrolling tools
        // column instead (MarkupPanelLayout.applyOrder).
        markupOptionsFixedHeightPx =
            minOf((96 * resources.displayMetrics.density).toInt(), (screenHeight * 0.16f).toInt())
        applyMarkupPanelOrder()
    }

    private data class MarkupSubtoolItem(val key: MarkupSubtool, val label: Int, val icon: Int)

    private fun markupSubtools(tool: MarkupTool): List<MarkupSubtoolItem> = when (tool) {
        MarkupTool.DOODLE -> buildList {
            add(MarkupSubtoolItem(MarkupSubtool.BRUSH, R.string.markup_brush_section, R.drawable.ic_markup_brush))
            add(MarkupSubtoolItem(MarkupSubtool.WIDTH, R.string.editor_markup_stroke_width, R.drawable.ic_markup_width))
            add(MarkupSubtoolItem(MarkupSubtool.COLOR, R.string.markup_color_section, R.drawable.ic_markup_palette))
            if (annotationOverlayView.activeCustomBrush != null)
                add(MarkupSubtoolItem(MarkupSubtool.ADVANCED, R.string.markup_advanced, R.drawable.ic_adjust))
        }
        MarkupTool.SHAPES -> listOf(
            MarkupSubtoolItem(MarkupSubtool.SHAPE, R.string.markup_shape_section, R.drawable.ic_markup_shapes),
            MarkupSubtoolItem(MarkupSubtool.STYLE, R.string.markup_style_section, R.drawable.ic_markup_fill),
            MarkupSubtoolItem(MarkupSubtool.WIDTH, R.string.editor_markup_stroke_width, R.drawable.ic_markup_width),
            MarkupSubtoolItem(MarkupSubtool.COLOR, R.string.markup_color_section, R.drawable.ic_markup_palette),
        )
        MarkupTool.TEXT -> listOf(
            MarkupSubtoolItem(MarkupSubtool.TEXT, R.string.markup_text_section, R.drawable.ic_markup_text),
            MarkupSubtoolItem(MarkupSubtool.FONT, R.string.markup_font, R.drawable.ic_markup_font),
            MarkupSubtoolItem(MarkupSubtool.ALIGNMENT, R.string.markup_alignment, R.drawable.ic_markup_align_center),
            MarkupSubtoolItem(MarkupSubtool.BACKGROUND, R.string.editor_markup_text_bg, R.drawable.ic_markup_fill),
            MarkupSubtoolItem(MarkupSubtool.COLOR, R.string.markup_color_section, R.drawable.ic_markup_palette),
        )
        MarkupTool.MOSAIC -> listOf(
            MarkupSubtoolItem(MarkupSubtool.EFFECT, R.string.markup_effect_section, R.drawable.ic_markup_mosaic),
            MarkupSubtoolItem(MarkupSubtool.WIDTH, R.string.editor_markup_mosaic_brush, R.drawable.ic_markup_width),
        )
        MarkupTool.STICKER -> listOf(
            MarkupSubtoolItem(MarkupSubtool.STICKER_PRESET, R.string.markup_preset_stickers, R.drawable.ic_markup_sticker),
            MarkupSubtoolItem(MarkupSubtool.STICKER_CUSTOM, R.string.markup_custom_stickers, R.drawable.ic_image),
        )
        MarkupTool.NONE -> emptyList()
    }

    private fun showMarkupToolOptions(tool: MarkupTool) {
        // A late import callback must not replace the dock for a different tool.
        if (tool != MarkupTool.NONE && (activeCategory != EditorCategory.MARKUP ||
                annotationOverlayView.activeTool != tool)) return
        val items = if (activeCategory == EditorCategory.MARKUP) markupSubtools(tool) else emptyList()
        val current = markupSubtoolByTool[tool]?.takeIf { selected -> items.any { it.key == selected } }
            ?: items.firstOrNull()?.key
        if (current != null) markupSubtoolByTool[tool] = current
        markupSubtoolsScroll.isVisible = items.isNotEmpty()
        markupOptionsScroll.isVisible = items.isNotEmpty()
        markupOptionsContent.removeAllViews()
        markupSubtoolsRow.removeAllViews()
        if (current == null) return

        markupSubtoolsRow.background = markupBackground(false)
        val density = resources.displayMetrics.density
        // Round 12: in the tools column the pill shrinks its cells (down to
        // 40dp) to fit inside the strip padding instead of running edge to edge.
        val sizeDp = if (appliedEditorMode == LargeScreenLayout.EditorLayoutMode.TWO_COLUMN) {
            ((toolsColumnWidthDp() - 32) / items.size).coerceIn(40, 48)
        } else {
            48
        }
        val pad = (sizeDp - 24) / 2
        items.forEach { item ->
            val selected = item.key == current
            markupSubtoolsRow.addView(ImageView(this).apply {
                val size = (sizeDp * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size)
                setPadding((pad * density).toInt(), (pad * density).toInt(), (pad * density).toInt(), (pad * density).toInt())
                setImageResource(item.icon)
                imageTintList = ColorStateList.valueOf(
                    if (selected) Color.WHITE else Color.parseColor("#B0B0B0"))
                if (selected) background = markupBackground(true)
                contentDescription = getString(item.label)
                isFocusable = true
                isClickable = true
                isSelected = selected
                setOnClickListener {
                    markupSubtoolByTool[tool] = item.key
                    showMarkupToolOptions(tool)
                }
            })
        }
        when (tool) {
            MarkupTool.DOODLE -> when (current) {
                MarkupSubtool.BRUSH -> addMarkupSection(R.string.markup_brush_section, true, false) { addDoodleBrushTypeSelector() }
                MarkupSubtool.WIDTH -> addMarkupSection(R.string.editor_markup_stroke_width, false, false) { addStrokeWidthSlider() }
                MarkupSubtool.COLOR -> {
                    val custom = annotationOverlayView.activeCustomBrush
                    if (custom == null || custom.colorMode != BrushColorMode.ORIGINAL)
                        addMarkupSection(R.string.markup_color_section, true, false) { addColorPalette() }
                    else addMarkupSection(R.string.markup_color_section, false, false) {
                        markupOptionsContent.addView(TextView(this).apply {
                            text = getString(R.string.editor_brush_original_hint)
                            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
                        })
                    }
                }
                MarkupSubtool.ADVANCED -> annotationOverlayView.activeCustomBrush?.let { brush ->
                    addMarkupSection(R.string.markup_advanced, false, false) { addCustomBrushControls(brush) }
                }
                else -> Unit
            }
            MarkupTool.SHAPES -> when (current) {
                MarkupSubtool.SHAPE -> addMarkupSection(R.string.markup_shape_section, true, false) { addShapeTypeSelector() }
                MarkupSubtool.STYLE -> addMarkupSection(R.string.markup_style_section, true, false) { addShapeStyleSelector() }
                MarkupSubtool.WIDTH -> addMarkupSection(R.string.editor_markup_stroke_width, false, false) { addStrokeWidthSlider() }
                MarkupSubtool.COLOR -> addMarkupSection(R.string.markup_color_section, true, false) {
                    addColorPalette { c -> annotationOverlayView.editAnnotation { annotationOverlayView.activeShape?.color = c } }
                }
                else -> Unit
            }
            MarkupTool.TEXT -> when (current) {
                MarkupSubtool.TEXT -> addMarkupSection(R.string.markup_text_section, true, false) {
                    markupOptionsContent.addView(MaterialButton(this).apply {
                        text = getString(R.string.markup_text_action)
                        minHeight = (48 * density).toInt()
                        setAllCaps(false)
                        setOnClickListener {
                            if (annotationOverlayView.activeText == null) {
                                val rect = cropImageView.getCropRect()
                                annotationOverlayView.addTextItem("", rect.centerX(), rect.centerY())
                            }
                            annotationOverlayView.activeText?.let { showTextInputDialog(it) }
                        }
                    })
                }
                MarkupSubtool.FONT -> addMarkupSection(R.string.markup_font, true, false) {
                    // Keep font styling local to this page; the mosaic selector is unchanged.
                    val group = ChipGroup(this).apply {
                        isSingleSelection = true
                        isSingleLine = true
                        chipSpacingHorizontal = (8 * density).toInt()
                    }
                    group.addView(markupImportChip(R.id.markup_add_font, R.string.markup_add_font_label,
                        R.string.markup_add_font_description) {
                        pickMarkupFontLauncher.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream"))
                    })
                    (listOf("sans", "serif", "mono") + MarkupFonts.ids()).forEach { id ->
                        val face = MarkupFonts.resolve(id)
                        group.addView(markupChip().apply {
                            text = getString(R.string.markup_font_sample)
                            contentDescription = getString(R.string.markup_font_option, id.take(12))
                            typeface = face
                            minWidth = (48 * density).toInt()
                            minHeight = (48 * density).toInt()
                            chipStartPadding = 8 * density
                            chipEndPadding = 8 * density
                            gravity = Gravity.CENTER
                            isCheckable = true
                            isChecked = (annotationOverlayView.activeText?.fontId ?: annotationOverlayView.activeTextFontId) == id
                            setOnClickListener {
                                annotationOverlayView.activeTextFontId = id
                                annotationOverlayView.editAnnotation {
                                    annotationOverlayView.activeText?.fontId = id
                                }
                                showMarkupToolOptions(tool)
                            }
                        })
                    }
                    markupOptionsContent.addView(group)

                }
                MarkupSubtool.ALIGNMENT -> addMarkupSection(R.string.markup_alignment, true, false) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    listOf(Triple(TextAlignment.LEFT, R.string.markup_align_left, R.drawable.ic_markup_align_left),
                        Triple(TextAlignment.CENTER, R.string.markup_align_center, R.drawable.ic_markup_align_center),
                        Triple(TextAlignment.RIGHT, R.string.markup_align_right, R.drawable.ic_markup_align_right)).forEach { (value, label, icon) ->
                        row.addView(ImageView(this).apply {
                            layoutParams = LinearLayout.LayoutParams((48 * density).toInt(), (48 * density).toInt())
                            setPadding((12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt())
                            setImageResource(icon)
                            imageTintList = ColorStateList.valueOf(Color.WHITE)
                            contentDescription = getString(label)
                            isSelected = (annotationOverlayView.activeText?.alignment ?: annotationOverlayView.activeTextAlignment) == value
                            if (isSelected) background = markupBackground(true)
                            isFocusable = true
                            setOnClickListener {
                                annotationOverlayView.activeTextAlignment = value
                                annotationOverlayView.editAnnotation { annotationOverlayView.activeText?.alignment = value }
                                showMarkupToolOptions(tool)
                            }
                        })
                    }
                    markupOptionsContent.addView(row)
                }
                MarkupSubtool.BACKGROUND -> addMarkupSection(R.string.editor_markup_text_bg, true, false) {
                    // The palette's ⊘ button is the only "no background" entry.
                    addColorPalette(isTextBackground = true) { color ->
                        annotationOverlayView.editAnnotation {
                            annotationOverlayView.activeTextBackgroundColor = color
                            annotationOverlayView.hasTextBackgroundPill = true
                            annotationOverlayView.activeText?.apply { backgroundColor = color; hasBackgroundPill = true }
                        }
                    }
                }
                MarkupSubtool.COLOR -> addMarkupSection(R.string.markup_color_section, true, false) {
                    addColorPalette { c -> annotationOverlayView.editAnnotation { annotationOverlayView.activeText?.color = c } }
                }
                else -> Unit
            }
            MarkupTool.MOSAIC -> when (current) {
                MarkupSubtool.EFFECT -> addMarkupSection(R.string.markup_effect_section, true, false) { addMosaicEffectSelector() }
                MarkupSubtool.WIDTH -> addMarkupSection(R.string.editor_markup_mosaic_brush, false, false) { addMosaicBrushSlider() }
                else -> Unit
            }
            MarkupTool.STICKER -> when (current) {
                MarkupSubtool.STICKER_PRESET -> addMarkupSection(R.string.markup_preset_stickers, true, false) { addStickerSelector(0) }
                MarkupSubtool.STICKER_CUSTOM -> addMarkupSection(R.string.markup_custom_stickers, true, false) { addStickerSelector(1) }
                else -> Unit
            }
            MarkupTool.NONE -> Unit
        }
        updateMarkupPanelHeight()
    }

    /** Shared visual style for ordinary selector chips and their fixed import entry. */
    private fun markupChip(): Chip = Chip(this).apply {
        val density = resources.displayMetrics.density
        minWidth = (48 * density).toInt()
        minHeight = (48 * density).toInt()
        textSize = 14f
        chipCornerRadius = 8f * density
        chipStartPadding = 8f * density
        chipEndPadding = 8f * density
        textStartPadding = 8f * density
        textEndPadding = 8f * density
    }

    private fun markupImportChip(id: Int, label: Int, description: Int, click: () -> Unit): Chip =
        markupChip().apply {
            this.id = id
            text = getString(label)
            contentDescription = getString(description)
            tooltipText = contentDescription
            chipIcon = getDrawable(R.drawable.ic_add)
            chipIconTint = ColorStateList.valueOf(currentTextColor)
            chipIconSize = 24f * resources.displayMetrics.density
            isChipIconVisible = true
            setOnClickListener { click() }
        }

    /** Shared geometry and selection styling for palette swatches and fixed circular controls. */
    private fun markupCircle(backgroundColor: Int, selected: Boolean, gapDp: Int): MaterialCardView {
        val density = resources.displayMetrics.density
        val size = (48 * density).toInt()
        return MaterialCardView(this).apply {
            radius = 24f * density
            cardElevation = 0f
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = (gapDp * density).toInt() }
            setCardBackgroundColor(backgroundColor)
            strokeWidth = if (selected) (3f * density).toInt() else if (backgroundColor == Color.BLACK) (1.5f * density).toInt().coerceAtLeast(1) else 0
            strokeColor = if (selected) MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary) else Color.WHITE
            isSelected = selected
        }
    }

    private fun markupCircleControl(id: Int, description: Int, icon: Int, selected: Boolean,
        gapDp: Int, sticker: Boolean = false, click: () -> Unit): MaterialCardView {
        val density = resources.displayMetrics.density
        val backgroundColor = if (sticker) Color.parseColor("#282A2C") else
            MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant, Color.DKGRAY)
        return markupCircle(backgroundColor, selected, gapDp).apply {
            this.id = id
            contentDescription = getString(description)
            tooltipText = contentDescription
            isFocusable = true
            isClickable = true
            addView(ImageView(this@ImageEditorActivity).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt(), Gravity.CENTER))
            setOnClickListener { click() }
        }
    }

    private fun addDoodleBrushTypeSelector() {
        val density = resources.displayMetrics.density
        val brushTypes = listOf(
            BrushType.NORMAL to R.string.editor_brush_normal,
            BrushType.HIGHLIGHTER to R.string.editor_brush_highlighter,
            BrushType.NEON to R.string.editor_brush_neon,
            BrushType.DASHED to R.string.editor_brush_dashed,
        )
        val typeGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSingleLine = true
            isSelectionRequired = true
        }
        typeGroup.chipSpacingHorizontal = (8f * density).toInt()
        typeGroup.addView(markupImportChip(R.id.markup_add_brush, R.string.markup_add_brush_label,
            R.string.markup_add_brush_description) { pickBrushTextureLauncher.launch(brushImportMimeTypes()) })
        brushTypes.forEachIndexed { index, (bt, labelRes) ->
            val chip = markupChip().apply {
                text = getString(labelRes)
                isCheckable = true
                id = index
                isChecked = bt == annotationOverlayView.activeBrushType && annotationOverlayView.activeCustomBrush == null
            }
            chip.setOnClickListener {
                annotationOverlayView.activeBrushType = bt
                annotationOverlayView.activeCustomBrush = null
                annotationOverlayView.activeCustomBrushTipBitmap = null
                showMarkupToolOptions(MarkupTool.DOODLE)
            }
            typeGroup.addView(chip)
        }
        markupOptionsContent.addView(typeGroup)

        val customBrushes = CustomEditorAssetManager.getCustomBrushesList(this)
        if (customBrushes.isNotEmpty()) {
            val cGroup = ChipGroup(this).apply {
                isSingleSelection = true
                isSingleLine = true
            }
            customBrushes.forEach { brush ->
                val chip = markupChip().apply {
                    text = brush.name
                    isCheckable = true
                    isChecked = annotationOverlayView.activeCustomBrush?.id == brush.id
                }
                chip.setOnClickListener {
                    annotationOverlayView.activeBrushType = BrushType.CUSTOM_TEXTURE
                    annotationOverlayView.activeCustomBrush = brush
                    annotationOverlayView.activeCustomBrushTipBitmap = brush.loadTipBitmap()
                    annotationOverlayView.activeStrokeWidth = brush.sizeDp * density
                    showMarkupToolOptions(MarkupTool.DOODLE)
                }
                chip.setOnLongClickListener {
                    MaterialAlertDialogBuilder(this@ImageEditorActivity)
                        .setTitle(R.string.editor_brush_delete_title)
                        .setMessage(R.string.editor_brush_delete_message)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            CustomEditorAssetManager.deleteCustomBrush(this@ImageEditorActivity, brush.id)
                            if (annotationOverlayView.activeCustomBrush?.id == brush.id) {
                                annotationOverlayView.activeCustomBrush = null
                                annotationOverlayView.activeCustomBrushTipBitmap = null
                                annotationOverlayView.activeBrushType = BrushType.NORMAL
                            }
                            showMarkupToolOptions(MarkupTool.DOODLE)
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                    true
                }
                cGroup.addView(chip)
            }
            markupOptionsContent.addView(cGroup)
        }

    }

    private fun addCustomBrushControls(brush: CustomBrush) {
        val density = resources.displayMetrics.density

        // Spacing slider (5%..200%)
        val spacingContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }
        val spacingLabel = TextView(this).apply {
            text = "${getString(R.string.editor_brush_spacing)}: ${brush.spacingPercent}%"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
            textSize = 12f
            minWidth = (80 * density).toInt()
        }
        val spacingSlider = Slider(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            valueFrom = 5f
            valueTo = 200f
            stepSize = 5f
            value = brush.spacingPercent.toFloat().coerceIn(5f, 200f)
            addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    brush.spacingPercent = value.toInt()
                    spacingLabel.text = "${getString(R.string.editor_brush_spacing)}: ${brush.spacingPercent}%"
                    val all = CustomEditorAssetManager.getCustomBrushesList(this@ImageEditorActivity).toMutableList()
                    val idx = all.indexOfFirst { it.id == brush.id }
                    if (idx != -1) {
                        all[idx] = brush
                        CustomEditorAssetManager.saveCustomBrushesList(this@ImageEditorActivity, all)
                    }
                }
            }
        }
        spacingSlider.id = View.generateViewId()
        spacingLabel.labelFor = spacingSlider.id
        spacingContainer.addView(spacingLabel)
        spacingContainer.addView(spacingSlider)
        markupOptionsContent.addView(spacingContainer)

        // Opacity slider (10%..100%)
        val opacityContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }
        val opacityLabel = TextView(this).apply {
            text = "${getString(R.string.editor_brush_opacity)}: ${brush.opacity}%"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
            textSize = 12f
            minWidth = (80 * density).toInt()
        }
        val opacitySlider = Slider(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            valueFrom = 10f
            valueTo = 100f
            stepSize = 5f
            value = brush.opacity.toFloat().coerceIn(10f, 100f)
            addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    brush.opacity = value.toInt()
                    opacityLabel.text = "${getString(R.string.editor_brush_opacity)}: ${brush.opacity}%"
                    val all = CustomEditorAssetManager.getCustomBrushesList(this@ImageEditorActivity).toMutableList()
                    val idx = all.indexOfFirst { it.id == brush.id }
                    if (idx != -1) {
                        all[idx] = brush
                        CustomEditorAssetManager.saveCustomBrushesList(this@ImageEditorActivity, all)
                    }
                }
            }
        }
        opacitySlider.id = View.generateViewId()
        opacityLabel.labelFor = opacitySlider.id
        opacityContainer.addView(opacityLabel)
        opacityContainer.addView(opacitySlider)
        markupOptionsContent.addView(opacityContainer)

        // Follow direction toggle chip
        val followChip = Chip(this).apply {
            text = getString(R.string.editor_brush_follow_direction)
            isCheckable = true
            isChecked = brush.followDirection
            setOnCheckedChangeListener { _, isChecked ->
                brush.followDirection = isChecked
                val all = CustomEditorAssetManager.getCustomBrushesList(this@ImageEditorActivity).toMutableList()
                val idx = all.indexOfFirst { it.id == brush.id }
                if (idx != -1) {
                    all[idx] = brush
                    CustomEditorAssetManager.saveCustomBrushesList(this@ImageEditorActivity, all)
                }
            }
        }
        markupOptionsContent.addView(followChip)
    }

    private fun addShapeTypeSelector() {
        val density = resources.displayMetrics.density
        val shapeTypes = listOf(
            ShapeType.ARROW to R.string.editor_shape_arrow,
            ShapeType.DOUBLE_ARROW to R.string.editor_shape_double_arrow,
            ShapeType.RECTANGLE to R.string.editor_shape_rect,
            ShapeType.ROUNDED_RECTANGLE to R.string.editor_shape_round_rect,
            ShapeType.ELLIPSE to R.string.editor_shape_circle,
            ShapeType.LINE to R.string.editor_shape_line,
            ShapeType.TRIANGLE to R.string.editor_shape_triangle,
            ShapeType.STAR to R.string.editor_shape_star,
            ShapeType.DIAMOND to R.string.editor_shape_diamond,
        )
        val chipGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSingleLine = true
            isSelectionRequired = true
        }
        chipGroup.chipSpacingHorizontal = (8f * density).toInt()
        chipGroup.addView(markupImportChip(R.id.markup_add_shape, R.string.markup_add_shape_label,
            R.string.markup_add_shape_description) { pickCustomShapeLauncher.launch("*/*") })
        shapeTypes.forEachIndexed { index, (st, labelRes) ->
            val chip = markupChip().apply {
                text = getString(labelRes)
                val preview = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
                AnnotationItem.Shape(st, 7f, 7f, 41f, 41f,
                    MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface), 3f).draw(Canvas(preview))
                chipIcon = android.graphics.drawable.BitmapDrawable(resources, preview)
                chipIconSize = 24f * density
                isChipIconVisible = true
                minHeight = (48 * density).toInt()
                isCheckable = true
                id = index
                isChecked = st == annotationOverlayView.selectedShapeType && annotationOverlayView.activeCustomShape == null
            }
            chip.setOnClickListener {
                annotationOverlayView.selectedShapeType = st
                annotationOverlayView.activeCustomShape = null
                showMarkupToolOptions(MarkupTool.SHAPES)
            }
            chipGroup.addView(chip)
        }
        markupOptionsContent.addView(chipGroup)

        val customShapes = CustomEditorAssetManager.getCustomShapes(this)
        if (customShapes.isNotEmpty()) {
            val sGroup = ChipGroup(this).apply {
                isSingleSelection = true
                isSingleLine = true
            }
            customShapes.forEach { shape ->
                val chip = markupChip().apply {
                    text = shape.name
                    isCheckable = true
                    isChecked = annotationOverlayView.activeCustomShape?.id == shape.id
                }
                chip.setOnClickListener {
                    annotationOverlayView.selectedShapeType = ShapeType.CUSTOM
                    annotationOverlayView.activeCustomShape = shape
                    showMarkupToolOptions(MarkupTool.SHAPES)
                }
                chip.setOnLongClickListener {
                    MaterialAlertDialogBuilder(this@ImageEditorActivity)
                        .setTitle(R.string.editor_shape_delete_title)
                        .setMessage(R.string.editor_shape_delete_message)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            CustomEditorAssetManager.deleteCustomShape(this@ImageEditorActivity, shape.id)
                            if (annotationOverlayView.activeCustomShape?.id == shape.id) {
                                annotationOverlayView.activeCustomShape = null
                                annotationOverlayView.selectedShapeType = ShapeType.ARROW
                            }
                            showMarkupToolOptions(MarkupTool.SHAPES)
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                    true
                }
                sGroup.addView(chip)
            }
            markupOptionsContent.addView(sGroup)
        }

    }

    private fun addShapeStyleSelector() {
        val styles = listOf(
            ShapeStyle.OUTLINE to R.string.editor_shape_style_outline,
            ShapeStyle.SOLID to R.string.editor_shape_style_solid,
            ShapeStyle.TRANSLUCENT to R.string.editor_shape_style_translucent,
        )
        val styleGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSingleLine = true
            isSelectionRequired = true
        }
        styles.forEachIndexed { index, (st, labelRes) ->
            val chip = Chip(this).apply {
                text = getString(labelRes)
                isCheckable = true
                id = index
                isChecked = st == annotationOverlayView.activeShapeStyle
            }
            chip.setOnClickListener {
                annotationOverlayView.activeShapeStyle = st
                annotationOverlayView.editAnnotation { annotationOverlayView.activeShape?.style = st }
            }
            styleGroup.addView(chip)
        }
        markupOptionsContent.addView(styleGroup)

    }

    // Small illustrative swatches differentiate effects without bundling image assets.
    private fun mosaicEffectIcon(effect: MosaicEffect): android.graphics.drawable.Drawable {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(32 * 32) { index ->
            val x = index % 32; val y = index / 32
            when (effect) {
                MosaicEffect.PIXELATE -> if ((x / 8 + y / 8) % 2 == 0) Color.rgb(80, 120, 180) else Color.rgb(220, 180, 100)
                MosaicEffect.BLUR -> {
                    val value = (90 + 100 * x / 31).coerceIn(0, 255)
                    Color.rgb(value, value, value)
                }
                MosaicEffect.BLACKOUT -> Color.BLACK
                MosaicEffect.STRIPES -> if ((x + y) / 5 % 2 == 0) Color.rgb(28, 27, 31) else Color.rgb(245, 166, 35)
                MosaicEffect.NOISE -> {
                    val value = 30 + ((x * 37 + y * 83 + x * y * 13) % 195)
                    Color.rgb(value, value, value)
                }
                MosaicEffect.CUSTOM_PATTERN -> Color.GRAY
            }
        }
        bitmap.setPixels(pixels, 0, 32, 0, 0, 32, 32)
        return android.graphics.drawable.BitmapDrawable(resources, bitmap)
    }

    private fun addMosaicEffectSelector() {
        val density = resources.displayMetrics.density
        // One mutually exclusive row replaces the old category + effect double selection.
        val effects = listOf(
            MosaicEffect.PIXELATE to R.string.editor_mosaic_pixelate,
            MosaicEffect.BLUR to R.string.editor_mosaic_blur,
            MosaicEffect.BLACKOUT to R.string.editor_mosaic_blackout,
            MosaicEffect.STRIPES to R.string.editor_mosaic_stripes,
            MosaicEffect.NOISE to R.string.editor_mosaic_noise,
        )
        val group = ChipGroup(this).apply { isSingleSelection = true; isSingleLine = true }
        group.chipSpacingHorizontal = (8f * density).toInt()
        group.addView(markupImportChip(R.id.markup_add_pattern, R.string.markup_add_pattern_label,
            R.string.markup_add_pattern_description) { pickMosaicTextureLauncher.launch("image/*") })
        effects.forEach { (effect, label) ->
            val chip = markupChip().apply {
                text = getString(label)
                chipIcon = mosaicEffectIcon(effect)
                chipIconSize = 24f * density
                isChipIconVisible = true
                minHeight = (48 * density).toInt()
                isCheckable = true
                isChecked = annotationOverlayView.activeMosaicEffect == effect
                setOnClickListener {
                    annotationOverlayView.activeMosaicEffect = effect
                    annotationOverlayView.activeCustomMosaicPattern = null
                    activeCustomMosaicId = null
                    if (effect == MosaicEffect.PIXELATE) annotationOverlayView.activeMosaicCellSize = 16
                    showMarkupToolOptions(MarkupTool.MOSAIC)
                }
            }
            group.addView(chip)
        }
        CustomEditorAssetManager.getCustomMosaics(this).forEach { asset ->
            group.addView(markupChip().apply {
                text = asset.name
                isCheckable = true
                isChecked = annotationOverlayView.activeMosaicEffect == MosaicEffect.CUSTOM_PATTERN &&
                    activeCustomMosaicId == asset.id
                setOnClickListener {
                    asset.loadBitmap()?.let { bitmap ->
                        annotationOverlayView.activeMosaicEffect = MosaicEffect.CUSTOM_PATTERN
                        annotationOverlayView.activeCustomMosaicPattern = bitmap
                        activeCustomMosaicId = asset.id
                        showMarkupToolOptions(MarkupTool.MOSAIC)
                    }
                }
            })
        }
        markupOptionsContent.addView(group)
    }

    private fun addStickerSelector(section: Int) {
        val density = resources.displayMetrics.density
        if (section == 0) {
            markupOptionsContent.addView(markupCircleControl(R.id.markup_add_sticker,
                R.string.markup_add_sticker_description, R.drawable.ic_add, false, 8, sticker = true) {
                pickCustomStickerLauncher.launch("image/*")
            })
        }

        if (section == 1) {
            CustomEditorAssetManager.getCustomStickers(this).forEach { asset ->
                val iv = ImageView(this).apply {
                    val cardSize = (48 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(cardSize, cardSize).apply {
                        marginEnd = (8 * density).toInt()
                    }
                    background = markupBackground(false, circle = true)
                    contentDescription = asset.name
                    isFocusable = true
                    val inset = (4 * density).toInt()
                    setPadding(inset, inset, inset, inset)
                    val bmp = asset.loadBitmap()
                    if (bmp != null) setImageBitmap(bmp)
                    setOnClickListener {
                        asset.loadBitmap()?.let { b ->
                            annotationOverlayView.addSticker(b)
                            showMarkupToolOptions(MarkupTool.STICKER)
                        }
                    }
                }
                markupOptionsContent.addView(iv)
            }
            return
        }

        val presets = listOf("⭐", "❤️", "⭕", "❌", "🏷️", "📌", "🔒", "🔏")
        presets.forEach { symbol ->
            val tv = TextView(this).apply {
                text = symbol
                textSize = 18f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, 0, 0, 0)
                val cardSize = (48 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(cardSize, cardSize).apply {
                    marginEnd = (8 * density).toInt()
                }
                background = markupBackground(false, circle = true)
                contentDescription = symbol
                isFocusable = true
                setOnClickListener {
                    val bmp = createPresetStickerBitmap(symbol)
                    annotationOverlayView.addSticker(bmp)
                    showMarkupToolOptions(MarkupTool.STICKER)
                }
            }
            markupOptionsContent.addView(tv)
        }
    }

    private fun addMosaicBrushSlider() {
        val density = resources.displayMetrics.density
        val mosaicBrushContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val currentBrushDp = (kotlin.math.round((annotationOverlayView.activeMosaicBrushSize / density) / 2f) * 2f).coerceIn(10f, 60f)
        val brushLabel = TextView(this).apply {
            text = "${getString(R.string.editor_markup_mosaic_brush)}: ${currentBrushDp.toInt()}dp"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
            textSize = 12f
            minWidth = (96 * density).toInt()
        }

        val brushSlider = Slider(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            valueFrom = 10f
            valueTo = 60f
            stepSize = 2f
            value = currentBrushDp

            addOnChangeListener { _, valDp, _ ->
                annotationOverlayView.activeMosaicBrushSize = valDp * density
                brushLabel.text = "${getString(R.string.editor_markup_mosaic_brush)}: ${valDp.toInt()}dp"
            }
        }

        brushSlider.id = View.generateViewId()
        brushLabel.labelFor = brushSlider.id
        mosaicBrushContainer.addView(brushLabel)
        mosaicBrushContainer.addView(brushSlider)
        markupOptionsContent.addView(mosaicBrushContainer)
    }

    private fun loadStickerBitmap(uri: Uri): Bitmap? = runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > 512) sample *= 2

        val opts = android.graphics.BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sample
        }
        contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()

    private fun createPresetStickerBitmap(symbol: String, color: Int = Color.WHITE): Bitmap {
        val density = resources.displayMetrics.density
        val baseSize = (72 * density).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 38f * density
            textAlign = Paint.Align.CENTER
            this.color = color
        }
        val fm = paint.fontMetrics
        val textWidth = paint.measureText(symbol)
        val textHeight = fm.descent - fm.ascent
        val pad = 16f * density

        val w = max(baseSize.toFloat(), textWidth + pad).toInt()
        val h = max(baseSize.toFloat(), textHeight + pad).toInt()

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val baseline = h / 2f - (fm.descent + fm.ascent) / 2f
        canvas.drawText(symbol, w / 2f, baseline, paint)
        return bmp
    }

    private fun addStrokeWidthSlider() {
        val density = resources.displayMetrics.density

        val sliderContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val currentDp = kotlin.math.round(annotationOverlayView.activeStrokeWidth / density).coerceIn(2f, 40f)

        val label = TextView(this).apply {
            text = "${getString(R.string.editor_markup_stroke_width)}: ${currentDp.toInt()}dp"
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
            textSize = 12f
            minWidth = (80 * density).toInt()
        }

        val slider = Slider(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            valueFrom = 2f
            valueTo = 40f
            stepSize = 1f
            value = currentDp

            addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) = annotationOverlayView.beginControlEdit()
                override fun onStopTrackingTouch(slider: Slider) = annotationOverlayView.endControlEdit()
            })
            addOnChangeListener { _, valDp, fromUser ->
                val px = valDp * density
                annotationOverlayView.activeStrokeWidth = px
                annotationOverlayView.activeCustomBrush?.let { brush ->
                    brush.sizeDp = valDp
                    val all = CustomEditorAssetManager.getCustomBrushesList(this@ImageEditorActivity).toMutableList()
                    val idx = all.indexOfFirst { it.id == brush.id }
                    if (idx != -1) {
                        all[idx] = brush
                        CustomEditorAssetManager.saveCustomBrushesList(this@ImageEditorActivity, all)
                    }
                }
                if (fromUser) annotationOverlayView.updateControlEdit {
                    annotationOverlayView.activeShape?.strokeWidth = annotationOverlayView.viewLengthToBase(px)
                }
                label.text = "${getString(R.string.editor_markup_stroke_width)}: ${valDp.toInt()}dp"
            }
        }

        slider.id = View.generateViewId()
        label.labelFor = slider.id
        sliderContainer.addView(label)
        sliderContainer.addView(slider)

        markupOptionsContent.addView(sliderContainer)
    }

    private fun addColorPalette(isTextBackground: Boolean = false, onColorChanged: ((Int) -> Unit)? = null) {
        val density = resources.displayMetrics.density
        val colors = listOf(
            Color.parseColor("#F44336") to R.string.markup_color_red,
            Color.WHITE to R.string.markup_color_white,
            Color.BLACK to R.string.markup_color_black,
            Color.parseColor("#FFEB3B") to R.string.markup_color_yellow,
            Color.parseColor("#2196F3") to R.string.markup_color_blue,
            Color.parseColor("#4CAF50") to R.string.markup_color_green,
        )
        val paletteContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val cards = mutableListOf<Pair<Int, MaterialCardView>>()
        val selectedColor = if (isTextBackground) {
            annotationOverlayView.activeText?.backgroundColor ?: annotationOverlayView.activeTextBackgroundColor
        } else when (annotationOverlayView.activeTool) {
            MarkupTool.SHAPES -> annotationOverlayView.activeShape?.color
            MarkupTool.TEXT -> annotationOverlayView.activeText?.color
            else -> null
        } ?: if (isTextBackground) null else annotationOverlayView.activeColor

        val addColor = markupCircleControl(
            if (isTextBackground) R.id.markup_add_background_color else R.id.markup_add_color,
            if (isTextBackground) R.string.markup_add_background_color_description else R.string.markup_add_color_description,
            R.drawable.ic_add,
            selectedColor != null && colors.none { it.first == selectedColor } &&
                (!isTextBackground || (annotationOverlayView.activeText?.hasBackgroundPill ?: annotationOverlayView.hasTextBackgroundPill)),
            2) {
            val initial = selectedColor ?: Color.WHITE
            val allowOpacity = isTextBackground || annotationOverlayView.activeTool != MarkupTool.TEXT
            showCustomMarkupColor(initial, allowOpacity, isTextBackground) { color ->
                if (!isTextBackground) annotationOverlayView.activeColor = color
                onColorChanged?.invoke(color)
                showMarkupToolOptions(annotationOverlayView.activeTool)
            }
        }
        paletteContainer.addView(addColor)
        if (isTextBackground) {
            paletteContainer.addView(markupCircleControl(R.id.markup_no_background_control,
                R.string.markup_no_background, R.drawable.ic_markup_no_background,
                !(annotationOverlayView.activeText?.hasBackgroundPill ?: annotationOverlayView.hasTextBackgroundPill), 2) {
                annotationOverlayView.editAnnotation {
                    annotationOverlayView.hasTextBackgroundPill = false
                    annotationOverlayView.activeText?.hasBackgroundPill = false
                }
                showMarkupToolOptions(MarkupTool.TEXT)
            })
        }
        colors.forEach { (c, label) ->
            val chosen = c == selectedColor && (!isTextBackground ||
                (annotationOverlayView.activeText?.hasBackgroundPill ?: annotationOverlayView.hasTextBackgroundPill))
            val card = markupCircle(c, chosen, 2).apply {
                isClickable = true
                isFocusable = true
                contentDescription = getString(label)
                setOnClickListener {
                    if (!isTextBackground) {
                        annotationOverlayView.activeColor = c
                        addColor.isSelected = false
                        addColor.strokeWidth = 0
                    }
                    onColorChanged?.invoke(c)
                    // Update selection borders on existing cards in place without duplicating palette
                    cards.forEach { (cardColor, cardView) ->
                        cardView.strokeWidth = if (cardColor == c) (3f * density).toInt() else if (cardColor == Color.BLACK) (1.5f * density).toInt().coerceAtLeast(1) else 0
                        cardView.strokeColor = if (cardColor == c) MaterialColors.getColor(cardView, androidx.appcompat.R.attr.colorPrimary) else Color.WHITE
                        cardView.isSelected = cardColor == c
                    }
                    if (isTextBackground) showMarkupToolOptions(MarkupTool.TEXT)
                }
            }
            cards.add(c to card)
            paletteContainer.addView(card)
        }
        markupOptionsContent.addView(paletteContainer)
    }

    /** Material dialog uses explicit channels, a live swatch and optional opacity. */
    private fun showCustomMarkupColor(initial: Int, allowOpacity: Boolean, isTextBackground: Boolean, onApply: (Int) -> Unit) {
        val density = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * density).toInt()
            setPadding(padding, 0, padding, 0)
        }
        val preview = View(this).apply { minimumHeight = (48 * density).toInt() }
        container.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (48 * density).toInt()))
        val values = intArrayOf(Color.red(initial), Color.green(initial), Color.blue(initial), if (allowOpacity) Color.alpha(initial) else 255)
        fun color() = Color.argb(values[3], values[0], values[1], values[2])
        fun updatePreview() { preview.setBackgroundColor(color()) }
        val labels = listOf(R.string.markup_color_red_channel, R.string.markup_color_green_channel,
            R.string.markup_color_blue_channel, R.string.markup_color_opacity)
        for (i in 0 until if (allowOpacity) 4 else 3) {
            val label = TextView(this).apply { text = getString(labels[i]) }
            val slider = Slider(this).apply {
                valueFrom = 0f; valueTo = 255f; stepSize = 1f; value = values[i].toFloat()
                contentDescription = getString(labels[i])
                id = if (isTextBackground && i == 3) R.id.annotation_background_opacity else View.generateViewId()
                addOnChangeListener { _, v, _ -> values[i] = v.toInt(); updatePreview() }
            }
            label.labelFor = slider.id
            container.addView(label)
            container.addView(slider)
        }
        updatePreview()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.markup_custom_color)
            .setView(android.widget.ScrollView(this).apply { addView(container) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> onApply(color()) }
            .show()
    }

    private fun showTextInputDialog(textItem: AnnotationItem.Text) {
        val input = TextInputEditText(this).apply {
            setText(textItem.text)
            hint = getString(R.string.editor_markup_text_hint)
            setSelection(textItem.text.length)
            isSingleLine = false
            maxLines = 4
        }
        val container = FrameLayout(this).apply {
            val pad = (20f * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(input)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.editor_markup_text)
            .setView(container)
            .setNegativeButton(R.string.cancel) { _, _ ->
                annotationOverlayView.discardEmptyText(textItem)
            }
            .setOnCancelListener { annotationOverlayView.discardEmptyText(textItem) }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val str = input.text?.toString()?.trim() ?: ""
                annotationOverlayView.editText(textItem, str)
            }
            .show()
    }

    /** Rebuild the displayed (rotated + flipped + filtered + adjusted) bitmap on the crop view. */
    private fun refreshBaseBitmap(debounceMs: Long = 0) {
        if (encodingFrame != null) {
            refreshAfterEncoding = true
            return
        }
        val bmp = baseBitmap ?: return
        refreshJob?.cancel()
        refreshJob = lifecycleScope.launch {
            var produced: Bitmap? = null
            var published = false
            try {
                if (debounceMs > 0) {
                    delay(debounceMs)
                }
                val degrees = rotation.toFloat() + fineRotation
                val flipped = isFlippedHorizontal
                val filter = currentFilter
                val filterStrength = filterIntensity
                val adjustments = adjustParameters
                val display = withContext(Dispatchers.Default) {
                    // bmp is borrowed; every distinct working bitmap is owned here
                    // until it is handed to the UI, even on cancellation.
                    var working = bmp
                    try {
                        ensureActive()
                        val (transformed, matrix) = transformBitmapAndMatrix(bmp, degrees, flipped)
                        working = transformed
                        ensureActive()
                        val filtered = applyFilter(working, filter, filterStrength)
                        if (filtered !== working) {
                            if (working !== bmp) working.recycle()
                            working = filtered
                        }
                        ensureActive()
                        val adjusted = ImageAdjuster.applyAdjustments(working, adjustments)
                        if (adjusted !== working) {
                            if (working !== bmp) working.recycle()
                            working = adjusted
                        }
                        produced = working
                        ensureActive()
                        working to matrix
                    } finally {
                        if (produced == null && working !== bmp && !working.isRecycled) working.recycle()
                    }
                }
                ensureActive()
                if (display.first.isRecycled) return@launch
                val sameGeometry = baseToDisplayBitmap == display.second
                baseToDisplayBitmap = display.second
                if (!sameGeometry || !cropImageView.replaceBitmapPreservingFraming(display.first)) {
                    cropImageView.setBitmap(display.first)
                }
                published = true
                annotationOverlayView.invalidateMosaicCache()
            } finally {
                val orphan = produced
                // If a callback failed after setBitmap, it is still owned by the view.
                if (!published && orphan != null && orphan !== bmp &&
                    cropImageView.getDisplayBitmap() !== orphan && !orphan.isRecycled) orphan.recycle()
            }
        }
    }

    private fun releaseEncodingFrame() {
        encodingFrame = null
        if (refreshAfterEncoding) {
            refreshAfterEncoding = false
            if (!isFinishing && !isDestroyed) refreshBaseBitmap()
        }
    }

    private fun onSave() {
        if (encodingFrame != null) return
        val frame = editorFrame() ?: run {
            val message = if (cropImageView.getDisplayBitmap() == null) R.string.editor_save_failed
                else R.string.editor_crop_outside_image
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return
        }
        // Published bitmaps are never modified/recycled by the editor. Cancel an
        // in-flight rebuild, pin this frame, and defer new publication until encoding
        // completes. A crop/annotation output allocates only the output-sized bitmap.
        if (refreshJob?.isActive == true) {
            refreshAfterEncoding = true
            refreshJob?.cancel()
        }
        encodingFrame = frame
        showSaving()
        val snapshot = frame.crop
        val watermarkedResult = try {
            val result = if (annotationOverlayView.hasAnnotations()) {
                val output = Bitmap.createBitmap(snapshot.outputWidth, snapshot.outputHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                canvas.drawBitmap(snapshot.bitmap, snapshot.source,
                    android.graphics.Rect(0, 0, snapshot.outputWidth, snapshot.outputHeight), null)
                annotationOverlayView.rasterize(canvas, frame.baseToOutput)
                output
            } else {
                val source = snapshot.source
                if (source.left == 0 && source.top == 0 && source.right == snapshot.bitmap.width &&
                    source.bottom == snapshot.bitmap.height) snapshot.bitmap
                else snapshot.createOutputBitmap()
            }
            val watermarked = cropImageView.watermarkText?.takeIf { it.isNotBlank() }?.let {
                ImageToolbox.applyWatermark(result, it)
            } ?: result
            if (watermarked !== result && result !== snapshot.bitmap) result.recycle()
            watermarked
        } catch (error: OutOfMemoryError) {
            releaseEncodingFrame()
            showFailed()
            return
        } catch (error: Exception) {
            releaseEncodingFrame()
            showFailed()
            return
        }
        lifecycleScope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) {
                    encode(watermarkedResult, sourceMimeType ?: "image/jpeg")
                }
                val behavior = PreferenceManager.getDefaultSharedPreferences(this@ImageEditorActivity)
                    .editSaveBehavior
                when (behavior) {
                    EditSaveBehavior.ALWAYS_SAVE_AS_NEW -> saveAsNew(bytes)
                    EditSaveBehavior.ALWAYS_OVERWRITE -> overwrite(bytes)
                    EditSaveBehavior.ASK -> askAndSave(bytes)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: OutOfMemoryError) {
                showFailed()
            } catch (error: Exception) {
                showFailed()
            } finally {
                if (watermarkedResult !== snapshot.bitmap && !watermarkedResult.isRecycled) watermarkedResult.recycle()
                releaseEncodingFrame()
            }
        }
    }

    private fun showPrivacyWatermarkDialog() {
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(R.layout.dialog_privacy_watermark)
        dialog.applyWideScreenCap()

        val editText = dialog.findViewById<TextInputEditText>(R.id.watermarkEditText)!!
        val chipGroup = dialog.findViewById<ChipGroup>(R.id.watermarkShortcutChipGroup)!!
        val clearButton = dialog.findViewById<android.widget.Button>(R.id.watermarkClearButton)!!
        val cancelButton = dialog.findViewById<android.widget.Button>(R.id.watermarkCancelButton)!!
        val applyButton = dialog.findViewById<android.widget.Button>(R.id.watermarkApplyButton)!!

        val currentText = cropImageView.watermarkText ?: ""
        editText.setText(currentText)
        if (currentText.isNotEmpty()) {
            editText.setSelection(currentText.length)
        }

        clearButton.isVisible = currentText.isNotBlank()
        clearButton.setOnClickListener {
            cropImageView.watermarkText = null
            updateWatermarkButtonState()
            Toast.makeText(this, R.string.editor_watermark_removed, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        applyButton.setOnClickListener {
            val text = editText.text?.toString()?.trim()
            if (!text.isNullOrBlank()) {
                cropImageView.watermarkText = text
                updateWatermarkButtonState()
                Toast.makeText(this, R.string.editor_watermark_applied, Toast.LENGTH_SHORT).show()
            } else {
                cropImageView.watermarkText = null
                updateWatermarkButtonState()
            }
            dialog.dismiss()
        }

        data class WatermarkPreset(
            val labelRes: Int,
            val templateRes: Int,
            val isCustomPlaceholder: Boolean = false,
        )

        val presets = listOf(
            WatermarkPreset(
                R.string.editor_watermark_preset_used_for,
                R.string.editor_watermark_template_used_for,
                isCustomPlaceholder = true
            ),
            WatermarkPreset(
                R.string.editor_watermark_preset_id_verification,
                R.string.editor_watermark_preset_id_verification
            ),
            WatermarkPreset(
                R.string.editor_watermark_preset_business,
                R.string.editor_watermark_preset_business
            ),
            WatermarkPreset(
                R.string.editor_watermark_preset_rental,
                R.string.editor_watermark_preset_rental
            ),
            WatermarkPreset(
                R.string.editor_watermark_preset_sample,
                R.string.editor_watermark_preset_sample
            ),
            WatermarkPreset(
                R.string.editor_watermark_preset_invalid_other,
                R.string.editor_watermark_preset_invalid_other
            ),
        )

        chipGroup.removeAllViews()
        presets.forEach { preset ->
            val chip = Chip(this).apply {
                text = getString(preset.labelRes)
                isCheckable = false
            }
            chip.setOnClickListener {
                val templateText = getString(preset.templateRes)
                editText.setText(templateText)
                if (preset.isCustomPlaceholder) {
                    val ellipsisCn = "……"
                    val ellipsisEn = "..."
                    val idxCn = templateText.indexOf(ellipsisCn)
                    val idxEn = templateText.indexOf(ellipsisEn)
                    if (idxCn != -1) {
                        editText.setSelection(idxCn, idxCn + ellipsisCn.length)
                    } else if (idxEn != -1) {
                        editText.setSelection(idxEn, idxEn + ellipsisEn.length)
                    } else {
                        editText.setSelection(templateText.length)
                    }
                } else {
                    editText.setSelection(templateText.length)
                }
                editText.requestFocus()
            }
            chipGroup.addView(chip)
        }

        dialog.show()
    }

    private fun updateWatermarkButtonState() {
        val hasWatermark = !cropImageView.watermarkText.isNullOrBlank()
        watermarkLabel.setTextColor(if (hasWatermark) Color.parseColor("#A8C7FA") else Color.parseColor("#B0B0B0"))
        watermarkIcon.imageTintList = ColorStateList.valueOf(if (hasWatermark) Color.parseColor("#A8C7FA") else Color.WHITE)
    }

    private fun askAndSave(bytes: ByteArray) {
        hideSaving()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.editor_save_dialog_title)
            .setMessage(null)
            .setPositiveButton(R.string.editor_save_overwrite) { _, _ ->
                showSaving(); overwrite(bytes)
            }
            .setNegativeButton(R.string.editor_save_new) { _, _ ->
                showSaving(); saveAsNew(bytes)
            }
            .show()
    }

    private fun overwrite(bytes: ByteArray, requestPermission: Boolean = true) {
        val uri = sourceUri ?: run { hideSaving(); return }
        lifecycleScope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("Cannot open source for writing")
                    stream.use { it.write(bytes) }
                    true
                }.getOrDefault(false)
            }
            if (written) {
                // Same Uri, new pixels: invalidate cached bitmaps of this file.
                MediaEdits.markOverwritten(uri)
                finishWithSaved(uri)
            } else if (requestPermission) {
                pendingOverwrite = bytes
                try {
                    writeRequestContract.launch(contentResolver.createWriteRequest(uri))
                } catch (e: Exception) {
                    pendingOverwrite = null
                    hideSaving()
                    showFailed()
                }
            } else {
                showFailed()
            }
        }
    }

    private fun saveAsNew(bytes: ByteArray) {
        lifecycleScope.launch {
            val savedUri = withContext(Dispatchers.IO) {
                runCatching { writeToMediaStore(bytes) }.getOrNull()
            }
            if (savedUri != null) finishWithSaved(savedUri) else showFailed()
        }
    }

    private fun writeToMediaStore(bytes: ByteArray): Uri {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val name = "Glimpse_Edit_${System.currentTimeMillis()}"
        val (mime, ext) = if (sourceMimeType?.contains("png") == true) {
            "image/png" to "png"
        } else {
            "image/jpeg" to "jpg"
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.$ext")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val target = contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Cannot insert MediaStore row")
        contentResolver.openOutputStream(target, "wt")?.use { it.write(bytes) }
            ?: throw IllegalStateException("Cannot open output stream")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        contentResolver.update(target, values, null, null)
        return target
    }

    private fun showSaving() { savingOverlay.isVisible = true }
    private fun hideSaving() { savingOverlay.isVisible = false }
    private fun showFailed() {
        hideSaving()
        Toast.makeText(this, R.string.editor_save_failed, Toast.LENGTH_LONG).show()
    }
    private fun finishWithSaved(savedUri: Uri? = sourceUri) {
        hideSaving()
        Toast.makeText(this, R.string.editor_saved, Toast.LENGTH_SHORT).show()
        setResult(Activity.RESULT_OK, Intent().setData(savedUri))
        finish()
    }

    private fun loadBitmap(uri: Uri): Bitmap? = runCatching {
        val exifOrientation = contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val opts = android.graphics.BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > 2560) sample *= 2
        opts.inSampleSize = sample

        val decoded = contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientationMatrix = when (exifOrientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> floatArrayOf(-1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> floatArrayOf(-1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> floatArrayOf(1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_ROTATE_90 -> floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_TRANSVERSE -> floatArrayOf(0f, -1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)
            ExifInterface.ORIENTATION_ROTATE_270 -> floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)
            else -> null
        }
        if (orientationMatrix == null) decoded else {
            val normalized = renderBitmapTransform(decoded, Matrix().apply { setValues(orientationMatrix) }).first
            if (normalized !== decoded) decoded.recycle()
            normalized
        }
    }.getOrNull()

    /** Returns pixels and the exact matrix used to draw them, including translated bounds. */
    private fun transformBitmapAndMatrix(src: Bitmap, degrees: Float, flipHorizontal: Boolean): Pair<Bitmap, Matrix> {
        if (abs(degrees % 360f) < 0.01f && !flipHorizontal) return src to Matrix()
        val matrix = Matrix().apply {
            if (abs(degrees % 360f) >= 0.01f) postRotate(degrees)
            if (flipHorizontal) postScale(-1f, 1f)
        }
        return renderBitmapTransform(src, matrix)
    }

    /** Bounds and pixels are derived from the very same affine matrix. */
    private fun renderBitmapTransform(src: Bitmap, matrix: Matrix): Pair<Bitmap, Matrix> {
        val bounds = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
        matrix.mapRect(bounds)
        matrix.postTranslate(-bounds.left, -bounds.top)
        fun pixelExtent(value: Float): Int {
            val nearest = kotlin.math.round(value)
            return (if (abs(value - nearest) < 0.0001f) nearest.toInt()
                else kotlin.math.ceil(value.toDouble()).toInt()).coerceAtLeast(1)
        }
        val w = pixelExtent(bounds.width())
        val h = pixelExtent(bounds.height())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return bitmap to matrix
    }

    private fun applyFilter(src: Bitmap, filter: ImageFilter, intensity: Int = 100): Bitmap {
        if (filter == ImageFilter.NONE || intensity <= 0) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(filter.colorMatrix())
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        if (intensity >= 100) return out
        // Blend the original back over the filtered copy: intensity 100 = pure
        // filter, intensity 0 = untouched original (ruling ⑥ round 3).
        val restore = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (255 * (100 - intensity)) / 100
        }
        canvas.drawBitmap(src, 0f, 0f, restore)
        return out
    }

    private fun encode(bmp: Bitmap, mimeType: String): ByteArray {
        val out = ByteArrayOutputStream()
        val format = when {
            mimeType.contains("png", ignoreCase = true) -> Bitmap.CompressFormat.PNG
            mimeType.contains("webp", ignoreCase = true) -> Bitmap.CompressFormat.WEBP
            else -> Bitmap.CompressFormat.JPEG
        }
        val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 92
        bmp.compress(format, quality, out)
        return out.toByteArray()
    }

    companion object {
        const val EXTRA_MEDIA_URI = "media_uri"
        const val EXTRA_MIME_TYPE = "mime_type"

        /** 涂鸦, 图形, 文本, 马赛克, 贴纸. */
        private const val MARKUP_TOOL_COUNT = 5

        fun createIntent(context: android.content.Context, uri: Uri, mimeType: String?) =
            Intent(context, ImageEditorActivity::class.java).apply {
                if (mimeType != null) {
                    setDataAndType(uri, mimeType)
                } else {
                    data = uri
                }
                putExtra(EXTRA_MEDIA_URI, uri)
            }
    }
}
