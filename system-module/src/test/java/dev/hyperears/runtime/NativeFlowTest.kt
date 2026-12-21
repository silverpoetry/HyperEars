package dev.hyperears.runtime

import android.content.SharedPreferences
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.*
import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.ModuleSettingsStore
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class NativeFlowTest {
    private val audit = mutableListOf<String>()
    private val ledger = NativeTransaction { title, counts -> audit += "$title $counts" }
    private val model = EndlessSummerAdapter()
    private val endpoint = model.transports.single()
    private var link = Any()
    private fun bytes(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private val hello = bytes("ff 04 00 04 00 0a 83 00 00 04 03 01")
    private val page = bytes("ff 04 00 17 00 1d 01 01 00 00 02 01 01 05 01 0d 01 0e 01 0f 01 10 01 13 01 14 01 16 01 20 01")
    private fun current(tier: Int) = bytes("ff 04 00 01 00 1d 41 03") + tier.toByte()
    private fun ack(tier: Int) = bytes("ff 04 00 01 00 1d 41 04") + tier.toByte()
    private fun rx(frame: ByteArray) = ledger.accept(link, model, frame, null)
    private fun connect(tier: Int = 2) {
        assertArrayEquals(Wire.hello(), model.beginHandshake().commands.single())
        assertArrayEquals(Wire.features(), rx(hello).commands.single())
        assertTrue(rx(page).commands.all(ControlledWritePolicy::isRead))
        rx(current(tier))
    }

    private fun select(raw: Int, rev: Long = 1): NativeTransaction.Ticket {
        val target = requireNotNull(NativeSafety.decode(raw))
        val ticket = requireNotNull(ledger.reserve(link, model.runtimeState().noiseMode, target, rev * 1000, rev))
        val command = StandardControlRequest.SetNoiseMode(target)
        val decoded = requireNotNull(ControlRequestTransport.decode(ControlRequestTransport.encode(command)))
        assertTrue(NativeSafety.senderAllowed(ModuleContract.MILINK_PACKAGE, decoded))
        val packet = model.routeCommands(model.executeControl(decoded).commands).single()
        val outbound = ControlledWritePolicy.checkedPacket(model, endpoint.id, packet)
        ledger.authorize(ticket, link, outbound.bytes, true, model.writeTier)
        assertThrows(IllegalArgumentException::class.java) {
            ledger.authorize(ticket, link, outbound.bytes, true, model.writeTier)
        }
        ledger.sent(ticket)
        return ticket
    }

    @Test fun nativeRoundTripWithoutOptimisticProjection() {
        connect()
        listOf(0, 1, 2).forEachIndexed { index, raw ->
            val before = model.confirmedTier
            select(raw, index + 1L)
            assertArrayEquals(Wire.readNoise(), rx(ack(raw)).commands.single())
            assertEquals(before, model.confirmedTier)
            assertTrue(rx(current(raw)).commands.isEmpty())
            assertTrue(audit.last().contains("回读确认"))
            val state = EarbudState(features = model.runtimeState().features)
            assertEquals(raw, MiLinkStateCodec.ancState(state))
        }
        assertTrue(audit.last().contains("3/3/3/4"))
    }

    @Test fun error06AndDuplicateNoticeCannotReplay() {
        connect()
        select(0)
        val notice = bytes("ff 04 00 01 00 1d 40 81 02")
        val result = rx(bytes("ff 04 00 01 00 1d 41 84 06") + notice + notice)
        assertArrayEquals(Wire.readNoise(), result.commands.single())
        assertTrue(rx(current(2)).commands.isEmpty())
        assertTrue(audit.last().contains("失败") && audit.last().contains("设备错误 6"))
        assertEquals(NoiseMode.TRANSPARENCY, model.runtimeState().noiseMode)
        assertNull(ledger.reserve(link, NoiseMode.TRANSPARENCY, NoiseMode.OFF, 3000, 1))
    }

    @Test fun wrongAckAndMismatchedReadAreNotSuccess() {
        connect()
        select(0)
        assertTrue(rx(ack(1)).commands.isEmpty())
        assertTrue(rx(current(0)).commands.isEmpty())
        assertEquals(2, model.confirmedTier)
        rx(ack(0))
        rx(current(4))
        assertTrue(audit.last().contains("回读与目标不符"))
        assertEquals(4, model.confirmedTier)
    }

    @Test fun ackAndReadTimeoutRetireWithoutReplay() {
        connect()
        repeat(2) { n ->
            val old = link
            select(0, n + 1L)
            if (n == 1) rx(ack(0))
            assertEquals(3000L, model.protocolSession.replyDeadlineMs)
            ledger.retire(old, NativeTransaction.Stage.TIMEOUT)
            assertTrue(audit.last().contains("超时"))
            model.resetProtocolSession()
            link = Any()
            connect()
            assertThrows(IllegalStateException::class.java) { ledger.accept(old, model, current(0), null) }
            assertEquals(2, model.confirmedTier)
        }
        assertEquals(2, audit.count { it.contains("已发送") })
    }

    @Test fun officialOwnerInterruptsThenFreshHandshake() {
        connect()
        val t = select(0)
        val owner = ControlAppCatalog.moondrop
        assertEquals(owner, ControlAppCatalog.activeOwner(model.controlApps, setOf(owner.packageName)))
        ledger.retire(link)
        ledger.sent(t)
        assertTrue(audit.last().contains("已取消"))
        model.resetProtocolSession()
        assertNull(model.confirmedTier)
        assertFalse(model.snapshot().capabilities.noiseControl)
        assertNull(ControlAppCatalog.activeOwner(model.controlApps, emptySet()))
        link = Any()
        connect(4)
        assertEquals(4, model.confirmedTier)
        assertEquals(1, audit.count { it.contains("已发送") })
    }

    @Test fun echoAndRapidDuplicatesAreSuppressed() {
        assertNull(NativeSafety.decode(-1))
        assertNull(NativeSafety.decode(3))
        NativeSafety.project { assertFalse(NativeSafety.forward(NoiseMode.ANC, NoiseMode.OFF)) }
        assertFalse(NativeSafety.forward(NoiseMode.WIND, NoiseMode.ANC))
        assertFalse(NativeSafety.forward(NoiseMode.ANC, NoiseMode.ANC))
        connect()
        select(0)
        assertNull(ledger.reserve(link, NoiseMode.TRANSPARENCY, NoiseMode.ANC, 1100, 2))
        rx(ack(0))
        rx(current(0))
        assertNull(ledger.reserve(link, NoiseMode.OFF, NoiseMode.ANC, 1200, 2))
        assertNull(ledger.reserve(link, NoiseMode.OFF, NoiseMode.ANC, 5000, 1))
    }

    @Test fun repeatedRefreshAndGesturePreserveAdaptiveTier() {
        connect(4)
        repeat(2) {
            assertTrue(model.executeControl(StandardControlRequest.Refresh).commands.all(ControlledWritePolicy::isRead))
            rx(current(4))
        }
        val n = bytes("ff 04 00 01 00 1d 40 81 00")
        assertArrayEquals(Wire.readNoise(), rx(n+n).commands.single())
        rx(current(0))
        select(1)
        assertEquals(4, model.writeTier)
        rx(ack(4))
        rx(current(4))
        assertEquals(4, model.confirmedTier)
    }

    @Test fun malformedCapabilitiesAndUnrelatedAdapters() {
        model.beginHandshake()
        rx(hello)
        rx(page.copyOf().also { it[8] = 0x7e })
        assertFalse(model.snapshot().capabilities.noiseControl)
        val other = EarbudIdentity("MOONDROP Pudding", true)
        assertTrue(EarbudAdapterRegistry.resolve(other) is MoondropPuddingAdapter)
        assertNull(ControlledWritePolicy.resolve(other, emptySet(), null))
        assertNull(ControlledWritePolicy.resolve(other.copy(nativeSystemEarbud = true), emptySet(), null))
    }

    @Test fun senderTokenRevisionAndHostRecreation() {
        val request = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
        for (sender in listOf(ModuleContract.MODULE_PACKAGE, ModuleContract.NATIVE_HEADSET_PACKAGE, "fake")) {
            assertFalse(NativeSafety.senderAllowed(sender, request))
        }
        assertFalse(NativeSafety.matches("old", "new", 1, 1))
        assertFalse(NativeSafety.matches("x", "x", 1, 2))
        assertTrue(NativeSafety.matches("new", "new", 2, 2))
        assertFalse(EndlessSummerAdapter().executeControl(request).accepted)
        assertFalse(NativeSafety.forward(null, NoiseMode.ANC))
    }

    @Test fun revokedQueuedWriteAndTwelveRequestLimit() {
        for (n in 1..12) {
            val ticket = requireNotNull(ledger.reserve(link, NoiseMode.ANC, NoiseMode.OFF, 1000L*n, n.toLong()))
            assertThrows(IllegalArgumentException::class.java) {
                ledger.authorize(ticket, link, Wire.select(Wire.Mode.OFF), false, 0)
            }
            ledger.failed(ticket, true)
        }
        assertNull(ledger.reserve(link, NoiseMode.ANC, NoiseMode.OFF, 15000, 13))
        assertThrows(IllegalArgumentException::class.java) {
            ledger.authorize(null, link, Wire.select(Wire.Mode.OFF), true, 0)
        }
    }

    @Test fun bluetoothAndMiLinkRestartDoNotRestoreRetiredSession() {
        connect(3)
        rx(bytes("ff 04 00 06 00 1d 1a 81 01 4f 02 5f 03 36"))
        val address = "00:11:22:33:44:55"
        val state = EarbudState(
            address = address, adapter = model.snapshot(), revision = 12,
            features = model.runtimeState().features,
            lifecycle = DeviceLifecycle(systemProfile = SystemProfileState.CONNECTED,
                privateTransport = PrivateTransportState.CONNECTED,
                protocolHandshake = ProtocolHandshakeState.CONFIRMED),
        )
        assertEquals(listOf(54,79,95,0,0,0), MiLinkStateCodec.batteryLevels(state))
        assertEquals(1, MiLinkStateCodec.ancState(state))
        val cache = dev.hyperears.bridge.DeviceStateRegistry()
        cache.accept(state, "old")
        cache.clear()
        assertNull(cache.currentEntry(address))
        cache.accept(state, "old")
        cache.accept(state.copy(revision = 1), "new")
        assertNull(cache.accept(state.copy(revision = 13), "old"))
        val entry = requireNotNull(cache.currentEntry(address))
        assertEquals("new", entry.sessionToken)
        assertEquals(1L, entry.state.revision)
        assertEquals(3, model.confirmedTier)
    }

    @Test fun persistedDefaultEnableAndEmergencyOff() {
        val values = mutableMapOf<String, Any?>()
        val loader = javaClass.classLoader
        val editor = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences.Editor::class.java)) { proxy, method, args ->
            if (method.name == "commit") true else { values[args[0] as String] = args[1]; proxy }
        }
        val prefs = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "edit" -> editor
                "contains" -> values.containsKey(args[0])
                else -> values[args[0]] ?: args[1]
            }
        } as SharedPreferences
        assertFalse(ModuleSettingsStore.read(prefs).allowModeWrites)
        for (enabled in listOf(true, false)) {
            assertTrue(ModuleSettingsStore.write(prefs, ModuleSettings(allowModeWrites = enabled)))
            assertEquals(enabled, values["allow_mode_writes"])
            assertEquals(enabled, ModuleSettingsStore.read(prefs).allowModeWrites)
        }
    }
}
