package dev.hyperears.integration

import dev.hyperears.protocol.edifier.EdifierV1WireCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdifierW820NBAdapterTest {

    @Test
    fun `retail name selects the V1 model adapter`() {
        for (name in listOf("EDIFIER W820NB", "EDIFIER W820NB 双金标版", "W820NB 双金标版", "漫步者 W820NB 双金标版")) {
            val adapter = requireNotNull(EarbudAdapterRegistry.resolve(identity(name)))
            assertEquals(name, EdifierW820NBAdapter.ID, adapter.id)
            assertEquals(AdapterResolution.EXACT_MATCH, adapter.snapshot().resolution)
            val endpoint = adapter.transports.single() as RfcommEndpointSpec.ServiceUuid
            assertEquals(EdifierEarbudAdapter.EDF_SPP_UUID, endpoint.uuid)
        }
    }

    @Test
    fun `unknown revisions do not inherit V1 or the V2 channel fallback`() {
        listOf("W820NB 三金标版", "EDIFIER W820NB Plus 2025", "EDIFIER W820NB Plus", "EDIFIER W820NB Pro", "EDIFIER W820NB X", "EDIFIER W820NB Plus 双金标版").forEach { name ->
            val adapter = requireNotNull(EarbudAdapterRegistry.resolve(identity(name)))
            assertEquals(name, StandardEarbudAdapter.ID, adapter.id)
        }
    }

    @Test
    fun `connected exact model can recover missing class without opening family probes`() {
        val raw = EarbudIdentity("EDIFIER W820NB", false, bluetoothDeviceClass = 0x1f00)
        val connected = raw.copy(a2dpConnected = true)
        assertEquals(null, EarbudAdapterRegistry.select(raw))
        for (cod in listOf(null, 0, 0x400, 0x1f00)) {
            val model = requireNotNull(EarbudAdapterRegistry.resolve(connected.copy(bluetoothDeviceClass = cod)))
            assertEquals(EdifierW820NBAdapter.ID, model.id)
            assertFalse(model.effectiveCapabilities().noiseControl)
        }
        assertEquals(EdifierW860NBProAdapter.ID,
            EarbudAdapterRegistry.select(connected.copy(deviceName = "EDIFIER W860NB PRO"))?.id)
        for (cod in listOf(0x414, 0x420, 0x540)) {
            assertEquals(null, EarbudAdapterRegistry.select(connected.copy(bluetoothDeviceClass = cod)))
        }
        for (name in listOf("EDIFIER", "EDIFIER W820NB Plus", "W830NB", "W820NB EXTRA", null)) {
            assertEquals(null, EarbudAdapterRegistry.select(connected.copy(deviceName = name)))
        }
        assertEquals(null, EarbudAdapterRegistry.select(connected.copy(nativeSystemEarbud = true)))
        assertEquals(null, EarbudAdapterRegistry.select(connected, setOf(EdifierW820NBAdapter.ID)))
        assertEquals(StandardEarbudAdapter.ID,
            EarbudAdapterRegistry.select(identity("EDIFIER W820NB"), setOf(EdifierW820NBAdapter.ID))?.id)
        assertEquals(EdifierHeadphonesAdapter.ID, EarbudAdapterRegistry.select(identity("EDIFIER W830NB"))?.id)
    }

    @Test
    fun `handshake probes the V1 dialect instead of BES v2`() {
        val handshake = EdifierW820NBAdapter().beginHandshake()

        assertEquals(HandshakeResult.AwaitingEvidence, handshake.handshake)
        assertArrayEquals(
            listOf(
                EdifierV1WireCodec.queryBattery,
                EdifierV1WireCodec.queryAnc,
            ).toTypedArray(),
            handshake.commands.toTypedArray(),
        )
    }

    @Test
    fun `v2 payload is inert and a V1 battery report confirms the private channel`() {
        val adapter = EdifierW820NBAdapter()

        val ignored = adapter.receive(hex("AA EC D0 00 00 66"))
        assertEquals(null, ignored.handshake)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)

        val result = adapter.receive(hex("BB 02 D0 35 21 DB"))

        assertEquals(HandshakeResult.Ready, result.handshake)
        assertTrue(result.stateChanged)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertEquals(
            53,
            adapter.runtimeState().features.get<BatteryFeatureState>()?.battery?.overall?.percent,
        )
    }

    @Test
    fun `valid anc report unlocks the verified three-state dialect`() {
        val adapter = EdifierW820NBAdapter()

        val result = adapter.receive(hex("BB 03 CC 02 06 21 AB"))

        assertEquals(HandshakeResult.Ready, result.handshake)
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertFalse(adapter.snapshot().capabilities.windNoiseControl)
        assertEquals(
            setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            adapter.snapshot().supportedNoiseModes,
        )
        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)
    }

    @Test
    fun `write echoes and unrelated reports cannot confirm noise capability`() {
        val adapter = EdifierW820NBAdapter()
        listOf("BB 02 C3 03 21 9C", "BB 03 C1 02 06 21 A0", "BB 02 D8 00 21 AE",
            "BB 02 CC 00 21 A2").forEach { bytes ->
            assertEquals(null, adapter.receive(hex(bytes)).handshake)
            assertFalse(adapter.snapshot().capabilities.noiseControl)
        }
    }

    @Test
    fun `noise mode write uses the V1 set command after confirmation`() {
        val adapter = EdifierW820NBAdapter()
        adapter.receive(hex("BB 03 CC 02 06 21 AB"))

        val control = adapter.executeControl(
            StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY),
        )

        assertTrue(control.accepted)
        assertArrayEquals(
            hex("AA 02 C1 03 21 89"),
            control.commands.single(),
        )
        assertArrayEquals(hex("AA 01 CC 21 90"), control.readback.single())
    }

    @Test
    fun `noise mode write is refused before protocol evidence`() {
        val adapter = EdifierW820NBAdapter()

        val control = adapter.executeControl(
            StandardControlRequest.SetNoiseMode(NoiseMode.ANC),
        )

        assertFalse(control.accepted)
        assertTrue(control.commands.isEmpty())
    }

    private fun identity(name: String): EarbudIdentity = EarbudIdentity(
        deviceName = name,
        standardHeadset = true,
        bluetoothDeviceClass = 0x0418,
    )

    private fun hex(value: String): ByteArray = value
        .trim()
        .split(' ')
        .map { it.toInt(16).toByte() }
        .toByteArray()
}
