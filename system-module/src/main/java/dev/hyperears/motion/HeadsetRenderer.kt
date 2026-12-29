package dev.hyperears.motion

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES30 as GL
import android.opengl.GLUtils
import android.view.Surface
import dev.hyperears.artwork.HeadsetPalette
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import java.nio.ByteBuffer

internal data class HeadsetModel(val shape: HeadsetShape, val finish: HeadsetFinish) {
    val hasBand get() = shape == HeadsetShape.OVER_EAR || shape == HeadsetShape.NECKBAND

    companion object {
        fun from(appearance: HeadsetAppearance): HeadsetModel? {
            val shape = HeadsetShape.fromArtwork(appearance.artwork.headset) ?: return null
            return HeadsetModel(shape, appearance.finish)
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
        artwork: Bitmap? = null,
        draw: Frames.() -> Unit,
    ) {
        withEgl(surface, edge) { swap ->
            val program = program(model.shape, surface == null)
            val textures = IntArray(if (surface == null) 2 else 1)
            GL.glGenTextures(textures.size, textures, 0)
            try {
                GL.glUseProgram(program)
                GL.glViewport(0, 0, edge, edge)
                GL.glUniform1f(GL.glGetUniformLocation(program, "edge"), edge.toFloat())
                GL.glUniform1f(GL.glGetUniformLocation(program, "ear"), slot.side)
                bindTexture(program, "palette", textures[0], 0)
                val ramp = ByteBuffer.allocateDirect(256 * 4)
                for (color in HeadsetPalette.colors(model.finish)) {
                    ramp.put((color shr 16).toByte()).put((color shr 8).toByte()).put(color.toByte()).put(0xff.toByte())
                }
                ramp.rewind()
                GL.glTexImage2D(GL.GL_TEXTURE_2D, 0, GL.GL_RGBA, 256, 1, 0, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, ramp)
                if (surface == null) {
                    bindTexture(program, "artwork", textures[1], 1)
                    GLUtils.texImage2D(GL.GL_TEXTURE_2D, 0, requireNotNull(artwork), 0)
                    val rest = ConnectionMotion.pose(1f, model.shape)
                    GL.glUniform3f(GL.glGetUniformLocation(program, "rest"), rest.yaw, rest.roll, rest.pitch)
                }
                Frames(program, model.shape, edge, swap).draw()
            } finally {
                GL.glDeleteTextures(textures.size, textures, 0)
                GL.glDeleteProgram(program)
            }
        }
    }

    private fun bindTexture(program: Int, name: String, texture: Int, unit: Int) {
        GL.glActiveTexture(GL.GL_TEXTURE0 + unit)
        GL.glBindTexture(GL.GL_TEXTURE_2D, texture)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
        GL.glUniform1i(GL.glGetUniformLocation(program, name), unit)
    }

    class Frames internal constructor(
        program: Int,
        private val shape: HeadsetShape,
        private val edge: Int,
        private val swap: (Long) -> Unit,
    ) {
        private val angles = GL.glGetUniformLocation(program, "pose")
        private val zoom = GL.glGetUniformLocation(program, "zoom")

        private fun drawPose(progress: Float) {
            val view = ConnectionMotion.pose(progress, shape)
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
