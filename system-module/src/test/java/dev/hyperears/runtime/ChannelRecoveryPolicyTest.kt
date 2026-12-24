package dev.hyperears.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelRecoveryPolicyTest {
    @Test
    fun rapidDisconnectsExhaustTheCycleAndStablePlaybackResetsIt() {
        val first = ConnectionRecovery()
        assertEquals(2_000L, first.nextDelay(0))
        assertEquals(10_000L, first.nextDelay(29_999))
        assertEquals(60_000L, first.nextDelay(1))
        assertNull(first.nextDelay(1))
        assertEquals(2_000L, first.nextDelay(30_000))
        assertEquals(2_000L, ConnectionRecovery().nextDelay(0))
    }

    @Test
    fun recoveryIsFinite() {
        assertEquals(2_000L, ChannelRecoveryPolicy.delayBeforeRetry(0))
        assertEquals(10_000L, ChannelRecoveryPolicy.delayBeforeRetry(1))
        assertEquals(60_000L, ChannelRecoveryPolicy.delayBeforeRetry(2))
        assertNull(ChannelRecoveryPolicy.delayBeforeRetry(3))
        assertNull(ChannelRecoveryPolicy.delayBeforeRetry(100))
    }
}
