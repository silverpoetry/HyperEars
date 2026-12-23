package dev.hyperears.integration

import dev.hyperears.protocol.qcy.QcyMelobudsN20WireCodec
import dev.hyperears.protocol.qcy.QcyWireCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QcyEarbudAdapterTest {
    @Test
    fun n20UsesTheObservedA002GattServiceInsteadOfC50sA001() {
        val n20 = QcyMelobudsN20Adapter()
        val transport = n20.transports.single() as GattTransportSpec
        assertEquals("0000a002-0000-1000-8000-00805f9b34fb", transport.serviceUuid)
        assertEquals("00000001-0000-1000-8000-00805f9b34fb", transport.writeCharacteristicUuid)
        assertEquals("00000002-0000-1000-8000-00805f9b34fb", transport.notifyCharacteristicUuid)
        assertEquals(GattWriteMode.WITHOUT_RESPONSE, transport.writeMode)
        assertTrue(transport.notificationsRequired)
        assertEquals(247, transport.minimumMtu)
        val peer = transport.peerSelection as GattPeerSelection.CompanionDevice
        assertTrue(peer.matcher is QcyGattPeerMatcher)
        val c50s = QcyCrosskyC50sAdapter().transports.first() as GattTransportSpec
        assertEquals("0000a001-0000-1000-8000-00805f9b34fb", c50s.serviceUuid)
    }

    @Test
    fun n20NamesSelectAnIsolatedLockedCandidateBeforeTheQcyFamily() {
        listOf("QCY MeloBuds N20", "MeloBuds N20", "QCY HT20").forEach { name ->
            val selected = resolve(name)
            assertTrue(name, selected is QcyMelobudsN20Adapter)
            assertEquals(QcyMelobudsN20Adapter.ID, selected.id)
            assertEquals(AdapterResolution.FAMILY_MATCH, selected.resolution)
            assertFalse(selected.snapshot().capabilities.noiseControl)
            assertEquals(BatterySource.SYSTEM_AGGREGATE, selected.snapshot().batterySource)
        }
        assertTrue(resolve("QCY MeloBuds N20-APP") is QcyStandardGattAdapter)
        assertTrue(resolve("QCY Crossky C50S") is QcyCrosskyC50sAdapter)
    }

    @Test
    fun n20QueriesAndControlsThreeStatesWithCapturedBidirectionalFrames() {
        val adapter = requireNotNull(resolve("QCY MeloBuds N20"))
        assertEquals(
            listOf(
                hex("FE DC BA C0 FF 00 04 00 FE 01 44 EF").toList(),
                hex("FE DC BA C0 FF 00 04 01 FE 01 17 EF").toList(),
                hex("FE DC BA C0 FF 00 04 02 FE 01 2F EF").toList(),
            ),
            adapter.beginHandshake().commands.map(ByteArray::toList),
        )

        // The official status read answers with a BA 00 frame carrying the noise tuple.
        val result = adapter.receive(hex("FE DC BA 00 FF 00 07 00 00 17 03 01 03 02 EF"))
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )

        val control = adapter.executeControl(
            StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY),
        )
        assertTrue(control.accepted)
        assertFalse(control.stateChanged)
        assertEquals(
            listOf(hex("FE DC BA C0 FF 00 06 03 17 03 03 01 04 EF").toList()),
            control.commands.map(ByteArray::toList),
        )
        assertEquals(
            listOf(hex("FE DC BA C0 FF 00 04 04 FE 01 17 EF").toList()),
            control.readback.map(ByteArray::toList),
        )
        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)

        // A short acknowledgement never changes the published state.
        adapter.receive(hex("FE DC BA 00 FF 00 02 00 02 EF"))
        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)
        adapter.receive(hex("FE DC BA 80 FF 00 06 07 17 03 03 01 04 EF"))
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().noiseMode)
        adapter.receive(hex("FE DC BA 00 FF 00 07 00 04 17 03 02 00 00 EF"))
        assertEquals(NoiseMode.OFF, adapter.runtimeState().noiseMode)
    }

    @Test
    fun n20PublishesLeftAndRightBatteryWithoutACaseLevel() {
        val adapter = requireNotNull(resolve("QCY MeloBuds N20"))
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)

        // Official query response: 07 00 <seq> 2F 03 <left> <right> <case>; the case byte is always 0.
        val result = adapter.receive(hex("FE DC BA 00 FF 00 07 00 02 2F 03 1E 14 00 EF"))

        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertEquals(30, adapter.runtimeState().battery.left.percent)
        assertEquals(20, adapter.runtimeState().battery.right.percent)
        assertEquals(null, adapter.runtimeState().battery.case.percent)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        // An offline earbud is reported as 00 and must not be shown as an empty battery.
        adapter.receive(hex("FE DC BA 80 FF 00 06 04 2F 03 00 3C 00 EF"))
        assertEquals(null, adapter.runtimeState().battery.left.percent)
        assertEquals(60, adapter.runtimeState().battery.right.percent)
    }

    @Test
    fun n20RejectsStandardFamilyAndOutboundFramesAsEvidence() {
        listOf(
            "FF 03 0C 01 03",
            "FE DC BA C0 FF 00 06 0C 17 03 01 03 02 EF",
            "FE DC BA 00 FF 00 02 00 0C EF",
        ).forEach { frame ->
            val adapter = requireNotNull(resolve("QCY MeloBuds N20"))
            val result = adapter.receive(hex(frame))
            assertFalse(adapter.snapshot().capabilities.noiseControl)
            assertEquals(null, result.handshake)
        }
    }
    @Test
    fun n20SequenceAdvancesAcrossQueryControlReadbackAndResetsPerConnection() {
        val session = QcyMelobudsN20ProtocolSession()
        assertEquals(
            listOf(
                "FE DC BA C0 FF 00 04 00 FE 01 44 EF",
                "FE DC BA C0 FF 00 04 01 FE 01 17 EF",
                "FE DC BA C0 FF 00 04 02 FE 01 2F EF",
            ),
            session.initialReadCommands().map { it.hex() },
        )
        assertEquals(
            "FE DC BA C0 FF 00 06 03 17 03 02 00 00 EF",
            session.encode(StandardControlRequest.SetNoiseMode(NoiseMode.OFF)).single().hex(),
        )
        assertEquals(
            "FE DC BA C0 FF 00 04 04 FE 01 17 EF",
            session.readback(StandardControlRequest.SetNoiseMode(NoiseMode.OFF)).single().hex(),
        )
        assertEquals(NoiseMode.OFF, session.offer(hex("FE DC BA 00 FF 00 07 00 04 17 03 02 00 00 EF"))
            .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
            .last().state.let { (it as NoiseModeFeatureState).mode })
        session.reset()
        assertEquals(
            "FE DC BA C0 FF 00 04 00 FE 01 44 EF",
            session.initialReadCommands().first().hex(),
        )
    }

    @Test
    fun registrySelectsExactC50sBeforeTheQcyProtocolFamily() {
        val exact = resolve("QCY Crossky C50S")
        val family = resolve("QCY HT07")

        assertTrue(exact is QcyCrosskyC50sAdapter)
        assertEquals(AdapterResolution.EXACT_MATCH, exact.resolution)
        assertTrue(family is QcyStandardGattAdapter)
    }

    @Test
    fun nativeSystemDeviceNeverEntersTheQcyChain() {
        val adapter = EarbudAdapterRegistry.resolve(
            EarbudIdentity(
                deviceName = "QCY C50S",
                standardHeadset = true,
                nativeSystemEarbud = true,
            ),
        )

        assertEquals(null, adapter)
    }

    @Test
    fun privateCapabilitiesStayClosedUntilTheirOwnReadResponses() {
        val adapter = QcyStandardGattAdapter()

        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        assertTrue(adapter.snapshot().capabilities.battery)
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        assertEquals(
            listOf(
                QcyWireCodec.queryBattery.toList(),
                QcyWireCodec.queryNoiseMode.toList(),
            ),
            adapter.beginHandshake().commands.map(ByteArray::toList),
        )

        val battery = adapter.receive(hex("FF 05 2F 03 D7 4C 40"))
        assertEquals(HandshakeResult.Ready, battery.handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertEquals(87, adapter.runtimeState().battery.left.percent)
        assertEquals(76, adapter.runtimeState().battery.right.percent)
        assertEquals(64, adapter.runtimeState().battery.case.percent)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        adapter.receive(hex("FF 03 0C 01 03"))
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().noiseMode)
    }

    @Test
    fun outdoorReportProjectsToAncWithoutAddingAFourthControl() {
        val adapter = QcyStandardGattAdapter()

        adapter.receive(hex("FF 03 0C 01 02"))

        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
    }

    @Test
    fun standardNoiseControlWritesOneCommandAndRequestsAuthoritativeReadback() {
        val adapter = QcyStandardGattAdapter()
        adapter.receive(hex("FF 03 0C 01 00"))

        val result = adapter.executeControl(
            StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY),
        )

        assertTrue(result.accepted)
        assertFalse(result.stateChanged)
        assertEquals(
            listOf(QcyWireCodec.setNoiseMode(QcyWireCodec.NoiseMode.TRANSPARENCY).toList()),
            result.commands.map(ByteArray::toList),
        )
        assertEquals(
            listOf(QcyWireCodec.queryNoiseMode.toList()),
            result.readback.map(ByteArray::toList),
        )
        assertEquals(NoiseMode.OFF, adapter.runtimeState().noiseMode)
    }

    @Test
    fun failedPublicProtocolProbeFallsBackDirectlyToStandardIntegration() {
        val resolution = QcyStandardGattAdapter().resolveInitialProtocolFailure()

        assertTrue(resolution is InitialProtocolFailureResolution.FallbackTo)
        val fallback = (resolution as InitialProtocolFailureResolution.FallbackTo).adapter
        assertEquals(StandardEarbudAdapter.ID, fallback.id)
        assertFalse(fallback.privateProtocolRequired)
    }

    @Test
    fun companionMatcherRequiresAnExactNameOrAddressAssociation() {
        val session = GattPeerIdentity(
            deviceName = "QYCC50S",
            deviceAddress = "AA:BB:CC:DD:EE:FF",
        )
        val bondedCompanion = GattPeerIdentity(
            deviceName = "QYCC50S-APP",
            deviceAddress = "00:11:22:33:44:55",
        )
        val addressLinkedAdvertisement = GattPeerIdentity(
            deviceName = null,
            deviceAddress = "00:11:22:33:44:66",
            manufacturerData = mapOf(
                QcyStandardGattAdapter.QCY_MANUFACTURER_ID to qcyAdvertisement(
                    controlAddress = hex("AA BB CC DD EE FF"),
                ),
            ),
        )
        val unrelatedAdvertisement = GattPeerIdentity(
            deviceName = "Nearby device",
            deviceAddress = "00:11:22:33:44:77",
            manufacturerData = mapOf(
                QcyStandardGattAdapter.QCY_MANUFACTURER_ID to qcyAdvertisement(
                    controlAddress = hex("10 20 30 40 50 60"),
                ),
            ),
        )

        assertTrue(QcyGattPeerMatcher.matches(session, bondedCompanion))
        assertTrue(QcyGattPeerMatcher.matches(session, addressLinkedAdvertisement))
        assertFalse(QcyGattPeerMatcher.matches(session, unrelatedAdvertisement))
    }

    private fun resolve(name: String): EarbudAdapter = requireNotNull(
        EarbudAdapterRegistry.resolve(
            EarbudIdentity(
                deviceName = name,
                standardHeadset = true,
            ),
        ),
    )

    private fun qcyAdvertisement(controlAddress: ByteArray): ByteArray = ByteArray(24).apply {
        this[0] = 0x4D
        this[1] = 0x55
        this[12] = controlAddress[0]
        this[11] = controlAddress[1]
        this[13] = controlAddress[2]
        this[16] = controlAddress[3]
        this[15] = controlAddress[4]
        this[14] = controlAddress[5]
    }

    private fun hex(value: String): ByteArray = value
        .trim()
        .split(Regex("\\s+"))
        .map { it.toInt(16).toByte() }
        .toByteArray()

    private fun ByteArray.hex(): String =
        joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
