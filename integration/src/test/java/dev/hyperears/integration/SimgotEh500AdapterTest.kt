package dev.hyperears.integration

import dev.hyperears.protocol.simgot.SimgotEh500E1
import dev.hyperears.protocol.simgot.SimgotEh500RcspCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimgotEh500AdapterTest {

    private fun identity(name: String) = EarbudIdentity(name, standardHeadset = true)
    private fun hex(s: String) = s.filterNot(Char::isWhitespace).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ba(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    // Device auth frames (app-level, 17 bytes): 01 <challenge16> / 00 <confirm16>.
    private fun authChallenge(data: String) = hex("01 $data")
    private fun authConfirm(data: String) = hex("00 $data")
    private val authOk = hex("02 70 61 73 73")

    // Device inner response: FE DC BA 00 C1 len status SN <tlv> EF
    private fun infoFrame(tlv: String, sn: Int = 0x01): ByteArray {
        val payload = hex(tlv)
        val len = 2 + payload.size // status + SN + payload
        return byteArrayOf(0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte(), 0x00, 0xC1.toByte()) +
            byteArrayOf((len shr 8).toByte(), len.toByte(), 0x00, sn.toByte()) +
            payload + byteArrayOf(0xEF.toByte())
    }

    // Device ANC notification: FE DC BA C0 FF 00 03 SN 0D <mode> EF
    private fun ancFrame(mode: Int, sn: Int = 0x2A): ByteArray =
        hex("fe dc ba c0 ff 00 03 %02x 0d %02x ef".format(sn, mode))

    @Test
    fun registryResolvesEh500AsExactBeforeFamily() {
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT EH500")) is SimgotEh500Adapter)
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT FLD200")) is SimgotFld200Adapter)
        listOf("SIMGOT OnClip ONE", "SIMGOT OneClip One").forEach { name ->
            assertTrue(EarbudAdapterRegistry.resolve(identity(name)) is SimgotOnClipOneAdapter)
        }
        val fallback = requireNotNull(EarbudAdapterRegistry.resolve(identity("SIMGOT EH200")))
        assertEquals(SimgotEarbudAdapter.ID, fallback.id)
        assertFalse(fallback.privateProtocolRequired)
    }

    @Test
    fun declaresSppTransportAndLockedInitialCapabilities() {
        val adapter = SimgotEh500Adapter()
        val transport = adapter.transports.first() as RfcommEndpointSpec.Channel
        assertEquals(1, transport.number)
        assertTrue(adapter.transports.any {
            it is RfcommEndpointSpec.ServiceUuid && it.uuid == SimgotEh500Adapter.SPP_UUID
        })
        assertEquals(HeadsetFormFactor.HEADPHONES, adapter.formFactor)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        assertTrue(adapter.effectiveSupportedNoiseModes().isEmpty())
    }

    @Test
    fun initialHandshakeSendsSeventeenByteRandom() {
        val adapter = SimgotEh500Adapter()
        val result = adapter.beginHandshake()
        val frame = result.commands.first()
        assertEquals(17, frame.size)
        assertEquals(0x00, frame[0].toInt())
        assertEquals(HandshakeResult.AwaitingEvidence, result.handshake)
    }

    @Test
    fun authAcceptsMatchingChallenge() {
        val adapter = SimgotEh500Adapter()
        val result = adapter.beginHandshake()
        val authFrame = result.commands.first()
        // `00 <random16>`; the random follows the stage byte.
        val random = authFrame.copyOfRange(1, 17)
        val challenge = SimgotEh500E1.e1(random)
        val response = adapter.receive(authChallenge(ba(challenge)))
        // After matching challenge, adapter emits the 5-byte `02 pass` command.
        assertTrue(response.commands.any { it.contentEquals(SimgotEh500RcspCodec.authPass) })
    }

    @Test
    fun authRejectsMismatchedChallenge() {
        val adapter = SimgotEh500Adapter()
        adapter.beginHandshake()
        val response = adapter.receive(authChallenge("00".repeat(16)))
        assertTrue(response.commands.isEmpty())
    }

    @Test
    fun fullAuthHandshakeEmitsQueriesOnlyAfterDeviceAck() {
        val adapter = SimgotEh500Adapter()
        val random = adapter.beginHandshake().commands.first().copyOfRange(1, 17)
        val r1 = adapter.receive(authChallenge(ba(SimgotEh500E1.e1(random))))
        assertTrue(r1.commands.any { it.contentEquals(SimgotEh500RcspCodec.authPass) })
        val confirm16 = "3d58d9399bf4d117439e9d773fe9163e"
        val r2 = adapter.receive(authConfirm(confirm16))
        // Host final frame = `01 <E1(confirm16)>`.
        val expectedFinal = byteArrayOf(0x01) + SimgotEh500E1.e1(hex(confirm16))
        assertTrue(r2.commands.any { it.contentEquals(expectedFinal) })
        // No state queries yet: the device has not acknowledged authentication.
        assertFalse(r2.commands.any { it.size > 20 })
        val r3 = adapter.receive(authOk)
        assertEquals(HandshakeResult.Ready, r3.handshake)
        assertEquals(2, r3.commands.size)
        assertTrue(r3.commands[0].contentEquals(SimgotEh500RcspCodec.queryInfo(SimgotEh500RcspCodec.MASK_ALL, 1)))
        assertTrue(r3.commands[1].contentEquals(SimgotEh500RcspCodec.queryAncMode(2)))
    }

    private fun authenticated(): SimgotEh500Adapter {
        val adapter = SimgotEh500Adapter()
        val random = adapter.beginHandshake().commands.first().copyOfRange(1, 17)
        adapter.receive(authChallenge(ba(SimgotEh500E1.e1(random))))
        adapter.receive(authConfirm("3d58d9399bf4d117439e9d773fe9163e"))
        adapter.receive(authOk)
        return adapter
    }

    private fun current(): SimgotEh500Adapter {
        val result = authenticated().receive(infoFrame("07 06 00 01 00 02 00 05"))
        return (result.handshake as HandshakeResult.Replace).adapter as SimgotEh500CurrentAdapter
    }

    @Test
    fun unknownProductAndEarlyFramesCannotEnableControls() {
        val unconfirmed = SimgotEh500Adapter()
        unconfirmed.beginHandshake()
        unconfirmed.receive(ancFrame(1))
        assertFalse(unconfirmed.effectiveCapabilities().noiseControl)
        val adapter = authenticated()
        adapter.receive(ancFrame(1))
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        val rejected = adapter.receive(infoFrame("07 06 00 01 00 02 12 34 02 05 02"))
        assertEquals(HandshakeResult.Rejected, rejected.handshake)
        assertFalse(adapter.supportsControl(SimgotControlRequest.SetGameMode(true)))
    }

    @Test
    fun zeroPidReportKeepsTheBatteryAndOnlyTheSharedModes() {
        // Device info from #177. The last field contains a vendor ID and an unset product ID.
        val info = hex(
            """
            FE DC BA 00 C1 00 37 00 01 04 00 3C 00 00 0D 01
            53 49 4D 47 4F 54 20 45 48 35 30 30 0D 02 01 01
            05 02 01 05 01 02 06 02 02 06 05 0A 00 00 00 07
            02 04 02 02 05 01 07 06 05 D6 00 00 00 00 EF
            """.trimIndent(),
        )
        val adapter = authenticated()
        val result = adapter.receive(info)
        assertFalse(result.handshake is HandshakeResult.Replace)
        assertFalse(result.handshake == HandshakeResult.Rejected)
        assertEquals(60, adapter.runtimeState().features.get<BatteryFeatureState>()?.battery?.overall?.percent)
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        assertFalse(adapter.supportsControl(SimgotControlRequest.SetGameMode(true)))
        adapter.receive(ancFrame(2))
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
        assertFalse(adapter.effectiveCapabilities().windNoiseControl)
        assertTrue(adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).accepted)
        adapter.receive(infoFrame("04 00 3b 00 00"))
        assertEquals(59, adapter.runtimeState().features.get<BatteryFeatureState>()?.battery?.overall?.percent)
        assertEquals(HandshakeResult.Rejected, adapter.receive(infoFrame("07 06 05 d6 00 00 12 34")).handshake)
    }

    @Test
    fun zeroPidIsNotAFinalRevisionAndDoesNotEraseALaterIdentification() {
        val zero = infoFrame("07 06 05 d6 00 00 00 00")
        val adapter = authenticated()
        adapter.receive(ancFrame(1))
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        adapter.receive(zero)
        assertTrue(adapter.effectiveCapabilities().noiseControl)
        val result = adapter.receive(infoFrame("07 06 05 d6 00 00 3e 72"))
        val old = (result.handshake as HandshakeResult.Replace).adapter as SimgotEh500OldAdapter
        old.receive(zero)
        old.receive(ancFrame(3))
        assertTrue(old.effectiveCapabilities().windNoiseControl)
        assertEquals(NoiseMode.WIND, old.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
        assertEquals(HandshakeResult.Rejected, old.receive(infoFrame("07 06 05 d6 00 00 00 05")).handshake)
    }

    @Test
    fun simultaneousPidAndAncAreRetainedByTheReplacement() {
        val result = authenticated().receive(infoFrame("07 06 00 01 00 02 00 05") + ancFrame(1))
        val selected = (result.handshake as HandshakeResult.Replace).adapter
        assertTrue(selected.effectiveCapabilities().noiseControl)
        assertFalse(selected.effectiveCapabilities().windNoiseControl)
        assertEquals(NoiseMode.ANC, selected.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
    }

    @Test
    fun windWaitsForAPositiveLegacyIdEvenAfterAZeroReport() {
        val adapter = authenticated()
        adapter.receive(ancFrame(3))
        adapter.receive(infoFrame("07 06 05 d6 00 00 00 00"))
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        val result = adapter.receive(infoFrame("07 06 05 d6 00 00 3e 72"))
        val old = (result.handshake as HandshakeResult.Replace).adapter
        assertEquals(NoiseMode.WIND, old.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
    }

    @Test
    fun oldRevisionKeepsSessionAndDeferredNoiseReport() {
        val adapter = authenticated()
        adapter.receive(ancFrame(3))
        val result = adapter.receive(infoFrame("07 06 00 01 00 02 3e 72"))
        val verified = (result.handshake as HandshakeResult.Replace).adapter as SimgotEh500OldAdapter
        assertTrue(verified.effectiveCapabilities().windNoiseControl)
        verified.receive(infoFrame("02 05 01"))
        assertEquals(true, verified.runtimeState().features.get<SimgotGameModeFeatureState>()?.enabled)
        assertTrue(verified.executeControl(SimgotControlRequest.SetGameMode(false)).accepted)
    }

    @Test
    fun currentIgnoresWindAndInvalidWorkModes() {
        val adapter = current()
        adapter.receive(ancFrame(3))
        adapter.receive(infoFrame("02 05 ff"))
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        assertFalse(adapter.supportsControl(SimgotControlRequest.SetGameMode(true)))
    }

    @Test
    fun batteryResponsePromotesToPrivateAggregate() {
        val adapter = current()
        // Feed a device info response directly (post-auth state parsing).
        adapter.receive(infoFrame("04 00 d1 64 64"))
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        val battery = adapter.runtimeState().features.get<BatteryFeatureState>()?.battery
        assertNotNull(battery)
        assertEquals(81, battery!!.overall.percent)
        assertTrue(battery.overall.charging)
    }

    @Test
    fun ancResponseOpensNoiseModesWithoutWindForCurrentVariant() {
        val adapter = current()
        adapter.receive(ancFrame(1))
        assertTrue(adapter.effectiveCapabilities().noiseControl)
        assertEquals(NoiseMode.ANC, adapter.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
        assertFalse(adapter.effectiveSupportedNoiseModes().contains(NoiseMode.WIND))
    }

    @Test
    fun workModeResponseOpensLowLatencyState() {
        val adapter = current()
        adapter.receive(infoFrame("02 05 02"))
        assertEquals(true, adapter.runtimeState().features.get<SimgotGameModeFeatureState>()?.enabled)
    }

    @Test
    fun setGameModeWritesPostAuthInnerFrame() {
        val adapter = current()
        adapter.receive(infoFrame("02 05 02"))
        val result = adapter.executeControl(SimgotControlRequest.SetGameMode(false))
        assertTrue(result.accepted)
        // FE DC BA | C0 | C0 (settings) | len 0004 | SN 03 | 02 05 01 (OFF raw = 0 + 1) | EF
        assertEquals("fedcbac0c0000403020501ef", ba(result.commands.first()))
    }

    @Test
    fun noiseControlWritesPostAuthInnerFrame() {
        val adapter = current()
        adapter.receive(ancFrame(1))
        val result = adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC))
        assertTrue(result.accepted)
        // FE DC BA | C0 | FF (custom) | len 0003 | SN 03 | 0D 01 (ANC) | EF
        assertEquals("fedcbac0ff0003030d01ef", ba(result.commands.first()))
    }



    @Test
    fun initialProtocolUnavailableFallsBackToStandardAdapter() {
        val adapter = SimgotEh500Adapter()
        val resolution = adapter.onInitialProtocolUnavailable()
        assertTrue(resolution is InitialProtocolFailureResolution.FallbackTo)
        val fallback = (resolution as InitialProtocolFailureResolution.FallbackTo).adapter
        assertTrue(fallback is StandardEarbudAdapter)
        assertFalse(fallback.privateProtocolRequired)
    }

    @Test
    fun resetRevokesModelFeature() {
        val adapter = current()
        adapter.receive(infoFrame("02 05 02"))
        assertNotNull(adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
        adapter.resetProtocolSession()
        assertEquals(null, adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
    }
}
