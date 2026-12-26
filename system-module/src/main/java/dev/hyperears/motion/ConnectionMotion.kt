package dev.hyperears.motion

import kotlin.math.PI
import kotlin.math.sin

/** Progress is measured from the first draw or the first video frame, including the host reveal. */
internal object ConnectionMotion {
    const val WINDOW_MS = 1_800L
    private const val TURN = (2 * PI).toFloat()

    data class Camera(val yaw: Float, val roll: Float, val pitch: Float)
    data class Window(val scale: Float, val offset: Float, val light: Float)

    fun clip(progress: Float, band: Boolean): Camera {
        val turn = ease(progress, .12f, .96f)
        val arc = sin(PI.toFloat() * turn)
        return Camera(
            yaw = (if (band) .42f else .14f) + TURN * (1f - turn),
            roll = if (band) .03f else .087f - .24f * arc,
            pitch = .045f + .19f * arc,
        )
    }

    fun window(progress: Float): Window {
        val rise = ease(progress, .21f, .71f)
        val settle = ease(progress, .71f, 1f)
        return Window(
            scale = .68f + .32f * rise,
            offset = .145f * (1f - rise) - .035f * (rise - settle),
            light = ease(progress, .36f, 1f),
        )
    }

    private fun ease(progress: Float, start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
