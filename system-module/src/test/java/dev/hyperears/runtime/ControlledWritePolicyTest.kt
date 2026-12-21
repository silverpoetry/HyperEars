package dev.hyperears.runtime

import dev.hyperears.integration.*
import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import org.junit.Assert.*
import org.junit.Test

class ControlledWritePolicyTest {
    private val adapter = EndlessSummerAdapter()
    private val spec = adapter.transports.single()
    private val identity = EarbudIdentity("ENDLESS SUMMER", true, serviceUuids = setOf(spec.uuid))
    private val reads = listOf(Wire.hello(), Wire.features(), Wire.readNoise(), Wire.readBattery())
    private val writes = listOf(
        Wire.Mode.OFF to bytes("ff 04 00 01 00 1d 40 04 00"),
        Wire.Mode.BASIC to bytes("ff 04 00 01 00 1d 40 04 01"),
        Wire.Mode.TRANSPARENCY to bytes("ff 04 00 01 00 1d 40 04 02"),
        Wire.Mode.ADAPTIVE to bytes("ff 04 00 01 00 1d 40 04 04"),
    )

    @Test fun onlyExactTargetAndService() {
        assertNotNull(ControlledWritePolicy.resolve(identity, emptySet(), null))
        assertNull(ControlledWritePolicy.resolve(identity, setOf(adapter.id), null))
        assertNull(ControlledWritePolicy.resolve(identity, emptySet(), adapter.id))
        assertNull(ControlledWritePolicy.resolve(identity.copy(deviceName = "MOONDROP Pudding"), emptySet(), null))
        assertNull(ControlledWritePolicy.resolve(identity.copy(nativeSystemEarbud = true), emptySet(), null))
        assertNull(ControlledWritePolicy.resolve(identity.copy(serviceUuids = emptySet()), emptySet(), null))
        assertEquals(spec, ControlledWritePolicy.checkedEndpoint(spec))
        assertThrows(IllegalArgumentException::class.java) { ControlledWritePolicy.checkedEndpoint(spec.copy(uuid = "invalid")) }
        assertThrows(IllegalArgumentException::class.java) { ControlledWritePolicy.checkedEndpoint(spec.copy(id = "other")) }
    }

    @Test fun onlyRefreshAndThreeHostNoiseModesArePermitted() {
        assertTrue(ControlledWritePolicy.permits(StandardControlRequest.Refresh))
        val allowedModes = setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY)
        assertEquals(allowedModes, ControlledWritePolicy.writableModes)
        for (mode in NoiseMode.entries) {
            assertEquals(mode in allowedModes, ControlledWritePolicy.permits(StandardControlRequest.SetNoiseMode(mode)))
        }
        assertFalse(ControlledWritePolicy.permits(SamsungControlRequest.SetTouchpadLock(true)))
    }

    @Test fun allowlistedWritesMatchEncoderAndAreWholeFramesOnly() {
        for ((mode, expected) in writes) {
            val wire = Wire.select(mode)
            assertArrayEquals(expected, wire)
            val original = wire.copyOf()
            val allowed = ControlledWritePolicy.checkedPacket(adapter, spec.id, ProtocolPacket(original))
            original.fill(0)
            assertArrayEquals(expected, allowed.bytes)
        }
        // WIND stays readable from the device but must not be host-writable in the first probe.
        reject(Wire.select(Wire.Mode.WIND))

        for ((_, frame) in writes) {
            reject(frame + Wire.select(Wire.Mode.OFF))
            reject(frame + frame)
            for (size in frame.indices) reject(frame.copyOf(size))
            for (i in frame.indices) for (bit in 0..7) {
                val changed = frame.copyOf()
                changed[i] = (changed[i].toInt() xor (1 shl bit)).toByte()
                val stillAllowed = (reads + writes.map { it.second }).any { it.contentEquals(changed) }
                if (!stillAllowed) reject(changed)
            }
        }
    }

    @Test fun readsRemainExactAndUnrouted() {
        for (bytes in reads) {
            val original = bytes.copyOf()
            val allowed = ControlledWritePolicy.checkedPacket(adapter, spec.id, ProtocolPacket(original))
            original.fill(0)
            assertArrayEquals(bytes, allowed.bytes)
            reject(bytes + Wire.select(Wire.Mode.ADAPTIVE))
            reject(bytes + bytes)
            for (size in bytes.indices) reject(bytes.copyOf(size))
            for (i in bytes.indices) for (bit in 0..7) {
                val changed = bytes.copyOf()
                changed[i] = (changed[i].toInt() xor (1 shl bit)).toByte()
                val stillAllowed = (reads + writes.map { it.second }).any { it.contentEquals(changed) }
                if (!stillAllowed) reject(changed)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ControlledWritePolicy.checkedPacket(StandardEarbudAdapter(), spec.id, ProtocolPacket(Wire.hello()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ControlledWritePolicy.checkedPacket(adapter, spec.id, ProtocolPacket(Wire.select(Wire.Mode.OFF)).copy(route = "secondary"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ControlledWritePolicy.checkedBytes("other", Wire.select(Wire.Mode.OFF))
        }
    }

    private fun reject(bytes: ByteArray) {
        assertThrows(IllegalArgumentException::class.java) { ControlledWritePolicy.checkedBytes(spec.id, bytes) }
    }

    private fun bytes(text: String): ByteArray =
        text.split(" ").map { it.toInt(16).toByte() }.toByteArray()
}
