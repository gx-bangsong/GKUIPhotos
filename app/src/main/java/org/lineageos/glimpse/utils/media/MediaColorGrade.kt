/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

/**
 * Round 16: 【调整】 (对比度 / 饱和度 / 色温) and 【滤镜】 of the video and GIF
 * editors as one 4x5 colour matrix, with the image editor's maths and order
 * (filter first, then the adjustments). 锐化 is not a colour matrix and is
 * not offered for video.
 */
object MediaColorGrade {
    /** The combined matrix, or null when it would change nothing. */
    fun matrix(filter: ImageFilter, adjust: AdjustParameters): FloatArray? {
        val adjustMatrix = ColorMatrixMath.buildColorMatrixArray(adjust.copy(sharpen = 0))
        if (filter == ImageFilter.NONE) return adjustMatrix
        val filterMatrix = filter.matrixArray()
        return adjustMatrix?.let { ColorMatrixMath.multiply(it, filterMatrix) } ?: filterMatrix
    }

    /**
     * The matrix for a GLSL shader working on 0..1 colours: a column-major
     * mat4 (for glUniformMatrix4fv without transpose) and the offset vec4
     * (the 5th column, scaled from 0..255).
     */
    fun toGl(matrix: FloatArray): Pair<FloatArray, FloatArray> {
        val mat = FloatArray(16)
        val offset = FloatArray(4)
        for (row in 0 until 4) {
            for (col in 0 until 4) mat[col * 4 + row] = matrix[row * 5 + col]
            offset[row] = matrix[row * 5 + 4] / 255f
        }
        return mat to offset
    }
}
