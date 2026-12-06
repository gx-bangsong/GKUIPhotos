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
}
