/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.utils.media

import android.content.Context
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Video editor export (round 15 ④, ADR 0003), on platform codecs only — no
 * vendored transcoding library:
 *
 * - 剪辑: frames outside [Request.startUs, Request.endUs) are dropped and
 *   timestamps start at 0; audio samples in the range are copied as-is.
 * - 静音: the audio track is left out.
 * - 裁剪: the decoder renders into a GL texture; the crop is drawn into the
 *   encoder's input surface at the cropped size (same resolution, no scaling).
 *   Source rotation plus the 90° steps are written as MP4 orientation.
 * - 拉直 (round 16): the crop is a turned quad of the coded frame
 *   ([MediaEditGeometry.sampleQuad]); samples outside the frame are black.
 * - 调整 / 滤镜 (round 16): one 4x5 colour matrix ([MediaColorGrade]) in
 *   the fragment shader.
 * - 变速 (round 17): frame times are divided by the speed (at most 60 fps,
 *   extra frames dropped); a sped-up or slowed-down copy has no audio.
 *
 * Output is H.264 MP4. Runs on the calling (background) thread.
 */
object VideoExporter {
    private const val TAG = "VideoExporter"
    private const val TIMEOUT_US = 10_000L
    private const val STALL_MS = 15_000L

    class Request(
        val source: Uri,
        val startUs: Long,
        val endUs: Long,
        val mute: Boolean,
        /** Crop normalized to the displayed (source + user rotated) frame; null = whole frame. */
        val displayCrop: RectF?,
        /** Extra clockwise rotation chosen in the editor (0 / 90 / 180 / 270). */
        val userRotation: Int,
        /** 拉直: clockwise degrees on top of the quarter turns. */
        val straighten: Float = 0f,
        /** 调整 + 滤镜 as a 4x5 colour matrix; null = colours untouched. */
        val colorMatrix: FloatArray? = null,
        /** 1X button: 0.5 .. 4; anything but 1 drops the audio. */
        val speed: Float = 1f,
    ) {
        /** Audio is copied only at 1X and when not muted. */
        val keepsAudio: Boolean get() = !mute && abs(speed - 1f) < 0.001f
    }

