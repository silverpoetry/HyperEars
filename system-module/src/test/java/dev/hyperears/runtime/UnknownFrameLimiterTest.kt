package dev.hyperears.runtime

import org.junit.Assert.*
import org.junit.Test

class UnknownFrameLimiterTest {
    @Test
    fun firstFrameAndExactFiveMinuteBoundaryAreVisible() {
        val history = UnknownFrameLimiter()
        assertTrue(history.accept(1, 2, 1, 0))
        assertFalse(history.accept(1, 2, 300_000, 0))
        assertTrue(history.accept(1, 2, 300_001, 0))
    }

    @Test
    fun vendorCommandDeviceAndLoggingSessionAreIndependent() {
        val history = UnknownFrameLimiter()
        assertTrue(history.accept(1, 2, 1, 0))
        assertTrue(history.accept(2, 2, 1, 0))
        assertTrue(history.accept(1, 3, 1, 0))
        assertTrue(UnknownFrameLimiter().accept(1, 2, 1, 0))
        assertTrue(history.accept(1, 2, 2, 1))
        assertFalse(history.accept(1, 2, 3, 1))
    }
}
