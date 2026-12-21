package dev.hyperears.integration

import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import org.junit.Assert.*
import org.junit.Test

/** Device-free, single-owner transport. Time is injected; no sleep, service or Bluetooth stack. */
private class SimulatedLink {
    var adapter = EndlessSummerAdapter()
        private set
    var generation = 0
        private set
    private var deadline: Long? = null

    fun start(now: Long): List<ByteArray> {
        disconnect()
        adapter = EndlessSummerAdapter()
        return adapter.beginHandshake().commands.also { arm(now) }
    }

    fun receive(source: Int, bytes: ByteArray, now: Long): AdapterIoResult {
        tick(now)
        if (source != generation) return AdapterIoResult()
        val result = adapter.receive(bytes)
        if (result.handshake == HandshakeResult.Rejected) {
            disconnect()
        } else if (!(adapter.protocolSession as EndlessSummerSession).awaitingReply) {
            deadline = null
        } else if (result.commands.isNotEmpty()) {
            arm(now)
        }
        return result
    }

    fun send(mode: NoiseMode, now: Long): AdapterControlResult {
        tick(now)
        return adapter.executeControl(StandardControlRequest.SetNoiseMode(mode)).also {
            if (it.accepted) arm(now)
        }
    }

    private fun arm(now: Long) {
        deadline = now + 3000 // Simulated timeout boundary only; not a product setting.
    }

    fun tick(now: Long) {
        if (deadline?.let { now >= it } == true) disconnect()
    }

    fun disconnect() {
        generation++
        deadline = null
        adapter.resetProtocolSession()
    }
}

