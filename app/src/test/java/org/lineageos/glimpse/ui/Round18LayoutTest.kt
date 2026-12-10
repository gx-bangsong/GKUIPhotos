/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.coordinatorlayout.widget.CoordinatorLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.lineageos.glimpse.PickerStart
import org.lineageos.glimpse.R
import org.lineageos.glimpse.models.AlbumType
import org.lineageos.glimpse.models.MediaType
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Round 18:
 *  - 库: 私密相册 and 证件夹 lose their description and are single rows like 收藏 / 回收站;
 *  - image editor 【裁剪】: 比例 / 旋转 / 翻转 as bare line icons (no circle, no
 *    label) like the video editor, 重置 on the right — in both layout trees;
 *  - picker (导入私密相册 and other apps' 选图): opens on all photos, its title bar is a
 *    plain row above the pages (not a scrolling app bar that pushed the page —
 *    and the bottom 完成 — below the screen).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Round18LayoutTest {

    private val app = RuntimeEnvironment.getApplication()

    private fun <T : View> all(root: View, type: Class<T>): List<T> {
        val out = mutableListOf<T>()
        fun walk(v: View) {
            if (type.isInstance(v)) out += type.cast(v)!!
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    @Test
    fun privateLibraryRowsHaveNoDescription() {
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse)
        val root = LayoutInflater.from(context).inflate(R.layout.fragment_library, null)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val trash = root.findViewById<View>(R.id.trashAlbumListItem)
        for (id in listOf(R.id.lockedAlbumListItem, R.id.idLicenseListItem)) {
            val row = root.findViewById<View>(id)
            val name = context.resources.getResourceEntryName(id)
            val supporting = row.findViewById<TextView>(R.id.supportingTextView)
            assertFalse("$name has no description", supporting.visibility == View.VISIBLE)
            assertEquals("$name is as tall as 回收站", trash.measuredHeight, row.measuredHeight)
        }
    }

    @Test
    fun imageCropRowIsBareIcons() = checkImageCropRow()

    @Test
    @Config(qualifiers = "w800dp")
    fun imageCropRowIsBareIconsInTheWideTree() = checkImageCropRow()

    private fun checkImageCropRow() {
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse_MediaViewer)
        val root = LayoutInflater.from(context).inflate(R.layout.activity_image_editor, null)
        val row = root.findViewById<LinearLayout>(R.id.cropToolsRow)
        assertEquals(
            listOf(R.id.cropRatioItem, R.id.cropRotateItem, R.id.cropFlipItem, R.id.cropResetButton),
            (0 until row.childCount).map { row.getChildAt(it).id },
        )
        for (id in listOf(R.id.cropRatioItem, R.id.cropRotateItem, R.id.cropFlipItem)) {
            val item = root.findViewById<View>(id)
            val name = context.resources.getResourceEntryName(id)
            assertTrue("$name has no label", all(item, TextView::class.java).isEmpty())
            val icons = all(item, ImageView::class.java)
            assertEquals("$name is one icon", 1, icons.size)
            var v: View = icons.single()
            while (v !== item) {
                assertNull("$name has no circle behind the icon", v.background)
                v = v.parent as View
            }
            assertNotNull("$name keeps its name for TalkBack", item.contentDescription)
        }
        assertEquals(
            context.getString(R.string.editor_adjust_reset),
            root.findViewById<TextView>(R.id.cropResetButton).text.toString(),
        )
    }

    @Test
    fun pickerTitleBarDoesNotPushThePagesOffScreen() {
        val context = ContextThemeWrapper(app, R.style.Theme_Glimpse)
        // The NavHostFragment container needs a FragmentActivity; a plain frame with
        // the same id and layout params is enough to check the column's geometry.
        val inflater = LayoutInflater.from(context).cloneInContext(context).apply {
            factory2 = object : LayoutInflater.Factory2 {
                override fun onCreateView(
                    parent: View?, name: String, ctx: android.content.Context,
                    attrs: android.util.AttributeSet,
                ): View? = if (name == "androidx.fragment.app.FragmentContainerView") {
                    FrameLayout(ctx, attrs)
                } else {
                    null
                }

                override fun onCreateView(
                    name: String, ctx: android.content.Context, attrs: android.util.AttributeSet,
                ): View? = onCreateView(null, name, ctx, attrs)
            }
        }
        val root = inflater.inflate(R.layout.activity_picker, null) as ViewGroup
        val appBar = root.findViewById<View>(R.id.pickerAppBarLayout)
        val pages = root.findViewById<FrameLayout>(R.id.navHostFragment)
        assertNotNull(appBar)
        assertFalse("no scrolling app bar behaviour", root is CoordinatorLayout)
        fun layout() {
            root.forceLayout()
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, 1080, 2000)
        }
        layout()
        assertTrue("pages end at the screen bottom (${pages.bottom})", pages.bottom <= 2000)
        assertTrue("pages start below the title bar", pages.top >= appBar.bottom)
        appBar.visibility = View.GONE
        layout()
        assertEquals("without the title bar the pages fill the screen", 0, pages.top)
        assertEquals(2000, pages.bottom)
    }

    @Test
    fun pickerStartsOnAllPhotosWithTheRequestedType() {
        assertEquals(null to null, PickerStart.filter("*/*"))
        assertEquals(null to null, PickerStart.filter(null))
        assertEquals(MediaType.IMAGE to null, PickerStart.filter("image/*"))
        assertEquals(MediaType.VIDEO to null, PickerStart.filter("vnd.android.cursor.dir/video"))
        assertEquals(MediaType.IMAGE to "image/png", PickerStart.filter("image/png"))
        val args = PickerStart.arguments("image/*")
        assertEquals(AlbumType.REELS, args.getSerializable("album_type"))
        assertEquals(MediaType.IMAGE, args.getSerializable("media_type"))
        assertTrue("the picker's own title bar is the only one", args.getBoolean("hide_toolbar"))
    }
}
