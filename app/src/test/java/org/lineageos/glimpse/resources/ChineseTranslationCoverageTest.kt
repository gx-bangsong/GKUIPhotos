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

    /**
     * Round 11: UI text in Kotlin goes through string resources too. Allowed
     * exceptions are data, not UI copy: the China-specific ID photo spec
     * catalog and the delivery/shopping app names plus the path keywords
     * that match their folders.
     */
    @Test fun kotlinDoesNotHardcodeChineseUiText() {
        val allowed = setOf("IdPhotoCatalog.kt", "SourceAlbumAggregator.kt", "SourceAlbumRulesRepository.kt")
        val java = File(res.parentFile, "java")
        val literal = Regex(""""((?:[^"\\]|\\.)*)"""")
        val cjk = Regex("[\\u4e00-\\u9fff]")
        val offenders = java.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name !in allowed }
            .flatMap { file ->
                file.readLines().asSequence().mapIndexedNotNull { i, line ->
                    val code = line.trim()
                    if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*")) return@mapIndexedNotNull null
                    val hit = literal.findAll(line.substringBefore("//")).any { cjk.containsMatchIn(it.groupValues[1]) }
                    if (hit) "${file.name}:${i + 1}" else null
                }
            }
            .toList()
        assertTrue("hardcoded Chinese UI text in Kotlin: $offenders", offenders.isEmpty())
    }

    /**
     * Round 12 follow-up: toasts must come from string resources. The smart
     * album rule import / export failures showed English "Import failed" /
     * "Export failed" (and an "unknown" placeholder) in every language.
     * Literals made only of templates and symbols (e.g. "${speed}x") are fine.
     */
    @Test fun kotlinToastsAndFailureTextUseStringResources() {
        val java = File(res.parentFile, "java")
        val literal = Regex(""""((?:[^"\\]|\\.)*)"""")
        val template = Regex("""\$\{[^}]*}|\$\w+""")
        val words = Regex("[A-Za-z]{2,}")
        val offenders = java.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().asSequence().mapIndexedNotNull { i, line ->
                    val code = line.substringBefore("//")
                    val toastText = "Toast.makeText(" in code && literal.findAll(code)
                        .any { words.containsMatchIn(it.groupValues[1].replace(template, "")) }
                    val placeholder = Regex("""\?:\s*"(unknown|Unknown|error|Error)"""").containsMatchIn(code)
                    if (toastText || placeholder) "${file.name}:${i + 1}" else null
                }
            }
            .toList()
        assertTrue("toast / failure text not from string resources: $offenders", offenders.isEmpty())
    }

    /** zh-TW must not use simplified-only characters (e.g. the old "塗抹粗细"). */
    @Test fun traditionalChineseHasNoSimplifiedCharacters() {
        val simplifiedOnly = "细设图编辑选择删页览读败认证级线这个们时间对话项应该头发颜贴纸画笔复儿车门马鸟鱼东为过还后请输开关闭简体"
        val text = File(res, "values-zh-rTW/strings.xml").readText()
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        val offenders = Regex(">([^<]+)<").findAll(text)
            .map { it.groupValues[1] }
            .filter { value -> value.any { it in simplifiedOnly } }
            .toList()
        assertTrue("simplified characters in values-zh-rTW: $offenders", offenders.isEmpty())
    }
}
