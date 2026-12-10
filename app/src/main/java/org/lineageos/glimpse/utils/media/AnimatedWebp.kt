/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Animated WebP (RIFF `VP8X` + `ANIM` + `ANMF`) container support for the
 * toolbox format conversion: GIF -> animated WebP and back (round 15 ③).
 *
 * Android only encodes still WebP, so each frame is compressed on its own
 * with [Bitmap.compress] and the frame bitstreams are muxed here. Decoding
 * re-wraps each frame as a still WebP for [BitmapFactory] and composites the
 * frames with the container's blend and dispose flags. See ADR 0003.
 */
object AnimatedWebp {
    /** One RIFF chunk: four-character code and payload (without padding). */
    class Chunk(val fourCc: String, val payload: ByteArray)

    /** One `ANMF` frame and the image chunks (`ALPH`, `VP8 ` or `VP8L`) it wraps. */
    data class Frame(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val durationMs: Int,
        /** True: alpha-blend onto the previous canvas; false: overwrite. */
        val blend: Boolean,
        /** True: clear the frame rectangle to the background after showing it. */
        val disposeToBackground: Boolean,
        val chunks: List<Chunk>,
    )

    data class Animation(
        val canvasWidth: Int,
        val canvasHeight: Int,
        /** 0 = loop forever. */
        val loopCount: Int,
        val backgroundColor: Int,
        val frames: List<Frame>,
    )

    private const val FLAG_ANIMATION = 0x02
    private const val FLAG_ALPHA = 0x10
    private const val ANMF_NO_BLEND = 0x02
    private const val ANMF_DISPOSE = 0x01
    private const val ANMF_HEADER = 16
    private const val MAX_24 = 0xFFFFFF
    private val IMAGE_CHUNKS = setOf("ALPH", "VP8 ", "VP8L")

    // ----------------------------------------------------------------------
    // Container
    // ----------------------------------------------------------------------

    private fun isRiffWebp(bytes: ByteArray) = bytes.size >= 12 &&
        ascii(bytes, 0) == "RIFF" && ascii(bytes, 8) == "WEBP"

    private fun ascii(bytes: ByteArray, offset: Int) = String(bytes, offset, 4, Charsets.US_ASCII)

    private fun u24(b: ByteArray, p: Int) =
        (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16)

    private fun u32(b: ByteArray, p: Int) = u24(b, p) or ((b[p + 3].toInt() and 0xFF) shl 24)

