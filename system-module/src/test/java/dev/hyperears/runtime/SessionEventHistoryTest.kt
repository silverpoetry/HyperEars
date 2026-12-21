package dev.hyperears.runtime

import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.integration.NoiseMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionEventHistoryTest {
    @Test
    fun retainsOnlyBoundedRecentEventsWithSourceTimesAndIndependentSnapshots() {
        var clock = 1000L
        val history = SessionEventHistory { clock++ }
        history.record(SessionEventKind.PROBE_STARTED, "x".repeat(200))
        val first = history.snapshot()
        repeat(70) { history.record(SessionEventKind.PROBE_FAILED) }
        val recent = history.snapshot()
        assertEquals(SessionEvent.MAX_EVENTS, recent.size)
        assertEquals(8L, recent.first().sequence)
        assertEquals(71L, recent.last().sequence)
        assertEquals(1070L, recent.last().occurredAtMillis)
        assertEquals(1, first.size)
        assertEquals(1000L, first.single().occurredAtMillis)
        assertEquals(SessionEvent.MAX_TEXT_LENGTH, first.single().subject?.length)
    }

    @Test
    fun refreshReportsAreDeduplicatedButAReportAfterControlRemainsEvidence() {
        val history = SessionEventHistory { 1000 }
        history.observeMode(NoiseMode.ANC)
        repeat(100) { history.observeMode(NoiseMode.ANC) }
        assertEquals(1, history.snapshot().size)
        history.record(SessionEventKind.MODE_REQUESTED, NoiseMode.ANC.name)
        history.record(SessionEventKind.MODE_SENT, NoiseMode.ANC.name)
        history.observeMode(NoiseMode.ANC)
        assertEquals(listOf(SessionEventKind.MODE_REPORTED, SessionEventKind.MODE_REQUESTED,
            SessionEventKind.MODE_SENT, SessionEventKind.MODE_REPORTED), history.snapshot().map { it.kind })
        history.record(SessionEventKind.PROBE_STARTED)
        history.observeMode(NoiseMode.ANC)
        assertEquals(SessionEventKind.MODE_REPORTED, history.snapshot().last().kind)
    }

    @Test
    fun responseTimeoutIsRecordedSeparatelyFromModeWrites() {
        val history = SessionEventHistory { 1000 }
        history.record(SessionEventKind.MODE_REQUESTED, NoiseMode.ANC.name)
        history.record(SessionEventKind.MODE_SENT, NoiseMode.ANC.name)
        history.record(SessionEventKind.RESPONSE_TIMEOUT)
        assertEquals(
            listOf(
                SessionEventKind.MODE_REQUESTED,
                SessionEventKind.MODE_SENT,
                SessionEventKind.RESPONSE_TIMEOUT,
            ),
            history.snapshot().map { it.kind },
        )
    }
}
