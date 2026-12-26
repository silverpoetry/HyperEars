package dev.hyperears.motion

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES30 as GL
import android.os.SystemClock
import android.view.Surface
import dev.hyperears.integration.HeadsetShape
import java.io.File
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Off-screen rendering. One EGL context per cache miss, independent of any UI thread or window. */
internal object ClipEncoder {
    const val FPS = 30
    const val FRAMES = 45

    fun encode(target: File, request: ClipRequest, slot: ClipSlot, edge: Int) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, edge, edge).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 224_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            try {
                codec.start()
                writeFrames(codec, surface, target, request, slot, edge)
            } finally {
                surface.release()
            }
        } finally {
            codec.release()
        }
    }

    private fun writeFrames(codec: MediaCodec, surface: Surface, target: File, request: ClipRequest, slot: ClipSlot, edge: Int) {
        val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var samples = 0
        fun drain(end: Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (true) {
                check(SystemClock.elapsedRealtime() < deadline) { "AVC encoder stalled" }
                when (val out = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    else -> if (out >= 0) {
                        try {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                // Generated frames have a fixed cadence and no B-frames. Normalize the
                                // encoder's time origin before publishing the MP4 to the native host.
                                check(track >= 0 && samples < FRAMES)
                                info.presentationTimeUs = samples * 1_000_000L / FPS
                                muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(out)), info)
                                samples++
                            }
                        } finally {
                            codec.releaseOutputBuffer(out, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
        try {
            withEgl(surface) { swap ->
                val rgb = request.rgb
                val band = request.hasBand
                val program = program(request.shape)
                GL.glUseProgram(program)
                GL.glViewport(0, 0, edge, edge)
                GL.glUniform1f(GL.glGetUniformLocation(program, "edge"), edge.toFloat())
                GL.glUniform3f(GL.glGetUniformLocation(program, "finish"),
                    (rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f)
                GL.glUniform1f(GL.glGetUniformLocation(program, "ear"), slot.side)
                val pose = GL.glGetUniformLocation(program, "pose")
                for (frame in 0 until FRAMES) {
                    drain(false)
                    val s = frame.toFloat() / (FRAMES - 1)
                    val settling = exp(-5.4f * s)
                    val yaw = (if (band) .42f else .14f) + (if (band) .84f else 1.14f) * settling * (cos(5.8f * s) + .93f * sin(5.8f * s))
                    val roll = .087f - .46f * settling * (cos(6.6f * s) + .82f * sin(6.6f * s))
                    val pitch = .13f * cos(6.2f * s) * settling + .045f
                    GL.glUniform3f(pose, yaw, if (band) roll * .36f else roll, pitch)
                    GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3)
                    check(GL.glGetError() == GL.GL_NO_ERROR)
                    swap(frame * 1_000_000_000L / FPS)
                }
                codec.signalEndOfInputStream()
                drain(true)
                check(samples == FRAMES)
                GL.glDeleteProgram(program)
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }

    private fun program(shape: HeadsetShape): Int {
        val program = GL.glCreateProgram()
        fun attach(type: Int, source: String) {
            val shader = GL.glCreateShader(type)
            GL.glShaderSource(shader, source)
            GL.glCompileShader(shader)
            val ok = IntArray(1)
            GL.glGetShaderiv(shader, GL.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GL.glGetShaderInfoLog(shader) }
            GL.glAttachShader(program, shader)
            GL.glDeleteShader(shader)
        }
        attach(GL.GL_VERTEX_SHADER, ClipScene.vertex)
        attach(GL.GL_FRAGMENT_SHADER, ClipScene.fragment(shape))
        GL.glLinkProgram(program)
        val ok = IntArray(1)
        GL.glGetProgramiv(program, GL.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GL.glGetProgramInfoLog(program) }
        return program
    }

    private fun withEgl(surface: Surface, draw: ((Long) -> Unit) -> Unit) {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(EGL14.eglInitialize(display, null, 0, null, 0))
        var context = EGL14.EGL_NO_CONTEXT
        var window = EGL14.EGL_NO_SURFACE
        try {
            val attr = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE)
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attr, 0, configs, 0, 1, count, 0) && count[0] == 1)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT)
            window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(window != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, window, window, context))
            draw { pts ->
                check(EGLExt.eglPresentationTimeANDROID(display, window, pts))
                check(EGL14.eglSwapBuffers(display, window))
            }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
            EGL14.eglReleaseThread()
        }
    }
}
