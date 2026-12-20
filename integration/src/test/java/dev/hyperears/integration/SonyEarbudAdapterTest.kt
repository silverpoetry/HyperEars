package dev.hyperears.integration

import dev.hyperears.protocol.sony.SonyHeadphonesWireCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SonyEarbudAdapterTest {
    @Test
    fun inzoneH9IIRequiresAnExactClassicHeadsetNameBeforeFamilyFallbacks() {
        val headset = identity("INZONE H9 II", setOf(SonyHeadphonesWireCodec.RFCOMM_SERVICE_V2))
            .copy(bluetoothDeviceClass = 0x0404)
        val adapter = requireNotNull(EarbudAdapterRegistry.resolve(headset))
        assertEquals("sony-wh-g910n", adapter.id)
        assertEquals(AdapterResolution.EXACT_MATCH, adapter.resolution)
        assertEquals(HeadsetFormFactor.HEADPHONES, adapter.formFactor)
        assertEquals(listOf("sony-rfcomm-v2"), adapter.transports.map { it.id })
        assertEquals(listOf(ControlAppCatalog.sonySoundConnect), adapter.controlApps)
        for (alias in listOf("Sony INZONE H9 II", "inzone-h9_ii", "WH-G910N", "Sony WH-G910N")) {
            assertEquals(adapter.id, resolve(alias).id)
        }
        for (other in listOf("H9 II", "INZONE H9", "INZONE H9 III", "WH-G910NX", "LE_INZONE H9 II")) {
            assertFalse(adapter.matches(headset.copy(deviceName = other)))
        }
        assertFalse(adapter.matches(headset.copy(standardHeadset = false)))
        assertFalse(adapter.matches(headset.copy(nativeSystemEarbud = true)))
        val disabled = setOf(adapter.id)
        val family = requireNotNull(EarbudAdapterRegistry.resolve(headset, disabled))
        assertEquals("sony-headphones-protocol-family", family.id)
        val sony = requireNotNull(EarbudAdapterRegistry.resolve(headset, disabled + family.id))
        assertEquals(SonyEarbudAdapter.ID, sony.id)
        assertEquals(
            StandardEarbudAdapter.ID,
            EarbudAdapterRegistry.resolve(headset, disabled + family.id + sony.id)?.id,
        )
    }

    @Test
    fun inzoneH9IIConfirmsSingleBatteryAndThreeModesIndependently() {
        val adapter = resolve("INZONE H9 II")
        val anc = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
        assertArrayEquals(bytes("00 00"), decode(adapter.beginHandshake().commands.single()).payload)
        adapter.receive(ack(1))
        val init = adapter.receive(command(0, "01 00 03 00 30 06 00 00"))
        assertEquals(HandshakeResult.Ready, init.handshake)
        assertArrayEquals(bytes("22 00"), decode(init.commands.last()).payload)
        assertArrayEquals(bytes("66 17"), decode(adapter.receive(ack(0)).commands.single()).payload)
        assertTrue(adapter.receive(ack(1)).commands.isEmpty())

        for (invalid in listOf("23 09 37 00 51 00", "23 0a 58 00", "23 00 ff 00", "23 00 46 02")) {
            adapter.receive(command(1, invalid))
        }
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        adapter.receive(command(1, "23 00 46 00"))
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertEquals(70, adapter.runtimeState().battery.overall.percent)
        assertFalse(adapter.runtimeState().battery.overall.charging)
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        assertFalse(adapter.executeControl(anc).accepted)

        adapter.receive(command(0, "67 17 01 00 01 00 14"))
        assertEquals(NoiseMode.OFF, adapter.runtimeState().noiseMode)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
        val modes = listOf(
            NoiseMode.ANC to "01 00",
            NoiseMode.TRANSPARENCY to "01 01",
            NoiseMode.OFF to "00 01",
        )
        modes.forEachIndexed { index, (mode, flags) ->
            val result = adapter.executeControl(StandardControlRequest.SetNoiseMode(mode))
            assertArrayEquals(bytes("68 17 01 $flags 00 14"), decode(result.commands.single()).payload)
            assertFalse(result.stateChanged)
            assertFalse(adapter.executeControl(anc).accepted)
            assertTrue(adapter.receive(ack(index % 2)).commands.isEmpty())
            adapter.receive(command(1, "69 17 01 $flags 00 14"))
            assertEquals(mode, adapter.runtimeState().noiseMode)
            adapter.receive(command(0, "67 17 01 $flags 00 14"))
            assertEquals(mode, adapter.runtimeState().noiseMode)
        }
        adapter.resetProtocolSession()
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        assertFalse(adapter.executeControl(anc).accepted)
    }

    @Test
    fun inzoneH9IIRejectsOtherDialectsAndPreservesReportedAmbientSettings() {
        val adapter = resolve("WH-G910N")
        adapter.beginHandshake()
        assertEquals(HandshakeResult.Rejected, adapter.receive(command(0, "01 00 40 10")).handshake)
        adapter.beginHandshake()
        adapter.receive(command(0, "01 00 03 00 30 06 00 00"))
        for (sequence in listOf(1, 0, 1)) adapter.receive(ack(sequence))
        for (invalid in listOf(
            "69 15 01 01 01 00 14", "69 19 00 01 01 00 14 00 00", "67 17 01 01 01 00",
            "67 17 01 02 01 00 14", "67 17 01 00 02 00 14", "67 17 01 01 01 00 ff",
        )) {
            adapter.receive(command(1, invalid))
        }
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        // Synthetic non-default level to distinguish echoing the report from hardcoding 20.
        adapter.receive(command(1, "69 17 01 01 01 00 09"))
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        val result = adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC))
        assertArrayEquals(bytes("68 17 01 01 00 00 09"), decode(result.commands.single()).payload)
        adapter.receive(ack(0))
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().noiseMode)
    }

    @Test
    fun resolvesConcreteModelsBeforeProtocolFamilies() {
        assertEquals("sony-wh-1000xm5", resolve("WH-1000XM5").id)
        assertEquals(HeadsetFormFactor.HEADPHONES, resolve("WH-1000XM5").formFactor)
        assertEquals("sony-wf-c510", resolve("WF-C510").id)
        assertTrue(resolve("WF-C510").supportedNoiseModes.isEmpty())
        assertEquals(null, resolve("WF-C510").miLinkCardPresentationId)
        val xm6 = resolve("WF-1000XM6")
        assertEquals("sony-wf-1000xm6", xm6.id)
        assertEquals(HeadsetFormFactor.TWS, xm6.formFactor)
        assertEquals("sony-rfcomm-v2", xm6.transports.first().id)
        val xm4 = resolve("WH-1000XM4")
        assertEquals("sony-wh-1000xm4", xm4.id)
        assertEquals(
            listOf("sony-rfcomm-v1", "sony-rfcomm-v2"),
            xm4.transports.map { it.id },
        )
        assertEquals("sony-linkbuds-s", resolve("LinkBuds S").id)
        assertEquals("sony-linkbuds", resolve("LinkBuds").id)
        assertEquals("sony-linkbuds", resolve("Sony LinkBuds").id)
    }

    @Test
    fun unknownModelsStartConservativeUntilTheFamilyProtocolIsConfirmed() {
        val noiseModel = resolve("WH-CH999N")
        assertEquals("sony-headphones-noise-protocol-family", noiseModel.id)
        assertFalse(noiseModel.capabilities.noiseControl)
        assertEquals(
            "sony-headphones-noise-protocol-family",
            resolve("Sony WH-CH999N").id,
        )

        val batteryModel = resolve("WF-C999")
        assertEquals("sony-tws-protocol-family", batteryModel.id)
        assertTrue(batteryModel.capabilities.battery)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, batteryModel.batterySource)
        assertFalse(batteryModel.capabilities.noiseControl)
    }

    @Test
    fun serviceEvidenceUnlocksProtocolButLeShadowNameDoesNot() {
        val identity = identity(
            name = "Wireless Audio",
            services = setOf(SonyHeadphonesWireCodec.RFCOMM_SERVICE_V1),
        )
        assertEquals("sony-tws-protocol-family", EarbudAdapterRegistry.resolve(identity)?.id)
        assertFalse(resolve("LE_WF-C710N").privateProtocolRequired)
    }

    @Test
    fun sharedIap2UuidNeverActsAsSonyOrBoseIdentity() {
        val identity = identity(
            name = "Wireless Audio",
            services = setOf(BoseEarbudAdapter.IAP2_ACCESSORY_UUID),
        )

        assertEquals(
            StandardEarbudAdapter.ID,
            EarbudAdapterRegistry.resolve(identity)?.id,
        )
    }

    @Test
    fun sharedIap2UuidDoesNotOverrideARecognizedSonyModel() {
        val adapter = EarbudAdapterRegistry.resolve(
            identity(
                name = "LinkBuds S",
                services = setOf(BoseEarbudAdapter.IAP2_ACCESSORY_UUID),
            ),
        )

        assertEquals("sony-linkbuds-s", adapter?.id)
    }

    @Test
    fun boseVendorServiceCanSelectBoseFamilyWithoutSharedIap2Uuid() {
        val adapter = EarbudAdapterRegistry.resolve(
            identity(
                name = "Wireless Audio",
                services = setOf(BoseEarbudAdapter.BOSE_BMAP_BLE_SERVICE_UUID),
            ),
        )

        assertEquals(BoseEarbudAdapter.ID, adapter?.id)
    }

    @Test
    fun v1HandshakeAcksAndAdvancesOneRequestPerDeviceAck() {
        val adapter = resolve("WH-1000XM3")
        val protocol = requireNotNull(adapter.protocolSession)
        val init = decode(protocol.initialReadCommands().single())
        assertArrayEquals(bytes("00 00"), init.payload)

        val handshakeEvents = protocol.offer(command(0, "01 00 40 10"))
        assertEquals(
            listOf(ProtocolEvent.HandshakeAccepted),
            handshakeEvents,
        )
        assertEquals(
            SonyHeadphonesWireCodec.MessageType.ACK,
            decode(protocol.drainImmediateCommands().single()).type,
        )

        protocol.offer(ack(1))
        val batteryQuery = decode(protocol.drainImmediateCommands().single())
        assertEquals(1, batteryQuery.sequence)
        assertArrayEquals(bytes("10 00"), batteryQuery.payload)

        protocol.offer(ack(0))
        val ambientQuery = decode(protocol.drainImmediateCommands().single())
        assertArrayEquals(bytes("66 02"), ambientQuery.payload)
    }

    @Test
    fun v1ParsesBatteryAndAmbientReports() {
        val protocol = requireNotNull(resolve("WH-1000XM3").protocolSession)
        protocol.initialReadCommands()
        protocol.offer(command(0, "01 00 40 10"))
        protocol.drainImmediateCommands()

        val batteryEvents = protocol.offer(command(0, "11 00 5a 00"))
        assertEquals(
            listOf(ProtocolEvent.CapabilitiesIdentified(battery = true)),
            batteryEvents.filterIsInstance<ProtocolEvent.CapabilitiesIdentified>(),
        )
        val batteryEvent = batteryEvents
            .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
            .map(ProtocolEvent.FeatureStateChanged::state)
            .filterIsInstance<BatteryFeatureState>()
            .single()
        assertEquals(90, batteryEvent.battery.overall.percent)

        val noiseEvents = protocol.offer(command(0, "67 02 01 02 02 01 00 00"))
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY, NoiseMode.WIND),
            noiseEvents.filterIsInstance<ProtocolEvent.CapabilitiesIdentified>()
                .single()
                .noiseModes,
        )
        val noiseEvent = noiseEvents
            .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
            .map(ProtocolEvent.FeatureStateChanged::state)
            .filterIsInstance<NoiseModeFeatureState>()
            .single()
        assertEquals(NoiseMode.ANC, noiseEvent.mode)
    }

    @Test
    fun unknownSonyFamilyOpensEachCapabilityOnlyAfterItsOwnStateEvidence() {
        val adapter = resolve("WH-CH999N")
        adapter.beginHandshake()

        val handshake = adapter.receive(command(0, "01 00 40 10"))
        assertEquals(HandshakeResult.Ready, handshake.handshake)
        assertTrue(adapter.snapshot().capabilities.battery)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        adapter.receive(command(0, "11 00 5a 00"))
        assertTrue(adapter.snapshot().capabilities.battery)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        adapter.receive(command(0, "67 02 01 02 02 01 00 00"))
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
    }

    @Test
    fun exactSonyModelAlsoUnlocksNoiseOnlyAfterItsStateEvidence() {
        val adapter = resolve("WH-1000XM3")

        assertEquals(AdapterResolution.EXACT_MATCH, adapter.resolution)
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        assertTrue(adapter.snapshot().supportedNoiseModes.isEmpty())

        adapter.beginHandshake()
        val handshake = adapter.receive(command(0, "01 00 40 10"))

        assertEquals(HandshakeResult.Ready, handshake.handshake)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        adapter.receive(command(0, "67 02 01 02 02 01 00 00"))

        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY, NoiseMode.WIND),
            adapter.snapshot().supportedNoiseModes,
        )
    }

    @Test
    fun v2UsesDual2BatteryAndExtendedAmbientPayloads() {
        val protocol = requireNotNull(resolve("WF-C700N").protocolSession)
        protocol.initialReadCommands()
        protocol.offer(command(0, "01 00 03 00 00 00 00 00"))
        protocol.drainImmediateCommands()
        protocol.offer(ack(1))

        val batteryQuery = decode(protocol.drainImmediateCommands().single())
        assertArrayEquals(bytes("22 01"), batteryQuery.payload)

        val batteryEvent = protocol.offer(command(0, "23 01 4b 00 50 01"))
            .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
            .map(ProtocolEvent.FeatureStateChanged::state)
            .filterIsInstance<BatteryFeatureState>()
            .single()
        assertEquals(75, batteryEvent.battery.left.percent)
        assertEquals(80, batteryEvent.battery.right.percent)
        assertTrue(batteryEvent.battery.right.charging)
    }

    @Test
    fun wf1000xm6UnlocksNoiseControlFromModernAmbientNotifies() {
        val adapter = resolve("WF-1000XM6")

        adapter.beginHandshake()
        val handshake = adapter.receive(command(0, "01 00 03 00 30 02 00 00"))
        assertEquals(HandshakeResult.Ready, handshake.handshake)
        assertFalse(adapter.snapshot().capabilities.noiseControl)

        adapter.receive(command(0, "69 19 00 01 01 00 14 00 00"))
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
    }

    @Test
    fun modernAmbientEvidenceIsStrictlyScopedToXm6AndValidBooleanFields() {
        val xm6 = resolve("WF-1000XM6")
        xm6.beginHandshake()
        xm6.receive(command(0, "01 00 03 00 30 02 00 00"))

        xm6.receive(command(0, "69 15 00 01 01 00"))
        xm6.receive(command(0, "69 19 00 01 02 00 14 00 00"))
        assertFalse(xm6.snapshot().capabilities.noiseControl)

        val xm5 = resolve("WF-1000XM5")
        xm5.beginHandshake()
        xm5.receive(command(0, "01 00 03 00 30 02 00 00"))
        xm5.receive(command(0, "69 19 00 01 01 00 14 00 00"))
        assertFalse(xm5.snapshot().capabilities.noiseControl)
    }

    @Test
    fun wf1000xm6QueriesAndParsesModernAmbientFrames() {
        val protocol = requireNotNull(resolve("WF-1000XM6").protocolSession)
        protocol.initialReadCommands()
        protocol.offer(command(0, "01 00 03 00 30 02 00 00"))
        protocol.drainImmediateCommands()
        protocol.offer(ack(1))

        val batteryQuery = decode(protocol.drainImmediateCommands().single())
        assertArrayEquals(bytes("22 09"), batteryQuery.payload)

        val batteryEvent = protocol.offer(command(0, "23 09 37 00 51 00 64 64"))
            .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
            .map(ProtocolEvent.FeatureStateChanged::state)
            .filterIsInstance<BatteryFeatureState>()
            .single()
        assertEquals(55, batteryEvent.battery.left.percent)
        assertEquals(81, batteryEvent.battery.right.percent)

        protocol.offer(ack(0))
        val caseQuery = decode(protocol.drainImmediateCommands().last())
        assertArrayEquals(bytes("22 0a"), caseQuery.payload)
        protocol.offer(command(0, "23 0a 58 00 1e"))

        protocol.offer(ack(1))
        val ambientQuery = decode(protocol.drainImmediateCommands().last())
        assertArrayEquals(bytes("66 19"), ambientQuery.payload)

        val transparencyEvents = protocol.offer(command(0, "69 19 00 01 01 00 14 00 00"))
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            transparencyEvents.filterIsInstance<ProtocolEvent.CapabilitiesIdentified>()
                .single()
                .noiseModes,
        )
        assertEquals(
            NoiseMode.TRANSPARENCY,
            transparencyEvents.filterIsInstance<ProtocolEvent.FeatureStateChanged>()
                .map(ProtocolEvent.FeatureStateChanged::state)
                .filterIsInstance<NoiseModeFeatureState>()
                .single()
                .mode,
        )
        assertEquals(
            NoiseMode.ANC,
            protocol.offer(command(0, "69 19 00 01 00 00 14 00 00"))
                .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
                .map(ProtocolEvent.FeatureStateChanged::state)
                .filterIsInstance<NoiseModeFeatureState>()
                .single()
                .mode,
        )
        assertEquals(
            NoiseMode.OFF,
            protocol.offer(command(0, "69 19 00 00 00 00 14 00 00"))
                .filterIsInstance<ProtocolEvent.FeatureStateChanged>()
                .map(ProtocolEvent.FeatureStateChanged::state)
                .filterIsInstance<NoiseModeFeatureState>()
                .single()
                .mode,
        )
    }

    @Test
    fun wf1000xm6EncodesModernAmbientWrites() {
        val protocol = requireNotNull(resolve("WF-1000XM6").protocolSession)
        protocol.initialReadCommands()
        protocol.offer(command(0, "01 00 03 00 30 02 00 00"))
        protocol.drainImmediateCommands()
        protocol.offer(ack(1))
        protocol.drainImmediateCommands()
        protocol.offer(ack(0))
        protocol.drainImmediateCommands()
        protocol.offer(ack(1))
        protocol.drainImmediateCommands()
        protocol.offer(ack(0))

        val ancWrite = decode(
            protocol.encode(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).single(),
        )
        assertArrayEquals(bytes("68 19 01 01 00 00 14 00 00"), ancWrite.payload)
        protocol.offer(ack(1))

        val transparencyWrite = decode(
            protocol.encode(StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY)).single(),
        )
        assertArrayEquals(bytes("68 19 01 01 01 00 14 00 00"), transparencyWrite.payload)
        protocol.offer(ack(0))

        val offWrite = decode(
            protocol.encode(StandardControlRequest.SetNoiseMode(NoiseMode.OFF)).single(),
        )
        assertArrayEquals(bytes("68 19 01 00 00 00 14 00 00"), offWrite.payload)
    }

    @Test
    fun xm4ReArmsInitOnceWhenTheDeviceTalksBeforeReplying() {
        val protocol = requireNotNull(resolve("WH-1000XM4").protocolSession)
        protocol.initialReadCommands()

        // The captured firmware pushes a command before replying to the first init request.
        val events = protocol.offer(command(0, "A5 01 00 02"))
        assertEquals(emptyList<ProtocolEvent>(), events)
        val rearmed = protocol.drainImmediateCommands()
        assertEquals(2, rearmed.size)
        assertEquals(SonyHeadphonesWireCodec.MessageType.ACK, decode(rearmed.first()).type)
        assertArrayEquals(bytes("00 00"), decode(rearmed.last()).payload)

        // Additional pre-handshake traffic is acknowledged but cannot keep extending the retry.
        protocol.offer(command(1, "A5 01 00 02"))
        val bounded = protocol.drainImmediateCommands()
        assertEquals(1, bounded.size)
        assertEquals(SonyHeadphonesWireCodec.MessageType.ACK, decode(bounded.single()).type)

        // The re-sent init is answered with the standard v1 reply.
        val handshake = protocol.offer(command(0, "01 00 70 00"))
        assertEquals(listOf(ProtocolEvent.HandshakeAccepted), handshake)

        // A physical-session reset starts a fresh, independently bounded handshake.
        protocol.reset()
        protocol.initialReadCommands()
        protocol.offer(command(0, "A5 01 00 02"))
        assertEquals(2, protocol.drainImmediateCommands().size)
    }

    @Test
    fun xm4InitRetryDoesNotLeakToAdjacentSonyModels() {
        val protocol = requireNotNull(resolve("WH-1000XM3").protocolSession)
        protocol.initialReadCommands()

        protocol.offer(command(0, "A5 01 00 02"))

        val commands = protocol.drainImmediateCommands()
        assertEquals(1, commands.size)
        assertEquals(SonyHeadphonesWireCodec.MessageType.ACK, decode(commands.single()).type)
    }

    private fun resolve(name: String): EarbudAdapter = requireNotNull(
        EarbudAdapterRegistry.resolve(identity(name)),
    )

    private fun identity(
        name: String,
        services: Set<String> = emptySet(),
    ): EarbudIdentity = EarbudIdentity(
        deviceName = name,
        standardHeadset = true,
        serviceUuids = services,
    )

    private fun command(sequence: Int, payload: String): ByteArray =
        SonyHeadphonesWireCodec.encode(
            type = SonyHeadphonesWireCodec.MessageType.COMMAND_1,
            sequence = sequence,
            payload = bytes(payload),
        )

    private fun ack(sequence: Int): ByteArray = SonyHeadphonesWireCodec.encode(
        type = SonyHeadphonesWireCodec.MessageType.ACK,
        sequence = sequence,
    )

    private fun decode(bytes: ByteArray): SonyHeadphonesWireCodec.Frame =
        SonyHeadphonesWireCodec.Decoder().offer(bytes).single()

    private fun bytes(hex: String): ByteArray = hex
        .trim()
        .split(Regex("\\s+"))
        .map { it.toInt(16).toByte() }
        .toByteArray()
}
