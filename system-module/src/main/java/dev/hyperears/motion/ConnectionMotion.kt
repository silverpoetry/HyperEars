package dev.hyperears.motion

/** The popup clock includes the native fade. Island media starts when SystemUI expands the pill. */
internal object ConnectionMotion {
    const val WINDOW_MS = 1_800L

    data class Pose(
        val yaw: Float,
        val roll: Float,
        val pitch: Float,
        val scale: Float,
    )

    fun pose(progress: Float, band: Boolean): Pose {
        val turn = ease(progress, .02f, .97f)
        val open = ease(progress, .14f, .90f)
        // The cups start nearly overlapping, then separate as the band turns towards the viewer.
        return if (band) {
            Pose(2.40f - 2.26f * turn, .025f * (1f - turn), .08f + .18f * (1f - turn), .74f + .26f * open)
        } else {
            Pose(3.21f - 3.04f * turn, -.14f + .22f * open, .24f - .19f * open, .83f + .17f * open)
        }
    }

    fun popupProgress(progress: Float): Float = ((progress - .20f) / .80f).coerceIn(0f, 1f)

    private fun ease(progress: Float, start: Float, end: Float): Float {
        val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
