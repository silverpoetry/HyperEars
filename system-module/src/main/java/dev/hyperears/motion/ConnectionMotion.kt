package dev.hyperears.motion

import dev.hyperears.integration.HeadsetShape

/** The popup clock includes the native fade. Island media starts when SystemUI expands the pill. */
internal object ConnectionMotion {
    const val WINDOW_MS = 1_800L

    data class Pose(
        val yaw: Float,
        val roll: Float,
        val pitch: Float,
        val scale: Float,
    )

    fun pose(progress: Float, shape: HeadsetShape): Pose {
        val turn = ease(progress, .02f, .97f)
        val open = ease(progress, .14f, .90f)
        // The resting view is registered to the corresponding neutral artwork.
        return when (shape) {
            HeadsetShape.OVER_EAR -> Pose(
                2.67f - 2.128f * turn, -.042f * turn, .049f + .18f * (1f - turn), .74f + .26f * open,
            )
            HeadsetShape.NECKBAND -> Pose(2.40f * (1f - turn), 0f, .22f * (1f - turn), .74f + .26f * open)
            else -> Pose(3.04f * (1f - turn), -.14f * (1f - open), .20f * (1f - open), accessoryScale(progress))
        }
    }

    fun accessoryScale(progress: Float): Float = .83f + .17f * ease(progress, .14f, .90f)

    fun popupProgress(progress: Float): Float = ((progress - .20f) / .80f).coerceIn(0f, 1f)

    private fun ease(progress: Float, start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
