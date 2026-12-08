/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Tab row of the video / GIF editor shell (round 15 ④⑤): 【视频】【裁剪】
 * or 【动图】【裁剪】【滤镜】. One page of tools is shown per tab.
 */
@Suppress("UNUSED_PARAMETER")
class MediaEditorTabs(
    private val row: LinearLayout,
    labels: List<CharSequence>,
    private val pages: List<View>,
    private val onSelected: (Int) -> Unit = {},
) {
    val tabs: List<TextView> = emptyList()

    var selected: Int = 0
        private set

    fun select(index: Int) {
    }
}
