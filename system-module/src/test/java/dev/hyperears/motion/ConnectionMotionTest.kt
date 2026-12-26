package dev.hyperears.motion

import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionMotionTest {
    @Test
    fun popupStillTurnsAfterTheNativeFadeAndHoldsTheFinalPose() {
        fun at(ms: Int) = ConnectionMotion.popupProgress(ms.toFloat() / ConnectionMotion.WINDOW_MS)

        assertEquals(0f, at(350), 0f)
        for (shape in HeadsetShape.entries) {
            val visible = ConnectionMotion.pose(at(800), shape)
            val end = ConnectionMotion.pose(at(ConnectionMotion.WINDOW_MS.toInt()), shape)
            assertTrue(visible.yaw > PI / 2)
            assertTrue(visible.scale < end.scale)
            val target = if (shape == HeadsetShape.OVER_EAR) .542f else 0f
            assertEquals(target, end.yaw, .001f)
            assertEquals(1f, end.scale, .001f)
            assertEquals(end, ConnectionMotion.pose(at(2_000), shape))
        }
    }

    @Test
    fun islandAndPopupShowTheSameTurnInEveryStyle() {
        for (shape in HeadsetShape.entries) {
            val appearance = HeadsetAppearance(shape.artwork, HeadsetFinish.Preset.GRAPHITE)
            val request = requireNotNull(ClipRequest.from(appearance, true))
            val band = shape == HeadsetShape.OVER_EAR || shape == HeadsetShape.NECKBAND
            assertEquals(if (band) 61 else 45, request.frameCount)
            assertEquals(if (band) 60 else 30, request.fps)
            val frames = List(request.frameCount) { i ->
                ConnectionMotion.pose(i.toFloat() / (request.frameCount - 1), request.model.shape)
            }
            assertTrue(frames.zipWithNext().all { (a, b) -> a.yaw - b.yaw in 0f..0.12f })
            assertTrue(frames.minOf { abs(cos(it.yaw)) } < .08f)
            assertTrue(frames.first().yaw - frames.last().yaw > 2f)
            assertTrue(frames.last().yaw < .6f)
        }
    }
}