class EndlessSummerAdapterTest {
    private fun hex(input: String) = input.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private val hello = hex("ff 04 00 04 00 0a 83 00 00 04 03 01")
    private val features = hex("ff 04 00 17 00 1d 01 01 00 00 02 01 01 05 01 0d 01 0e 01 0f 01 10 01 13 01 14 01 16 01 20 01")
    private val battery = hex("ff 04 00 06 00 1d 1b 01 01 64 02 64 03 49")
    private val current = hex("ff 04 00 01 00 1d 41 03 01")
    private val off = current.copyOf().apply { this[8] = 0 }
    private val oldNotice = hex("ff 04 00 01 00 1d 40 81 01")
    private val error = hex("ff 04 00 01 00 1d 41 84 06")
    private val ack = hex("ff 04 00 01 00 1d 41 04 02")
    private val change = StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY)

    private fun connected() = EndlessSummerAdapter().apply {
        beginHandshake()
        receive(hello)
        receive(features)
        receive(current + battery)
    }

    @Test fun exactCandidateRequiresSppEvenWhenForced() {
        val adapter = EndlessSummerAdapter()
        val target = EarbudIdentity("ENDLESS SUMMER", true, serviceUuids = setOf("00001101-0000-1000-8000-00805F9B34FB"))
        assertTrue(adapter.matches(target))
        assertTrue(adapter.matches(target.copy(deviceName = " endless summer ")))
        assertFalse(adapter.matches(target.copy(nativeSystemEarbud = true)))
        assertFalse(adapter.matches(target.copy(standardHeadset = false)))
        assertFalse(adapter.matches(target.copy(serviceUuids = emptySet())))
        for (name in listOf(null, "ENDLESS SUMMER 2", "ENDLESS", "Other", "ENDLESS-SUMMER")) {
            assertFalse(adapter.matches(target.copy(deviceName = name)))
        }
        assertTrue(adapter.integrationEnabled)
        assertEquals("moondrop-endless-summer-spp", adapter.transports.single().id)
        assertFalse(EarbudAdapterRegistry.probeGroups.any { group -> group.adapters.any { it.id == adapter.id } })
        assertEquals(adapter.id, EarbudAdapterRegistry.forIntegration(target)?.id)
        assertNull(EarbudAdapterRegistry.forIntegration(target.copy(deviceName = "Other"), forcedAdapterId = adapter.id))
        assertNull(EarbudAdapterRegistry.forIntegration(target.copy(serviceUuids = emptySet()), forcedAdapterId = adapter.id))
        assertNotEquals(adapter.id, EarbudAdapterRegistry.resolve(target, setOf(adapter.id))?.id)
        assertNull(adapter.miLinkCardPresentationId)
        val ready = connected()
        assertEquals(EndlessSummerAdapter.PRESENTATION_ID, ready.miLinkCardPresentationId)
        assertNull(ready.protocolSession.replyDeadlineMs)
        assertTrue(ready.executeControl(change).accepted)
        assertEquals(3000L, ready.protocolSession.replyDeadlineMs)
        ready.receive(ack)
        assertEquals(3000L, ready.protocolSession.replyDeadlineMs)
        ready.receive(current)
        assertNull(ready.protocolSession.replyDeadlineMs)
        ready.resetProtocolSession()
        assertNull(ready.miLinkCardPresentationId)
        assertEquals(listOf(ControlAppCatalog.moondrop), adapter.controlApps)
    }

    @Test fun noCapabilitiesUntilSeparateEvidence() {
        val a = EndlessSummerAdapter()
        assertTrue(a.receive(hello + features + current).commands.isEmpty())
        assertFalse(a.executeControl(change).accepted)
        assertArrayEquals(Wire.hello(), a.beginHandshake().commands.single())
        assertArrayEquals(Wire.features(), a.receive(hello + features + current).commands.single())
        assertFalse(a.snapshot().capabilities.noiseControl)
        val result = a.receive(features + current)
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(listOf(Wire.readNoise(), Wire.readBattery()).map { it.toList() }, result.commands.map { it.toList() })
        assertFalse(a.executeControl(change).accepted)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, a.snapshot().batterySource)
        a.receive(current)
        assertTrue(a.snapshot().capabilities.noiseControl)
        assertTrue(a.snapshot().capabilities.windNoiseControl)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, a.snapshot().batterySource)
        a.receive(battery)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, a.snapshot().batterySource)
        assertEquals(73, a.runtimeState().battery.case.percent)
    }

    @Test fun badHelloAndUnrelatedFeaturesFailClosed() {
        val a = EndlessSummerAdapter()
        a.beginHandshake()
        assertEquals(HandshakeResult.Rejected, a.receive(hello.apply { this[11] = 0 }).handshake)
        assertTrue(a.receive(features + current + battery).acceptedFeatureReports.isEmpty())
        a.resetProtocolSession()
        a.beginHandshake()
        a.receive(hello.apply { this[11] = 1 })
        assertEquals(HandshakeResult.Rejected, a.receive(hex("ff 04 00 03 00 1d 01 01 00 00 02")).handshake)
        assertTrue(a.queryState(NoiseModeFeatureState.FEATURE_ID).isEmpty())
    }

    @Test fun batteryOnlyEvidenceDoesNotEnableAnc() {
        val a = EndlessSummerAdapter()
        a.beginHandshake()
        a.receive(hello)
        val command = a.receive(hex("ff 04 00 05 00 1d 01 01 00 00 02 0d 01")).commands.single()
        assertArrayEquals(Wire.readBattery(), command)
        a.receive(battery + current + oldNotice)
        assertFalse(a.executeControl(change).accepted)
        assertEquals(100, a.runtimeState().battery.left.percent)
        assertNull(a.runtimeState().noiseMode)
    }

    @Test fun errorsAndOldNotificationsProduceOnlyOneReadAndNoRetry() {
        val a = connected()
        val write = a.executeControl(change)
        assertTrue(write.accepted)
        assertFalse(write.stateChanged)
        assertArrayEquals(Wire.select(Wire.Mode.TRANSPARENCY), write.commands.single())
        assertFalse(a.executeControl(change).accepted)
        val failure = a.receive(error + oldNotice + off)
        assertArrayEquals(Wire.readNoise(), failure.commands.single())
        assertEquals(6, (a.protocolSession as EndlessSummerSession).lastError)
        assertTrue(a.receive(oldNotice + error + ack).commands.isEmpty())
        assertFalse(a.executeControl(change).accepted)
        assertEquals(NoiseMode.ANC, a.runtimeState().noiseMode)
        assertTrue(a.receive(current).commands.isEmpty())
        assertEquals(NoiseMode.ANC, a.runtimeState().noiseMode)
    }

    @Test fun onlyMatchingAckSchedulesReadback() {
        val a = connected()
        a.executeControl(change)
        assertTrue(a.receive(ack.copyOf().apply { this[8] = 0 }).commands.isEmpty())
        assertArrayEquals(Wire.readNoise(), a.receive(ack).commands.single())
        assertEquals(NoiseMode.ANC, a.runtimeState().noiseMode)
        a.receive(current.apply { this[8] = 2 }) // Synthetic independent read of transparency.
        assertEquals(NoiseMode.TRANSPARENCY, a.runtimeState().noiseMode)
        assertArrayEquals(Wire.readNoise(), a.receive(oldNotice + oldNotice).commands.single())
        assertEquals(NoiseMode.TRANSPARENCY, a.runtimeState().noiseMode)
        a.receive(off)
        assertEquals(NoiseMode.OFF, a.runtimeState().noiseMode)
    }

    @Test fun unknownTierPreventsWritesAndRejectsSession() {
        val a = connected()
        a.queryState(NoiseModeFeatureState.FEATURE_ID)
        assertEquals(HandshakeResult.Rejected, a.receive(current.apply { this[8] = 5 }).handshake)
        assertFalse(a.executeControl(change).accepted)
        assertTrue(a.queryState(NoiseModeFeatureState.FEATURE_ID).isEmpty())
    }

    @Test fun timeoutRevokesCapabilitiesAndLateCallbacksCannotCrossSessions() {
        val link = SimulatedLink()
        link.start(0)
        val old = link.generation
        link.receive(old, hello, 100)
        link.receive(old, features, 200)
        link.receive(old, current + battery, 300)
        assertTrue(link.send(NoiseMode.OFF, 400).accepted)
        link.tick(3399)
        assertTrue(link.adapter.snapshot().capabilities.noiseControl)
        link.tick(3400)
        assertFalse(link.adapter.snapshot().capabilities.noiseControl)
        assertNull(link.adapter.runtimeState().noiseMode)
        assertNull(link.adapter.runtimeState().battery.case.percent)
        assertFalse(link.send(NoiseMode.ANC, 3500).accepted)
        link.start(4000)
        val fresh = link.generation
        link.receive(fresh, hello, 4100)
        link.receive(fresh, features, 4200)
        link.receive(old, current + battery, 4210)
        assertNull(link.adapter.runtimeState().noiseMode)
        link.receive(fresh, off + battery, 4300)
        assertEquals(NoiseMode.OFF, link.adapter.runtimeState().noiseMode)
        link.disconnect()
        assertFalse(link.adapter.snapshot().capabilities.noiseControl)
    }

    @Test fun handshakeTimeoutAndFragmentDiscard() {
        val link = SimulatedLink()
        link.start(0)
        val old = link.generation
        link.receive(old, hello.copyOf(10), 50)
        link.tick(3000)
        link.start(3010)
        assertTrue(link.receive(old, hello, 3020).commands.isEmpty())
        assertTrue(link.receive(link.generation, hello.takeLast(2).toByteArray(), 3030).commands.isEmpty())
        assertArrayEquals(Wire.features(), link.receive(link.generation, hello, 3040).commands.single())
    }

    @Test fun unknownReadbackRetiresLinkInsteadOfShowingPreviousMode() {
        val link = SimulatedLink()
        link.start(0)
        val gen = link.generation
        link.receive(gen, hello, 1)
        link.receive(gen, features, 2)
        link.receive(gen, current, 3)
        link.receive(gen, oldNotice, 4)
        link.receive(gen, current.apply { this[8] = 255.toByte() }, 5)
        assertFalse(link.adapter.snapshot().capabilities.noiseControl)
        assertNull(link.adapter.runtimeState().noiseMode)
        assertFalse(link.send(NoiseMode.OFF, 6).accepted)
    }

    @Test fun batteryOnlyLinkSurvivesIdleAndDoesNotAcquireUnadvertisedFeatures() {
        val link = SimulatedLink()
        link.start(0)
        val gen = link.generation
        link.receive(gen, hello, 1)
        link.receive(gen, hex("ff 04 00 05 00 1d 01 01 00 00 02 0d 01"), 2)
        link.receive(gen, battery, 3)
        link.tick(9999)
        assertEquals(gen, link.generation)
        assertEquals(73, link.adapter.runtimeState().battery.case.percent)
        assertFalse(link.send(NoiseMode.ANC, 10000).accepted)
    }

    @Test fun handshakeDoesNotTrustPartialPageReceivedBeforeTheRequest() {
        val a = EndlessSummerAdapter()
        a.beginHandshake()
        a.receive(hello + features.copyOf(10))
        assertNull(a.receive(features.copyOfRange(10, features.size)).handshake)
        assertEquals(HandshakeResult.Ready, a.receive(features).handshake)
    }

    @Test fun fragmentsBeforeReadbackNeverBecomeFreshState() {
        for (trigger in listOf(ack, error, oldNotice)) {
            for (split in 1 until off.size) {
                val a = connected()
                if (trigger !== oldNotice) assertTrue(a.executeControl(change).accepted)
                assertArrayEquals(Wire.readNoise(), a.receive(trigger + off.copyOf(split)).commands.single())
                assertTrue(a.receive(off.copyOfRange(split, off.size)).acceptedFeatureReports.isEmpty())
                assertEquals(NoiseMode.ANC, a.runtimeState().noiseMode)
                assertFalse(a.executeControl(change).accepted)
                assertEquals(1, a.receive(off).acceptedFeatureReports.size)
                assertEquals(NoiseMode.OFF, a.runtimeState().noiseMode)
            }
        }
    }

    @Test fun explicitlyRequestedHandshakeRefreshAndWriteRetireStalePrefixes() {
        val a = EndlessSummerAdapter()
        a.receive(hello.copyOf(10))
        a.beginHandshake()
        assertTrue(a.receive(hello.takeLast(2).toByteArray()).commands.isEmpty())
        a.receive(hello)
        a.receive(features)
        a.receive(current + off.copyOf(8))
        a.queryState(NoiseModeFeatureState.FEATURE_ID)
        assertTrue(a.receive(byteArrayOf(0)).acceptedFeatureReports.isEmpty())
        a.receive(current + ack.copyOf(8))
        assertTrue(a.executeControl(change).accepted)
        assertTrue(a.receive(byteArrayOf(2)).commands.isEmpty())
        assertArrayEquals(Wire.readNoise(), a.receive(ack).commands.single())
    }

    private val anc = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
    private val wind = StandardControlRequest.SetNoiseMode(NoiseMode.WIND)
    private val adaptiveRead = hex("ff 04 00 01 00 1d 41 03 04")
    private val adaptiveAck = hex("ff 04 00 01 00 1d 41 04 04")
    private val windRead = hex("ff 04 00 01 00 1d 41 03 03")

    @Test fun explicitTierRequiresEvidenceAndCorrectHostMode() {
        val a = EndlessSummerAdapter()
        val session = a.protocolSession as EndlessSummerSession
        assertTrue(session.encodeSelection(anc, Wire.Mode.ADAPTIVE).isEmpty())
        a.beginHandshake()
        a.receive(hello)
        a.receive(features)
        assertTrue(session.encodeSelection(anc, Wire.Mode.ADAPTIVE).isEmpty())
        a.receive(current)
        assertTrue(session.encodeSelection(anc, Wire.Mode.WIND).isEmpty())
        assertTrue(session.encodeSelection(wind, Wire.Mode.ADAPTIVE).isEmpty())
        assertArrayEquals(hex("ff 04 00 01 00 1d 40 04 04"), session.encodeSelection(anc, Wire.Mode.ADAPTIVE).single())
        assertTrue(session.encodeSelection(anc, Wire.Mode.BASIC).isEmpty())
        assertArrayEquals(Wire.readNoise(), a.receive(adaptiveAck).commands.single())
        assertEquals(Wire.Mode.BASIC, session.confirmedMode)
        a.receive(adaptiveRead)
        assertEquals(Wire.Mode.ADAPTIVE, session.confirmedMode)
        assertEquals(NoiseMode.ANC, a.runtimeState().noiseMode)
    }

    @Test fun windIsSeparateAndOnlyConfirmedByQuery() {
        val a = connected()
        val session = a.protocolSession as EndlessSummerSession
        assertArrayEquals(hex("ff 04 00 01 00 1d 40 04 03"), a.executeControl(wind).commands.single())
        a.receive(hex("ff 04 00 01 00 1d 41 04 03"))
        assertEquals(Wire.Mode.BASIC, session.lastAncTier)
        a.receive(windRead)
        assertEquals(NoiseMode.WIND, a.runtimeState().noiseMode)
        assertEquals(Wire.Mode.WIND, session.lastAncTier)
        // Local fallback policy, not a claim about the vendor app after leaving wind mode.
        assertArrayEquals(Wire.select(Wire.Mode.BASIC), a.executeControl(anc).commands.single())
    }

    @Test fun physicalGestureSchedulesOneReadWithoutLosingRememberedAdaptiveTier() {
        val a = connected()
        val session = a.protocolSession as EndlessSummerSession
        a.queryState(NoiseModeFeatureState.FEATURE_ID)
        a.receive(adaptiveRead)
        val gesture = hex("ff 04 00 01 00 1d 40 81 00")
        assertArrayEquals(Wire.readNoise(), a.receive(gesture + gesture).commands.single())
        assertEquals(Wire.Mode.ADAPTIVE, session.confirmedMode)
        a.receive(off)
        assertEquals(Wire.Mode.OFF, session.confirmedMode)
        assertEquals(Wire.Mode.ADAPTIVE, session.lastAncTier)
        assertArrayEquals(Wire.select(Wire.Mode.ADAPTIVE), a.executeControl(anc).commands.single())
        a.resetProtocolSession()
        assertNull(session.confirmedMode)
        assertNull(session.lastAncTier)
        a.beginHandshake()
        a.receive(hello)
        a.receive(features)
        a.receive(adaptiveRead)
        assertEquals(Wire.Mode.ADAPTIVE, session.lastAncTier)
    }

    @Test fun twoIncorrectStateErrorsDoNotWriteAgainOrReplaceAdaptiveWithBasic() {
        val a = connected()
        val session = a.protocolSession as EndlessSummerSession
        a.queryState(NoiseModeFeatureState.FEATURE_ID)
        a.receive(adaptiveRead)
        repeat(2) {
            assertArrayEquals(Wire.select(Wire.Mode.BASIC), session.encodeSelection(anc, Wire.Mode.BASIC).single())
            val res = a.receive(error + hex("ff 04 00 01 00 1d 40 81 04"))
            assertArrayEquals(Wire.readNoise(), res.commands.single())
            assertEquals(6, session.lastError)
            assertTrue(session.encodeSelection(anc, Wire.Mode.BASIC).isEmpty())
            a.receive(adaptiveRead) // Synthetic readback following error.
            assertEquals(Wire.Mode.ADAPTIVE, session.lastAncTier)
        }
        session.encodeSelection(anc, Wire.Mode.BASIC)
        a.receive(hex("ff 04 00 01 00 1d 41 04 01"))
        assertEquals(Wire.Mode.ADAPTIVE, session.lastAncTier)
        a.receive(current)
        assertEquals(Wire.Mode.BASIC, session.lastAncTier)
    }

    @Test fun notificationKeepsLeftRightAndCaseSeparate() {
        val a = connected()
        a.receive(hex("ff 04 00 06 00 1d 1a 81 01 4f 02 5f 03 36"))
        val value = a.runtimeState().battery
        assertEquals(79, value.left.percent)
        assertEquals(95, value.right.percent)
        assertEquals(54, value.case.percent)
    }
}
