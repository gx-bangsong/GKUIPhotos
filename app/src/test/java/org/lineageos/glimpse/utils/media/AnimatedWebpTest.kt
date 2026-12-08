/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Round 15 ③: 格式转换 keeps GIF animation when converting to WebP (and
 * back). Android only encodes still WebP, so frames are muxed into the RIFF
 * `VP8X` + `ANIM` + `ANMF` container here.
 */
class AnimatedWebpTest {

    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

    private fun chunk(fourCc: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(fourCc.toByteArray(Charsets.US_ASCII))
        out.write(le32(payload.size))
        out.write(payload)
        if (payload.size % 2 == 1) out.write(0)
        return out.toByteArray()
    }

    private fun riff(vararg chunks: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().apply {
            write("WEBP".toByteArray(Charsets.US_ASCII))
            chunks.forEach { write(it) }
        }.toByteArray()
        return "RIFF".toByteArray(Charsets.US_ASCII) + le32(body.size) + body
    }

    /** Fake image bitstreams: content does not matter to the muxer. */
    private val vp8lA = byteArrayOf(0x2F, 1, 2, 3, 4) // odd length -> padded
    private val vp8lB = byteArrayOf(0x2F, 9, 8, 7, 6, 5)

    private fun sample() = AnimatedWebp.Animation(
        canvasWidth = 320,
        canvasHeight = 200,
        loopCount = 0,
        backgroundColor = 0,
        frames = listOf(
            AnimatedWebp.Frame(0, 0, 320, 200, 100, blend = false, disposeToBackground = false,
                chunks = listOf(AnimatedWebp.Chunk("VP8L", vp8lA))),
            AnimatedWebp.Frame(4, 2, 10, 6, 120, blend = true, disposeToBackground = true,
                chunks = listOf(AnimatedWebp.Chunk("VP8L", vp8lB))),
        ),
    )

