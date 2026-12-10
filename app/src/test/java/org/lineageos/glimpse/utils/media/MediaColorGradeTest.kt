/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Round 16: 【调整】 (对比度 / 饱和度 / 色温) and 【滤镜】 of the video and GIF
 * editors use the image editor's maths, as one colour matrix: the filter
 * first, then the adjustments (as ImageEditorActivity.refreshBaseBitmap).
 */
class MediaColorGradeTest {

    @Test
    fun noEditsMeansNoMatrix() {
        assertNull(MediaColorGrade.matrix(ImageFilter.NONE, AdjustParameters()))
        // 锐化 is not offered for video; it never makes a matrix.
        assertNull(MediaColorGrade.matrix(ImageFilter.NONE, AdjustParameters(sharpen = 50)))
    }

    @Test
    fun filterArraysAreTheImageEditorFilters() {
        assertArrayEquals(ColorMatrixMath.createIdentityMatrix(), ImageFilter.NONE.matrixArray(), 0.0001f)
        assertArrayEquals(ColorMatrixMath.createSaturationMatrix(-100), ImageFilter.GRAYSCALE.matrixArray(), 0.0001f)
        assertArrayEquals(floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0f), ImageFilter.SEPIA.matrixArray().copyOfRange(0, 5), 0.0001f)
        assertEquals(255f, ImageFilter.INVERT.matrixArray()[4], 0f)
        assertEquals(-1f, ImageFilter.INVERT.matrixArray()[0], 0f)
        assertArrayEquals(ColorMatrixMath.createTemperatureMatrix(80), ImageFilter.WARM.matrixArray(), 0.0001f)
        assertArrayEquals(ColorMatrixMath.createTemperatureMatrix(-80), ImageFilter.COOL.matrixArray(), 0.0001f)
    }

    @Test
    fun theFilterComesBeforeTheAdjustments() {
        val adjust = AdjustParameters(saturation = -20, contrast = 40, temperature = 30)
        val adjustOnly = requireNotNull(ColorMatrixMath.buildColorMatrixArray(adjust))
        assertArrayEquals(adjustOnly, MediaColorGrade.matrix(ImageFilter.NONE, adjust), 0.0001f)
        assertArrayEquals(
            ImageFilter.GRAYSCALE.matrixArray(),
            MediaColorGrade.matrix(ImageFilter.GRAYSCALE, AdjustParameters()),
            0.0001f,
        )
        assertArrayEquals(
            ColorMatrixMath.multiply(adjustOnly, ImageFilter.SEPIA.matrixArray()),
            MediaColorGrade.matrix(ImageFilter.SEPIA, adjust),
            0.0001f,
        )
    }

    @Test
    fun theShaderFormGivesTheSameColours() {
        val m = requireNotNull(MediaColorGrade.matrix(ImageFilter.INVERT, AdjustParameters(contrast = 30, temperature = -40)))
        val (mat, offset) = MediaColorGrade.toGl(m)
        assertEquals(16, mat.size)
        assertEquals(4, offset.size)
        for (rgba in listOf(floatArrayOf(0.2f, 0.5f, 0.9f, 1f), floatArrayOf(1f, 0f, 0.3f, 1f))) {
            for (row in 0 until 4) {
                // Android: 0..255 colours, offset in the 5th column.
                val android = (0 until 4).sumOf { c -> (m[row * 5 + c] * rgba[c] * 255f).toDouble() } + m[row * 5 + 4]
                // GLSL: column-major mat4 times 0..1 colour, plus offset.
                val gl = (0 until 4).sumOf { c -> (mat[c * 4 + row] * rgba[c]).toDouble() } + offset[row]
                assertEquals("row $row", android / 255.0, gl, 0.0001)
            }
        }
    }
}
