/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.resources

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Ticket 03: every translatable default string must exist in zh-CN and zh-TW, and
 * layouts must not hardcode Chinese UI text (tools:text previews are allowed).
 *
 * Pure JVM: reads the resource XML from the module directory (Gradle runs unit
 * tests with the module as the working directory).
 */
class ChineseTranslationCoverageTest {
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    private fun translatableNames(dir: String, onlyTranslatable: Boolean): Set<String> =
        File(res, dir).listFiles { f -> f.extension == "xml" }.orEmpty().flatMap { file ->
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val root = doc.documentElement
            (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
                .filter { it.tagName in setOf("string", "plurals", "string-array") }
                .filter { !onlyTranslatable || it.getAttribute("translatable") != "false" }
                .map { it.getAttribute("name") }
        }.toSet()

    private fun assertComplete(locale: String) {
        val missing = translatableNames("values", onlyTranslatable = true) -
            translatableNames("values-$locale", onlyTranslatable = false)
        assertEquals("values-$locale is missing translations: ${missing.sorted()}", emptySet<String>(), missing)
    }

    @Test fun simplifiedChineseIsComplete() = assertComplete("zh-rCN")

    @Test fun traditionalChineseIsComplete() = assertComplete("zh-rTW")

    @Test fun layoutsDoNotHardcodeChineseText() {
        val cjk = Regex("""android:(text|hint|contentDescription|title)="[^"@?]*[\u4e00-\u9fff][^"]*"""")
        val offenders = res.listFiles { f -> f.isDirectory && f.name.startsWith("layout") }.orEmpty()
            .flatMap { dir -> dir.listFiles { f -> f.extension == "xml" }.orEmpty().toList() }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    if (cjk.containsMatchIn(line)) "${file.parentFile.name}/${file.name}:${i + 1}" else null
                }
            }
        assertTrue("hardcoded Chinese in layouts: $offenders", offenders.isEmpty())
    }

    @Test fun noBrandComparisonInDefaultStrings() {
        val text = File(res, "values/strings.xml").readText()
        assertTrue("default strings must not compare the app with OPPO", !text.contains("OPPO"))
    }
}