    private fun ByteArrayOutputStream.u16(v: Int) {
        write(v and 0xFF); write((v shr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.u24(v: Int) {
        write(v and 0xFF); write((v shr 8) and 0xFF); write((v shr 16) and 0xFF)
    }

    private fun ByteArrayOutputStream.u32(v: Int) {
        u24(v); write((v ushr 24) and 0xFF)
    }

    /** Chunks laid out in [bytes] from [start] to [end]. Truncated chunks end the list. */
    private fun chunksIn(bytes: ByteArray, start: Int, end: Int): List<Chunk> {
        val out = mutableListOf<Chunk>()
        var p = start
        while (p + 8 <= end) {
            val fourCc = ascii(bytes, p)
            val size = u32(bytes, p + 4)
            if (size < 0 || p.toLong() + 8 + size > end) break
            out += Chunk(fourCc, bytes.copyOfRange(p + 8, p + 8 + size))
            p += 8 + size + (size and 1)
        }
        return out
    }

    private fun ByteArrayOutputStream.chunk(chunk: Chunk) = chunk(chunk.fourCc, chunk.payload)

    private fun ByteArrayOutputStream.chunk(fourCc: String, payload: ByteArray) {
        write(fourCc.toByteArray(Charsets.US_ASCII))
        u32(payload.size)
        write(payload)
        if (payload.size and 1 == 1) write(0)
    }

    private fun riff(body: ByteArrayOutputStream.() -> Unit): ByteArray {
        val content = ByteArrayOutputStream().apply {
            write("WEBP".toByteArray(Charsets.US_ASCII))
            body()
        }.toByteArray()
        return ByteArrayOutputStream(content.size + 8).apply {
            write("RIFF".toByteArray(Charsets.US_ASCII))
            u32(content.size)
            write(content)
        }.toByteArray()
    }

    private fun vp8x(flags: Int, width: Int, height: Int) = ByteArrayOutputStream(10).apply {
        write(flags); write(0); write(0); write(0)
        u24(width - 1); u24(height - 1)
    }.toByteArray()

    /** Top-level chunks of a RIFF/WEBP file; empty for anything else. */
    fun readChunks(bytes: ByteArray): List<Chunk> {
        if (!isRiffWebp(bytes)) return emptyList()
        val declared = u32(bytes, 4).toLong() and 0xFFFFFFFFL
        val end = minOf(bytes.size.toLong(), declared + 8).toInt()
        return chunksIn(bytes, 12, end)
    }

    /** True when [bytes] is a WebP file with an `ANIM` chunk. */
    fun isAnimated(bytes: ByteArray): Boolean = readChunks(bytes).any { it.fourCc == "ANIM" }

    /** Serialize [animation] as an animated WebP file. */
    fun writeContainer(animation: Animation): ByteArray {
        val hasAlpha = animation.frames.any { f -> f.chunks.any { it.fourCc == "ALPH" || it.fourCc == "VP8L" } }
        return riff {
            chunk("VP8X", vp8x(FLAG_ANIMATION or (if (hasAlpha) FLAG_ALPHA else 0),
                animation.canvasWidth, animation.canvasHeight))
            chunk("ANIM", ByteArrayOutputStream(6).apply {
                u32(animation.backgroundColor)
                u16(animation.loopCount.coerceIn(0, 0xFFFF))
            }.toByteArray())
            animation.frames.forEach { frame ->
                val anmf = ByteArrayOutputStream().apply {
                    u24(frame.x / 2); u24(frame.y / 2)
                    u24(frame.width - 1); u24(frame.height - 1)
                    u24(frame.durationMs.coerceIn(0, MAX_24))
                    write((if (frame.blend) 0 else ANMF_NO_BLEND) or (if (frame.disposeToBackground) ANMF_DISPOSE else 0))
                    frame.chunks.forEach { chunk(it) }
                }.toByteArray()
                chunk("ANMF", anmf)
            }
        }
    }

    /** Parse an animated WebP file; null for a still image or a non-WebP file. */
    fun parse(bytes: ByteArray): Animation? {
        val chunks = readChunks(bytes)
        val anim = chunks.firstOrNull { it.fourCc == "ANIM" } ?: return null
        val vp8x = chunks.firstOrNull { it.fourCc == "VP8X" }?.payload ?: return null
        if (vp8x.size < 10 || anim.payload.size < 6) return null
        val frames = chunks.filter { it.fourCc == "ANMF" && it.payload.size >= ANMF_HEADER }.map { c ->
            val p = c.payload
            val flags = p[15].toInt()
            Frame(
                x = u24(p, 0) * 2,
                y = u24(p, 3) * 2,
                width = u24(p, 6) + 1,
                height = u24(p, 9) + 1,
                durationMs = u24(p, 12),
                blend = flags and ANMF_NO_BLEND == 0,
                disposeToBackground = flags and ANMF_DISPOSE != 0,
                chunks = chunksIn(p, ANMF_HEADER, p.size).filter { it.fourCc in IMAGE_CHUNKS },
            )
        }
        return Animation(
            canvasWidth = u24(vp8x, 4) + 1,
            canvasHeight = u24(vp8x, 7) + 1,
            loopCount = (anim.payload[4].toInt() and 0xFF) or ((anim.payload[5].toInt() and 0xFF) shl 8),
            backgroundColor = u32(anim.payload, 0),
            frames = frames,
        )
    }

    /** The image chunks (`ALPH` + `VP8 `, or `VP8L`) of a still WebP file. */
    fun frameChunks(stillWebp: ByteArray): List<Chunk> =
        readChunks(stillWebp).filter { it.fourCc in IMAGE_CHUNKS }

    /** A standalone still WebP file holding one frame's image chunks. */
    fun stillImage(frame: Frame): ByteArray = riff {
        if (frame.chunks.any { it.fourCc == "ALPH" }) {
            chunk("VP8X", vp8x(FLAG_ALPHA, frame.width, frame.height))
        }
        frame.chunks.forEach { chunk(it) }
    }

    /**
     * Mux still WebP files (one per frame, all [canvasWidth] x [canvasHeight])
     * into an animated WebP with the given per-frame durations.
     */
    fun assemble(
        stillFrames: List<ByteArray>,
        durationsMs: List<Int>,
        canvasWidth: Int,
        canvasHeight: Int,
        loopCount: Int = 0,
    ): ByteArray {
        require(stillFrames.isNotEmpty()) { "No frames to encode" }
        val frames = stillFrames.mapIndexed { i, still ->
            val chunks = frameChunks(still)
            require(chunks.isNotEmpty()) { "Frame $i is not a WebP image" }
            Frame(0, 0, canvasWidth, canvasHeight, durationsMs.getOrElse(i) { 100 },
                blend = false, disposeToBackground = false, chunks = chunks)
        }
        return writeContainer(Animation(canvasWidth, canvasHeight, loopCount, 0, frames))
    }

    // ----------------------------------------------------------------------
    // Compositing
    // ----------------------------------------------------------------------

    /**
     * Draw a decoded frame ([pixels], ARGB, [w] x [h]) at ([x], [y]) onto
     * [canvas] (ARGB, [canvasWidth] wide): alpha-blend when [blend], otherwise
     * overwrite.
     */
    fun composite(canvas: IntArray, canvasWidth: Int, pixels: IntArray, x: Int, y: Int, w: Int, h: Int, blend: Boolean) {
        val canvasHeight = canvas.size / canvasWidth
        for (row in 0 until h) {
            val cy = y + row
            if (cy < 0 || cy >= canvasHeight) continue
            for (col in 0 until w) {
                val cx = x + col
                if (cx < 0 || cx >= canvasWidth) continue
                val src = pixels[row * w + col]
                val i = cy * canvasWidth + cx
                canvas[i] = if (blend) over(src, canvas[i]) else src
            }
        }
    }

    /** Non-premultiplied source-over. */
    private fun over(src: Int, dst: Int): Int {
        val sa = src ushr 24
        if (sa == 0xFF) return src
        if (sa == 0) return dst
        val da = dst ushr 24
        // Weights in 1/255^2 units.
        val dw = da * (255 - sa)
        val outA255 = sa * 255 + dw
        if (outA255 == 0) return 0
        fun ch(shift: Int): Int {
            val s = (src shr shift) and 0xFF
            val d = (dst shr shift) and 0xFF
            return ((s * sa * 255 + d * dw + outA255 / 2) / outA255).coerceIn(0, 255)
        }
        val outA = (outA255 + 127) / 255
        return (outA shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Dispose a frame rectangle to transparent background. */
    fun clearRect(canvas: IntArray, canvasWidth: Int, x: Int, y: Int, w: Int, h: Int) {
        val canvasHeight = canvas.size / canvasWidth
        for (cy in maxOf(0, y) until minOf(canvasHeight, y + h)) {
            for (cx in maxOf(0, x) until minOf(canvasWidth, x + w)) {
                canvas[cy * canvasWidth + cx] = 0
            }
        }
    }

    // ----------------------------------------------------------------------
    // Bitmaps
    // ----------------------------------------------------------------------

    /** Encode full-canvas frames as an animated, lossy WebP. */
    fun encode(frames: List<GifCodec.GifFrame>, out: OutputStream, quality: Int = 80, loopCount: Int = 0) {
        require(frames.isNotEmpty()) { "No frames to encode" }
        val width = frames.first().bitmap.width
        val height = frames.first().bitmap.height
        val stills = frames.map { frame ->
            val bitmap = if (frame.bitmap.width != width || frame.bitmap.height != height) {
                Bitmap.createScaledBitmap(frame.bitmap, width, height, true)
            } else {
                frame.bitmap
            }
            val bytes = ByteArrayOutputStream().also {
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality.coerceIn(1, 100), it)
            }.toByteArray()
            if (bitmap !== frame.bitmap) bitmap.recycle()
            bytes
        }
        out.write(assemble(stills, frames.map { it.delayMs }, width, height, loopCount))
    }

    /** Decode an animated WebP into composited full-canvas frames; null when not animated. */
    fun decode(bytes: ByteArray, maxFrames: Int = 512): List<GifCodec.GifFrame>? {
        val animation = parse(bytes) ?: return null
        val w = animation.canvasWidth
        val h = animation.canvasHeight
        val canvas = IntArray(w * h)
        val out = mutableListOf<GifCodec.GifFrame>()
        try {
            for (frame in animation.frames.take(maxFrames)) {
                val still = stillImage(frame)
                val decoded = BitmapFactory.decodeByteArray(still, 0, still.size, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }) ?: continue
                val fw = minOf(decoded.width, frame.width)
                val fh = minOf(decoded.height, frame.height)
                val pixels = IntArray(fw * fh)
                decoded.getPixels(pixels, 0, fw, 0, 0, fw, fh)
                decoded.recycle()
                composite(canvas, w, pixels, frame.x, frame.y, fw, fh, frame.blend)
                out += GifCodec.GifFrame(Bitmap.createBitmap(canvas, w, h, Bitmap.Config.ARGB_8888), frame.durationMs)
                if (frame.disposeToBackground) clearRect(canvas, w, frame.x, frame.y, frame.width, frame.height)
            }
        } catch (e: Throwable) {
            out.forEach { it.bitmap.recycle() }
            throw e
        }
        return out
    }
}