    @Test
    fun containerIsAValidRiffWithAnimationFlagAndCanvasSize() {
        val bytes = AnimatedWebp.writeContainer(sample())
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        val riffSize = (bytes[4].toInt() and 0xFF) or ((bytes[5].toInt() and 0xFF) shl 8) or
            ((bytes[6].toInt() and 0xFF) shl 16) or ((bytes[7].toInt() and 0xFF) shl 24)
        assertEquals(bytes.size - 8, riffSize)
        assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
        val chunks = AnimatedWebp.readChunks(bytes)
        assertEquals(listOf("VP8X", "ANIM", "ANMF", "ANMF"), chunks.map { it.fourCc })
        val vp8x = chunks[0].payload
        assertEquals(10, vp8x.size)
        assertTrue("animation flag", vp8x[0].toInt() and 0x02 != 0)
        assertArrayEquals(byteArrayOf(63, 1, 0), vp8x.copyOfRange(4, 7)) // 319
        assertArrayEquals(byteArrayOf(-57, 0, 0), vp8x.copyOfRange(7, 10)) // 199
        // ANIM: background colour, then loop count 0 = forever.
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0), chunks[1].payload)
        assertTrue(AnimatedWebp.isAnimated(bytes))
    }

    @Test
    fun anmfHeaderEncodesOffsetSizeDurationAndFlags() {
        val second = AnimatedWebp.readChunks(AnimatedWebp.writeContainer(sample()))[3].payload
        assertArrayEquals(
            byteArrayOf(2, 0, 0, 1, 0, 0, 9, 0, 0, 5, 0, 0, 120, 0, 0, 0x01),
            second.copyOfRange(0, 16),
        )
        val first = AnimatedWebp.readChunks(AnimatedWebp.writeContainer(sample()))[2].payload
        // Overwrite (no blend) sets bit 1; no disposal leaves bit 0 clear.
        assertEquals(0x02, first[15].toInt())
        // The image chunk follows the 16-byte header, padded to even length.
        assertEquals("VP8L", String(second, 16, 4, Charsets.US_ASCII))
    }

    @Test
    fun parseRoundTripsWhatWriteContainerWrote() {
        val parsed = assertNotNullAnd(AnimatedWebp.parse(AnimatedWebp.writeContainer(sample())))
        assertEquals(320, parsed.canvasWidth)
        assertEquals(200, parsed.canvasHeight)
        assertEquals(0, parsed.loopCount)
        assertEquals(2, parsed.frames.size)
        val f = parsed.frames[1]
        assertEquals(listOf(4, 2, 10, 6, 120), listOf(f.x, f.y, f.width, f.height, f.durationMs))
        assertTrue(f.blend)
        assertTrue(f.disposeToBackground)
        assertFalse(parsed.frames[0].blend)
        assertArrayEquals(vp8lA, parsed.frames[0].chunks.single().payload)
        assertArrayEquals(vp8lB, f.chunks.single().payload)
    }

    @Test
    fun stillAndNonWebpFilesAreNotAnimated() {
        val still = riff(chunk("VP8L", vp8lA))
        assertFalse(AnimatedWebp.isAnimated(still))
        assertNull(AnimatedWebp.parse(still))
        val gif = "GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(20)
        assertFalse(AnimatedWebp.isAnimated(gif))
        assertNull(AnimatedWebp.parse(gif))
    }

    @Test
    fun frameChunksExtractTheBitstreamOfAStillWebp() {
        assertEquals(listOf("VP8L"), AnimatedWebp.frameChunks(riff(chunk("VP8L", vp8lA))).map { it.fourCc })
        // Lossy with alpha: VP8X + ALPH + VP8 — the frame keeps ALPH and VP8.
        val vp8x = ByteArray(10).also { it[0] = 0x10 }
        val lossyAlpha = riff(chunk("VP8X", vp8x), chunk("ALPH", byteArrayOf(1, 2)), chunk("VP8 ", byteArrayOf(3, 4, 5)))
        val chunks = AnimatedWebp.frameChunks(lossyAlpha)
        assertEquals(listOf("ALPH", "VP8 "), chunks.map { it.fourCc })
        assertArrayEquals(byteArrayOf(3, 4, 5), chunks[1].payload)
    }

    @Test
    fun stillImageWrapsOneFrameAsAStandaloneWebp() {
        val plain = AnimatedWebp.Frame(0, 0, 10, 6, 50, false, false, listOf(AnimatedWebp.Chunk("VP8L", vp8lA)))
        assertEquals(listOf("VP8L"), AnimatedWebp.readChunks(AnimatedWebp.stillImage(plain)).map { it.fourCc })

        val alpha = plain.copy(chunks = listOf(AnimatedWebp.Chunk("ALPH", byteArrayOf(1)), AnimatedWebp.Chunk("VP8 ", byteArrayOf(2, 3))))
        val chunks = AnimatedWebp.readChunks(AnimatedWebp.stillImage(alpha))
        assertEquals(listOf("VP8X", "ALPH", "VP8 "), chunks.map { it.fourCc })
        val vp8x = chunks[0].payload
        assertTrue("alpha flag", vp8x[0].toInt() and 0x10 != 0)
        assertFalse("not animated", vp8x[0].toInt() and 0x02 != 0)
        assertArrayEquals(byteArrayOf(9, 0, 0, 5, 0, 0), vp8x.copyOfRange(4, 10))
    }

    @Test
    fun assembleKeepsEveryFrameDurationAndLoopsForever() {
        val stills = listOf(riff(chunk("VP8L", vp8lA)), riff(chunk("VP8L", vp8lB)), riff(chunk("VP8L", vp8lA)))
        val bytes = AnimatedWebp.assemble(stills, listOf(40, 100, 1000), 32, 24)
        val parsed = assertNotNullAnd(AnimatedWebp.parse(bytes))
        assertEquals(32, parsed.canvasWidth)
        assertEquals(24, parsed.canvasHeight)
        assertEquals(0, parsed.loopCount)
        assertEquals(listOf(40, 100, 1000), parsed.frames.map { it.durationMs })
        parsed.frames.forEach {
            assertEquals(listOf(0, 0, 32, 24), listOf(it.x, it.y, it.width, it.height))
            // Full-canvas frames replace the previous one.
            assertFalse(it.blend)
        }
        assertArrayEquals(vp8lB, parsed.frames[1].chunks.single().payload)
    }

    @Test
    fun compositeBlendsOrOverwritesAndClearRectDisposes() {
        val red = 0xFFFF0000.toInt()
        val canvas = IntArray(4) { red } // 2 x 2
        val clear = intArrayOf(0)
        AnimatedWebp.composite(canvas, 2, clear, 1, 0, 1, 1, blend = true)
        assertEquals("transparent pixel over red keeps red", red, canvas[1])
        AnimatedWebp.composite(canvas, 2, clear, 1, 0, 1, 1, blend = false)
        assertEquals("overwrite replaces", 0, canvas[1])

        val halfBlue = 0x800000FF.toInt()
        AnimatedWebp.composite(canvas, 2, intArrayOf(halfBlue), 0, 1, 1, 1, blend = true)
        val c = canvas[2]
        assertEquals(0xFF, c ushr 24)
        assertTrue("red ~ half", ((c shr 16) and 0xFF) in 0x7C..0x83)
        assertTrue("blue ~ half", (c and 0xFF) in 0x7C..0x83)

        AnimatedWebp.clearRect(canvas, 2, 0, 0, 2, 1)
        assertEquals(0, canvas[0])
        assertEquals(0, canvas[1])
        assertEquals(c, canvas[2])
    }

    private fun <T> assertNotNullAnd(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
