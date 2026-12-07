/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.resources

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 05: every in-app `ic_*` vector must be a standard Material icon, recorded
 * by the Material Design Authors SPDX header that upstream icons already carry.
 * Launcher artwork and state-list selectors (which only reference other icons)
 * are not Material icons and are excluded.
 */
class MaterialIconProvenanceTest {
    private val drawable = listOf(File("src/main/res/drawable"), File("app/src/main/res/drawable"))
        .first { it.isDirectory }

    @Test fun everyIconVectorIsAMaterialIcon() {
        val offenders = drawable.listFiles { f -> f.name.startsWith("ic_") && f.extension == "xml" }.orEmpty()
            .filterNot { it.name.startsWith("ic_launcher_") }
            .filter { it.readText().contains("<vector") }
            .filterNot { it.readText().contains("SPDX-FileCopyrightText: Material Design Authors / Google LLC") }
            .map { it.name }
            .sorted()
        assertTrue("icons without the Material Design Authors header: $offenders", offenders.isEmpty())
    }

    /**
     * Round 12: `ic_filters` declared a 960-unit viewport around 24-unit
     * paths, so the filter tab drew its icon at 1/40 size (invisible). The
     * largest path coordinate must be on the scale of the viewport.
     */
    @Test fun everyIconViewportMatchesItsPathCoordinates() {
        val number = Regex("""-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")
        val offenders = drawable.listFiles { f -> f.name.startsWith("ic_") && f.extension == "xml" }.orEmpty()
            .filterNot { it.name.startsWith("ic_launcher_") }
            .map { it.name to it.readText() }
            .filter { (_, text) -> text.contains("<vector") }
            .mapNotNull { (name, text) ->
                val viewport = listOf("viewportWidth", "viewportHeight")
                    .mapNotNull { Regex("""android:$it="([\d.]+)"""").find(text)?.groupValues?.get(1)?.toFloat() }
                    .maxOrNull() ?: return@mapNotNull "$name (no viewport)"
                val extent = Regex("""android:pathData="([^"]*)"""").findAll(text)
                    .flatMap { number.findAll(it.groupValues[1]) }
                    .maxOfOrNull { kotlin.math.abs(it.value.toFloat()) } ?: return@mapNotNull null
                val ratio = extent / viewport
                if (ratio in 0.5f..1.5f) null else "$name (viewport $viewport, paths up to $extent)"
            }
            .sorted()
        assertTrue("icons whose viewport does not fit their paths: $offenders", offenders.isEmpty())
    }
}
