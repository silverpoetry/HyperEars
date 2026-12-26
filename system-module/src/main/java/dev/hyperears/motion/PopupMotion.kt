package dev.hyperears.motion

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.core.graphics.createBitmap
import dev.hyperears.hook.ModuleLog
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Stream transparent frames into one popup. The render thread owns EGL. Only the main thread
 * writes to the displayed bitmap, and only after the previous GL read has completed.
 */
internal class PopupMotion(
    private val model: HeadsetModel,
    private val artwork: Bitmap,
    private val invalidate: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val requests = ArrayBlockingQueue<Float>(1)
    private var latest = 0f
    private var busy = false
    @Volatile private var closed = false
    var image: Bitmap? = null
        private set

    @MainThread
    fun start(progress: Float) {
        requestFrame(progress)
        Thread(::render, "HyperEars-popup").start()
    }

    /** Coalesce late frames. The window shows the original bitmap once the turn ends. */
    @MainThread
    fun requestFrame(progress: Float) {
        if (closed) return
        latest = progress
        if (!busy) {
            busy = true
            requests.offer(progress)
        }
    }

    private fun render() {
        try {
            val pixels = ByteBuffer.allocateDirect(EDGE * EDGE * 4)
            HeadsetRenderer.render(model, EDGE, artwork = artwork) {
                while (!closed) {
                    val progress = requests.poll(10, TimeUnit.SECONDS) ?: break
                    if (closed) break
                    read(progress, pixels)
                    main.post { publish(progress, pixels) }
                    if (progress >= 1f) break
                }
            }
        } catch (error: Exception) {
            ModuleLog.warn("NativeWindow", "Popup renderer unavailable", error)
            main.post {
                release()
                invalidate()
            }
        }
    }

    @MainThread
    private fun publish(progress: Float, pixels: ByteBuffer) {
        if (closed) return
        val frame = image ?: createBitmap(EDGE, EDGE).also { image = it }
        frame.copyPixelsFromBuffer(pixels)
        invalidate()
        busy = false
        if (latest != progress) requestFrame(latest)
    }

    @MainThread
    fun release() {
        closed = true
        requests.offer(1f)
        image = null
    }

    private companion object {
        const val EDGE = 384
    }
}
