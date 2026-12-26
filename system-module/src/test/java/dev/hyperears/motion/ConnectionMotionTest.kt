package dev.hyperears.motion

import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionMotionTest {
    @Test
    fun windowMovesAfterTheNativeFadeAndSettlesAtTheOriginalBounds() {
        fun at(ms: Int) = ConnectionMotion.window(ms.toFloat() / ConnectionMotion.WINDOW_MS)

        val initial = at(0)
        assertEquals(initial, at(350))
        val visible = at(800)
        val peak = at(1_280)
        val end = at(ConnectionMotion.WINDOW_MS.toInt())
        assertTrue(initial.scale < visible.scale && visible.scale < peak.scale)
        assertTrue(initial.offset > visible.offset && visible.offset > peak.offset)
        assertTrue(peak.offset < 0f)
        assertTrue(visible.light < peak.light && peak.light < end.light)
        assertEquals(ConnectionMotion.Window(1f, 0f, 1f), end)
    }

    @Test
    fun islandCompletesOneContinuousTurnAfterExpansionForEachLayout() {
        for (band in listOf(false, true)) {
            val frames = List(ClipEncoder.FRAMES) { i ->
                ConnectionMotion.clip(i.toFloat() / (ClipEncoder.FRAMES - 1), band)
            }
            val first = frames.first()
            val last = frames.last()
            assertEquals(first, frames[4])
            assertEquals((2 * PI).toFloat(), first.yaw - last.yaw, .001f)
            assertEquals(first.roll, last.roll, .001f)
            assertEquals(first.pitch, last.pitch, .001f)
            assertTrue(frames.zipWithNext().all { (a, b) -> a.yaw - b.yaw in 0f..0.30f })
            // Both the front and edge of the cups must be visible after the island has opened.
            val sweep = frames.drop(12).map { abs(kotlin.math.cos(it.yaw)) }
            assertTrue(sweep.min() < .15f && sweep.max() > .98f)
        }
    }
}