    fun export(
        context: Context,
        request: Request,
        output: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ) {
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var renderer: CropRenderer? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var ok = false
        try {
            videoExtractor.setDataSource(context, request.source, null)
            val videoTrack = findTrack(videoExtractor, "video/") ?: error("No video track")
            videoExtractor.selectTrack(videoTrack)
            val inFormat = videoExtractor.getTrackFormat(videoTrack)
            val codedW = inFormat.getInteger(MediaFormat.KEY_WIDTH)
            val codedH = inFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val sourceRotation = intOrNull(inFormat, MediaFormat.KEY_ROTATION) ?: 0
            val totalRotation = (((sourceRotation + request.userRotation) % 360) + 360) % 360
            val quad = MediaEditGeometry.sampleQuad(
                codedW, codedH, totalRotation, request.straighten,
                request.displayCrop?.let { floatArrayOf(it.left, it.top, it.right, it.bottom) },
            )
            val outW = quad.width
            val outH = quad.height
            val sourceFps = (intOrNull(inFormat, MediaFormat.KEY_FRAME_RATE) ?: 30).coerceIn(1, 120)
            val fps = if (abs(request.speed - 1f) < 0.001f) {
                sourceFps
            } else {
                MediaEditGeometry.speedFrameRate(sourceFps, request.speed)
            }

            val outFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (outW.toLong() * outH * fps / 4).coerceIn(1_000_000L, 40_000_000L).toInt())
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder = enc
            enc.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val gl = CropRenderer(enc.createInputSurface(), outW, outH, quad.corners, request.colorMatrix)
            renderer = gl
            enc.start()

            // The crop maths works on the coded frame: no decoder-side rotation.
            if (inFormat.containsKey(MediaFormat.KEY_ROTATION)) inFormat.setInteger(MediaFormat.KEY_ROTATION, 0)
            val dec = MediaCodec.createDecoderByType(requireNotNull(inFormat.getString(MediaFormat.KEY_MIME)))
            decoder = dec
            dec.configure(inFormat, gl.decoderSurface, null, 0)
            dec.start()

            var audioFormat: MediaFormat? = null
            if (request.keepsAudio) {
                val ex = MediaExtractor()
                ex.setDataSource(context, request.source, null)
                val track = findTrack(ex, "audio/")
                if (track != null) {
                    ex.selectTrack(track)
                    audioFormat = ex.getTrackFormat(track)
                    audioExtractor = ex
                } else {
                    ex.release()
                }
            }

            val mux = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            mux.setOrientationHint(totalRotation)

            videoExtractor.seekTo(request.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            var videoOut = -1
            var audioOut = -1
            var lastActivity = SystemClock.uptimeMillis()
            var lastKeptUs: Long? = null
            val span = (request.endUs - request.startUs).coerceAtLeast(1L).toFloat()

            while (!encoderDone) {
                if (isCancelled()) throw CancellationException("Video export cancelled")
                check(SystemClock.uptimeMillis() - lastActivity < STALL_MS) { "Video export stalled" }

                if (!inputDone) {
                    val index = dec.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = requireNotNull(dec.getInputBuffer(index))
                        val size = videoExtractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            dec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(index, 0, size, videoExtractor.sampleTime, 0)
                            videoExtractor.advance()
                        }
                        lastActivity = SystemClock.uptimeMillis()
                    }
                }

                // Drain everything the encoder has ready into the muxer.
                while (true) {
                    val index = enc.dequeueOutputBuffer(info, 0)
                    if (index == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        check(!muxerStarted) { "Encoder format changed twice" }
                        videoOut = mux.addTrack(enc.outputFormat)
                        audioOut = audioFormat?.let { format ->
                            runCatching { mux.addTrack(format) }
                                .onFailure { Log.w(TAG, "Audio track not supported in MP4, dropped", it) }
                                .getOrDefault(-1)
                        } ?: -1
                        mux.start()
                        muxerStarted = true
                        continue
                    }
                    if (index < 0) continue
                    val buffer = requireNotNull(enc.getOutputBuffer(index))
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        check(muxerStarted) { "Encoded sample before the output format" }
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        mux.writeSampleData(videoOut, buffer, info)
                    }
                    enc.releaseOutputBuffer(index, false)
                    lastActivity = SystemClock.uptimeMillis()
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        encoderDone = true
                        break
                    }
                }

                if (!decoderDone) {
                    val index = dec.dequeueOutputBuffer(info, TIMEOUT_US)
                    if (index >= 0) {
                        val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        val pts = info.presentationTimeUs
                        val outUs = MediaEditGeometry.speedOutputUs(pts, request.startUs, request.speed)
                        val render = info.size > 0 && pts >= request.startUs && pts < request.endUs &&
                            (request.speed <= 1f || MediaEditGeometry.keepSpeedFrame(outUs, lastKeptUs))
                        dec.releaseOutputBuffer(index, render)
                        if (render) {
                            lastKeptUs = outUs
                            gl.awaitNewImage()
                            gl.drawFrame()
                            gl.setPresentationTime(outUs * 1000L)
                            gl.swapBuffers()
                            onProgress(((pts - request.startUs) / span).coerceIn(0f, 1f))
                        }
                        if (eos || pts >= request.endUs) {
                            enc.signalEndOfInputStream()
                            decoderDone = true
                            inputDone = true
                        }
                        lastActivity = SystemClock.uptimeMillis()
                    }
                }
            }
            check(muxerStarted) { "No video frames in the trimmed range" }

            // Audio: copy the compressed samples of the trimmed range.
            val ex = audioExtractor
            val format = audioFormat
            if (audioOut >= 0 && ex != null && format != null) {
                val capacity = (intOrNull(format, MediaFormat.KEY_MAX_INPUT_SIZE) ?: 0).coerceAtLeast(256 * 1024)
                val buffer = ByteBuffer.allocateDirect(capacity)
                ex.seekTo(request.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                while (true) {
                    if (isCancelled()) throw CancellationException("Video export cancelled")
                    buffer.clear()
                    val size = ex.readSampleData(buffer, 0)
                    if (size < 0) break
                    val time = ex.sampleTime
                    if (time >= request.endUs) break
                    if (time >= request.startUs) {
                        val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        info.set(0, size, time - request.startUs, flags)
                        mux.writeSampleData(audioOut, buffer, info)
                    }
                    ex.advance()
                }
            }
            onProgress(1f)
            ok = true
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { renderer?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }.onFailure { if (ok) throw it }
            }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor?.release() }
            if (!ok) output.delete()
        }
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int? =
        (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
        }

    private fun intOrNull(format: MediaFormat, key: String): Int? {
        if (!format.containsKey(key)) return null
        return runCatching { format.getInteger(key) }.getOrNull()
            ?: runCatching { format.getFloat(key).roundToInt() }.getOrNull()
    }

    /**
     * EGL context on the encoder's input surface plus an external-OES
     * texture the decoder renders into; draws the crop quad full-frame,
     * through the colour matrix.
     */
    private class CropRenderer(
        private val encoderSurface: Surface,
        private val width: Int,
        private val height: Int,
        corners: FloatArray,
        colorMatrix: FloatArray?,
    ) {
        private val display: EGLDisplay
        private val context: EGLContext
        private val surface: EGLSurface
        private val texture: Int
        private val program: Int
        private val surfaceTexture: SurfaceTexture
        val decoderSurface: Surface
        private val frameThread = HandlerThread("VideoExporterFrames").apply { start() }
        private val lock = java.lang.Object()
        private var frameAvailable = false
        private val texMatrix = FloatArray(16)
        private val positions: FloatBuffer
        private val texCoords: FloatBuffer
        private val colorMat: FloatArray
        private val colorOffset: FloatArray

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "No EGL display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) && count[0] > 0) {
                "No recordable EGL config"
            }
            val config = requireNotNull(configs[0])
            context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }
            surface = EGL14.eglCreateWindowSurface(display, config, encoderSurface, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed" }
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }

            program = buildProgram()
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            texture = ids[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            surfaceTexture = SurfaceTexture(texture)
            surfaceTexture.setOnFrameAvailableListener({
                synchronized(lock) {
                    frameAvailable = true
                    lock.notifyAll()
                }
            }, Handler(frameThread.looper))
            decoderSurface = Surface(surfaceTexture)

            // Full-frame quad; texture coordinates pick the (possibly turned)
            // crop quad. GL origin is bottom-left, the corners are top-down
            // in the order top-left, top-right, bottom-left, bottom-right.
            positions = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            texCoords = floatBuffer(floatArrayOf(
                corners[4], 1f - corners[5], // bottom-left
                corners[6], 1f - corners[7], // bottom-right
                corners[0], 1f - corners[1], // top-left
                corners[2], 1f - corners[3], // top-right
            ))
            val (mat, offset) = colorMatrix?.let { MediaColorGrade.toGl(it) }
                ?: (floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f) to FloatArray(4))
            colorMat = mat
            colorOffset = offset
        }

        fun awaitNewImage() {
            synchronized(lock) {
                val deadline = SystemClock.uptimeMillis() + 2_500
                while (!frameAvailable) {
                    val left = deadline - SystemClock.uptimeMillis()
                    check(left > 0) { "Decoder frame did not arrive" }
                    lock.wait(left)
                }
                frameAvailable = false
            }
            surfaceTexture.updateTexImage()
        }

        fun drawFrame() {
            surfaceTexture.getTransformMatrix(texMatrix)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
            val aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
            GLES20.glEnableVertexAttribArray(aPosition)
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 8, positions)
            GLES20.glEnableVertexAttribArray(aTexCoord)
            GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 8, texCoords)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, texMatrix, 0)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTexture"), 0)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uColor"), 1, false, colorMat, 0)
            GLES20.glUniform4fv(GLES20.glGetUniformLocation(program, "uColorOffset"), 1, colorOffset, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(aPosition)
            GLES20.glDisableVertexAttribArray(aTexCoord)
        }

        fun setPresentationTime(nanos: Long) {
            EGLExt.eglPresentationTimeANDROID(display, surface, nanos)
        }

        fun swapBuffers() {
            check(EGL14.eglSwapBuffers(display, surface)) { "eglSwapBuffers failed" }
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
            decoderSurface.release()
            surfaceTexture.release()
            encoderSurface.release()
            frameThread.quitSafely()
        }

        private fun floatBuffer(values: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(values)
                position(0)
            }

        private fun buildProgram(): Int {
            fun shader(type: Int, source: String): Int {
                val id = GLES20.glCreateShader(type)
                GLES20.glShaderSource(id, source)
                GLES20.glCompileShader(id)
                val status = IntArray(1)
                GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
                check(status[0] != 0) { "Shader compile failed: ${GLES20.glGetShaderInfoLog(id)}" }
                return id
            }
            val id = GLES20.glCreateProgram()
            GLES20.glAttachShader(id, shader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER))
            GLES20.glAttachShader(id, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER))
            GLES20.glLinkProgram(id)
            val status = IntArray(1)
            GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { "Program link failed: ${GLES20.glGetProgramInfoLog(id)}" }
            return id
        }

        companion object {
            private const val EGL_RECORDABLE_ANDROID = 0x3142

            private const val VERTEX_SHADER = """
                uniform mat4 uTexMatrix;
                attribute vec4 aPosition;
                attribute vec4 aTexCoord;
                varying vec2 vTexCoord;
                varying vec2 vFrameCoord;
                void main() {
                    gl_Position = aPosition;
                    vFrameCoord = aTexCoord.xy;
                    vTexCoord = (uTexMatrix * aTexCoord).xy;
                }
            """

            private const val FRAGMENT_SHADER = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                varying vec2 vTexCoord;
                varying vec2 vFrameCoord;
                uniform samplerExternalOES sTexture;
                uniform mat4 uColor;
                uniform vec4 uColorOffset;
                void main() {
                    // 拉直 corners outside the coded frame stay black.
                    if (vFrameCoord.x < 0.0 || vFrameCoord.x > 1.0 ||
                        vFrameCoord.y < 0.0 || vFrameCoord.y > 1.0) {
                        gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                    } else {
                        vec4 c = texture2D(sTexture, vTexCoord);
                        gl_FragColor = clamp(uColor * c + uColorOffset, 0.0, 1.0);
                    }
                }
            """
        }
    }
}
