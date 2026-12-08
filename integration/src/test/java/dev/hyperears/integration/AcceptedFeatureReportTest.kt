package dev.hyperears.integration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcceptedFeatureReportTest {
    @Test
    fun unchangedProtocolReportStillConfirmsAnOptimisticallyPublishedMode() {
        val adapter = ReportingAdapter()
        adapter.adoptRuntimeState(AdapterRuntimeState(features = DeviceFeatureSnapshot(listOf(NoiseModeFeatureState(NoiseMode.ANC)))))
        val result = adapter.receive(byteArrayOf())
        assertFalse(result.stateChanged)
        assertEquals(listOf(NoiseModeFeatureState(NoiseMode.ANC)), result.acceptedFeatureReports)
    }

    @Test
    fun heldReportsNeverAppearAsAcceptedEvidence() {
        val adapter = ReportingAdapter(hold = true)
        val result = adapter.receive(byteArrayOf())
        assertFalse(result.stateChanged)
        assertTrue(result.acceptedFeatureReports.isEmpty())
        assertTrue(adapter.runtimeState().features.values.isEmpty())
    }

    private class ReportingAdapter(private val hold: Boolean = false) : EarbudAdapter() {
        override val id = "report-test"
        override val displayName = "Report test"
        override fun matches(identity: EarbudIdentity) = false
        override fun onFeatureReported(state: DeviceFeatureState, scope: AdapterEventScope) =
            if (hold) FeatureReportDecision.HOLD else FeatureReportDecision.ACCEPT

        override fun createProtocolSession(): ProtocolSession = object : ProtocolSession {
            override fun initialReadCommands(): List<ByteArray> = emptyList()
            override fun encode(request: ControlRequest): List<ByteArray> = emptyList()
            override fun readback(request: ControlRequest): List<ByteArray> = emptyList()
            override fun offer(bytes: ByteArray): List<ProtocolEvent> = listOf(ProtocolEvent.FeatureStateChanged(NoiseModeFeatureState(NoiseMode.ANC)))
            override fun reset() = Unit
        }
    }
}
