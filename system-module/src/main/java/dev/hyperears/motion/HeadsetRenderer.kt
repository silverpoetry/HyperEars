package dev.hyperears.motion

import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES30 as GL
import android.view.Surface
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import java.nio.ByteBuffer

internal data class HeadsetModel(val shape: HeadsetShape, val rgb: Int) {
    val hasBand get() = shape == HeadsetShape.OVER_EAR || shape == HeadsetShape.NECKBAND

    companion object {
        fun from(appearance: HeadsetAppearance): HeadsetModel? {
            val shape = HeadsetShape.fromArtwork(appearance.artwork.headset) ?: return null
            return HeadsetModel(shape, appearance.finish.swatch and 0xffffff)
        }
    }
}

/** A short-lived EGL session. The caller owns the worker thread and the optional codec surface. */
internal object HeadsetRenderer {
    fun render(
        model: HeadsetModel,
        edge: Int,
        slot: ClipSlot = ClipSlot.PAIR,
        surface: Surface? = null,
        draw: Frames.() -> Unit,
    ) {
        withEgl(surface, edge) { swap ->
            val program = program(model.shape, surface == null)
            try {
                GL.glUseProgram(program)
                GL.glViewport(0, 0, edge, edge)
                GL.glUniform1f(GL.glGetUniformLocation(program, "edge"), edge.toFloat())
                GL.glUniform1f(GL.glGetUniformLocation(program, "ear"), slot.side)
                val rgb = model.rgb
                GL.glUniform3f(GL.glGetUniformLocation(program, "finish"),
                    (rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f)
                Frames(program, model.hasBand, edge, swap).draw()
            } finally {
                GL.glDeleteProgram(program)
            }
        }
    }

    class Frames internal constructor(
        program: Int,
        private val band: Boolean,
        private val edge: Int,
        private val swap: (Long) -> Unit,
    ) {
        private val angles = GL.glGetUniformLocation(program, "pose")
        private val zoom = GL.glGetUniformLocation(program, "zoom")

        private fun drawPose(progress: Float) {
            val view = ConnectionMotion.pose(progress, band)
            GL.glUniform3f(angles, view.yaw, view.roll, view.pitch)
            GL.glUniform1f(zoom, view.scale)
            GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3)
            check(GL.glGetError() == GL.GL_NO_ERROR)
        }

        fun encode(progress: Float, timeNs: Long) {
            drawPose(progress)
            swap(timeNs)
        }

        fun read(progress: Float, pixels: ByteBuffer) {
            drawPose(progress)
            pixels.rewind()
            GL.glReadPixels(0, 0, edge, edge, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, pixels)
            check(GL.glGetError() == GL.GL_NO_ERROR)
        }
    }

    private fun program(shape: HeadsetShape, transparent: Boolean): Int {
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
        attach(GL.GL_FRAGMENT_SHADER, ClipScene.fragment(shape, transparent))
        GL.glLinkProgram(program)
        val ok = IntArray(1)
        GL.glGetProgramiv(program, GL.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GL.glGetProgramInfoLog(program) }
        return program
    }

    private fun withEgl(surface: Surface?, edge: Int, draw: ((Long) -> Unit) -> Unit) {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(EGL14.eglInitialize(display, null, 0, null, 0))
        var context = EGL14.EGL_NO_CONTEXT
        var window = EGL14.EGL_NO_SURFACE
        try {
            val target = if (surface == null) {
                intArrayOf(EGL14.EGL_PBUFFER_BIT, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE)
            } else {
                intArrayOf(EGL14.EGL_WINDOW_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE)
            }
            val attr = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_SURFACE_TYPE,
            ) + target
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attr, 0, configs, 0, 1, count, 0) && count[0] == 1)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT)
            window = if (surface == null) {
                val size = intArrayOf(EGL14.EGL_WIDTH, edge, EGL14.EGL_HEIGHT, edge, EGL14.EGL_NONE)
                EGL14.eglCreatePbufferSurface(display, configs[0], size, 0)
            } else {
                EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            }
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
