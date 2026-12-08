/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import java.io.OutputStream

/**
 * Animated WebP (RIFF `VP8X` + `ANIM` + `ANMF`) container support for the
 * toolbox format conversion: GIF -> animated WebP and back.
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

    /** Top-level chunks of a RIFF/WEBP file. */
    fun readChunks(bytes: ByteArray): List<Chunk> = TODO("round 15")

    /** True when [bytes] is a WebP file with an `ANIM` chunk. */
    fun isAnimated(bytes: ByteArray): Boolean = TODO("round 15")

    /** Serialize [animation] as an animated WebP file. */
    fun writeContainer(animation: Animation): ByteArray = TODO("round 15")

    /** Parse an animated WebP file; null for a still image or a non-WebP file. */
    fun parse(bytes: ByteArray): Animation? = TODO("round 15")

    /** The image chunks (`ALPH` + `VP8 `, or `VP8L`) of a still WebP file. */
    fun frameChunks(stillWebp: ByteArray): List<Chunk> = TODO("round 15")

    /** A standalone still WebP file holding one frame's image chunks. */
    fun stillImage(frame: Frame): ByteArray = TODO("round 15")

    /**
     * Mux still WebP files (one per frame, all [canvasWidth] x [canvasHeight])
     * into an animated WebP with the given per-frame durations.
     */
    @Suppress("UNUSED_PARAMETER")
    fun assemble(
        stillFrames: List<ByteArray>,
        durationsMs: List<Int>,
        canvasWidth: Int,
        canvasHeight: Int,
        loopCount: Int = 0,
    ): ByteArray = TODO("round 15")

    /**
     * Draw a decoded frame ([pixels], ARGB, [w] x [h]) at ([x], [y]) onto
     * [canvas] (ARGB, [canvasWidth] wide): alpha-blend when [blend], otherwise
     * overwrite.
     */
    @Suppress("UNUSED_PARAMETER")
    fun composite(canvas: IntArray, canvasWidth: Int, pixels: IntArray, x: Int, y: Int, w: Int, h: Int, blend: Boolean) {
        TODO("round 15")
    }

    /** Dispose a frame rectangle to transparent background. */
    @Suppress("UNUSED_PARAMETER")
    fun clearRect(canvas: IntArray, canvasWidth: Int, x: Int, y: Int, w: Int, h: Int) {
        TODO("round 15")
    }

    /** Encode full-canvas frames as an animated, lossy WebP. */
    @Suppress("UNUSED_PARAMETER")
    fun encode(frames: List<GifCodec.GifFrame>, out: OutputStream, quality: Int = 80, loopCount: Int = 0) {
        TODO("round 15")
    }

    /** Decode an animated WebP into composited full-canvas frames; null when not animated. */
    @Suppress("UNUSED_PARAMETER")
    fun decode(bytes: ByteArray, maxFrames: Int = 512): List<GifCodec.GifFrame>? = TODO("round 15")
}
