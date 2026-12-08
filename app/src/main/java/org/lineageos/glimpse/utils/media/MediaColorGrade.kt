/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

/** Round 16: 调整 + 滤镜 of the video and GIF editors as one colour matrix. */
object MediaColorGrade {
    /** Stub: round 16 test commit. */
    fun matrix(filter: ImageFilter, adjust: AdjustParameters): FloatArray? = null

    /** Stub: round 16 test commit. */
    fun toGl(matrix: FloatArray): Pair<FloatArray, FloatArray> = FloatArray(16) to FloatArray(4)
}
