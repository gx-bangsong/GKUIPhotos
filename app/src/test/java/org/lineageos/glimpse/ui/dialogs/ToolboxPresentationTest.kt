/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ui.dialogs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lineageos.glimpse.ui.dialogs.ImageToolboxBottomSheet.Section

/**
 * Round 12 (OnePlus 7T Pro, portrait split top pane ~385x253dp): the
 * toolbox opened from the viewer's 压缩 / 转换 capsule.
 */
class ToolboxPresentationTest {

    @Test
    fun aSingleSectionDoesNotRepeatItsTitleAsAHeader() {
        // Sheet title "压缩" above a "压缩" header was the reported duplicate.
        assertFalse(toolboxShowsSectionHeaders(Section.COMPRESS))
        assertFalse(toolboxShowsSectionHeaders(Section.CONVERT))
        // The full toolbox needs the headers to tell its sections apart.
        assertTrue(toolboxShowsSectionHeaders(Section.ALL))
    }

    @Test
    fun aShortWindowOpensTheToolboxFullyExpanded() {
        // The ~253dp split pane: a half-height sheet half covered the
        // viewer's bottom bar.
        assertTrue(toolboxExpandsFully(landscape = false, screenHeightDp = 253))
        assertTrue(toolboxExpandsFully(landscape = false, screenHeightDp = 479))
        // Landscape keeps the earlier behaviour.
        assertTrue(toolboxExpandsFully(landscape = true, screenHeightDp = 900))
        // A full-height portrait phone keeps the default peek.
        assertFalse(toolboxExpandsFully(landscape = false, screenHeightDp = 480))
        assertFalse(toolboxExpandsFully(landscape = false, screenHeightDp = 780))
        // Unknown height: no change.
        assertFalse(toolboxExpandsFully(landscape = false, screenHeightDp = 0))
    }
}
