/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lineageos.glimpse.utils.media.ImageToolbox.ConversionPlan

/** Round 15 ③: which sources keep their animation in 格式转换. */
class ImageToolboxConversionPlanTest {

    private val gif = "GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(32)
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(32)
    private val stillWebp = "RIFF".toByteArray(Charsets.US_ASCII) + byteArrayOf(14, 0, 0, 0) +
        "WEBPVP8L".toByteArray(Charsets.US_ASCII) + byteArrayOf(2, 0, 0, 0, 0x2F, 0)
    private val animatedWebp = AnimatedWebp.writeContainer(
        AnimatedWebp.Animation(
            2, 2, 0, 0,
            listOf(AnimatedWebp.Frame(0, 0, 2, 2, 100, false, false, listOf(AnimatedWebp.Chunk("VP8L", byteArrayOf(0x2F))))),
        ),
    )

    @Test
    fun gifToWebpBecomesAnAnimatedWebp() {
        assertEquals(ConversionPlan.ANIMATED_WEBP, ImageToolbox.conversionPlan(gif, ImageTargetFormat.WEBP))
    }

    @Test
    fun animatedWebpToGifKeepsTheAnimation() {
        assertEquals(ConversionPlan.ANIMATED_GIF, ImageToolbox.conversionPlan(animatedWebp, ImageTargetFormat.GIF))
    }

    @Test
    fun stillSourcesToGifAreOneFrameGifs() {
        assertEquals(ConversionPlan.STILL_GIF, ImageToolbox.conversionPlan(png, ImageTargetFormat.GIF))
        assertEquals(ConversionPlan.STILL_GIF, ImageToolbox.conversionPlan(stillWebp, ImageTargetFormat.GIF))
    }

    @Test
    fun otherTargetsStayStill() {
        assertEquals(ConversionPlan.STILL, ImageToolbox.conversionPlan(gif, ImageTargetFormat.JPEG))
        assertEquals(ConversionPlan.STILL, ImageToolbox.conversionPlan(animatedWebp, ImageTargetFormat.PNG))
        assertEquals(ConversionPlan.STILL, ImageToolbox.conversionPlan(png, ImageTargetFormat.WEBP))
    }

    @Test
    fun gifIsAConvertTarget() {
        assertEquals("image/gif", ImageTargetFormat.GIF.mime)
        assertEquals("gif", ImageTargetFormat.GIF.ext)
        assertTrue(ImageTargetFormat.entries.contains(ImageTargetFormat.GIF))
    }
}
