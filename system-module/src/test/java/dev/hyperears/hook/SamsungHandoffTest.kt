package dev.hyperears.hook

import dev.hyperears.integration.ControlAppCatalog
import dev.hyperears.integration.SamsungBuds2ProAdapter
import dev.hyperears.runtime.ControllerPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungHandoffTest {
    @Test fun onlyConnectedOrConnectingSocketsOwnTheDevice() {
        val sockets = SamsungSockets<Any>()
        val socket = Any()
        assertNull(sockets.begin(socket))
        sockets.track(socket, "aa")
        assertNull(sockets.release(socket))
        val first = requireNotNull(sockets.begin(socket))
        assertEquals(setOf("AA"), first.addresses)
        assertNull(sockets.begin(socket))
        val failure = requireNotNull(sockets.release(socket))
        assertTrue(failure.addresses.isEmpty())
        assertTrue(failure.revision > first.revision)
        assertNull(sockets.release(socket))
        assertTrue(requireNotNull(sockets.begin(socket)).revision > failure.revision)
    }

    @Test fun delayedClaimCannotUndoCloseOrNewConnection() {
        val sockets = SamsungSockets<Any>()
        val socket = Any()
        sockets.track(socket, "AA")
        val first = requireNotNull(sockets.begin(socket))
        val closed = requireNotNull(sockets.release(socket))
        val next = requireNotNull(sockets.begin(socket))
        assertTrue(first.supersedes(null))
        assertFalse(first.supersedes(closed))
        assertFalse(closed.supersedes(next))
        assertFalse(next.supersedes(next))
        assertTrue(next.supersedes(closed))
    }

    @Test fun onlyLastCloseReleasesTheAddress() {
        val sockets = SamsungSockets<Any>()
        val a = Any()
        val b = Any()
        val c = Any()
        sockets.track(a, "AA")
        sockets.track(b, "AA")
        sockets.track(c, "BB")
        listOf(a, b, c).forEach { sockets.begin(it) }
        assertEquals(setOf("AA", "BB"), sockets.release(a)?.addresses)
        assertEquals(setOf("BB"), sockets.release(b)?.addresses)
        assertEquals(emptySet<String>(), sockets.release(c)?.addresses)
    }

    @Test fun cachedSamsungProcessesDoNotBlockOtherDevicesOrRecovery() {
        val apps = SamsungBuds2ProAdapter().controlApps
        val launcher = ControlAppCatalog.galaxyWearable.packageName
        val plugin = ControlAppCatalog.galaxyBuds2ProManager
        val sony = ControlAppCatalog.sonySoundConnect.packageName
        val presence = ControllerPresence(listOf(launcher to emptySet(), plugin.packageName to setOf("AA"),
            plugin.packageName to emptySet(), sony to null))
        assertEquals(plugin, ControlAppCatalog.activeOwner(apps, presence.packagesFor("aa")))
        assertEquals(setOf(sony), presence.packagesFor("BB"))
        assertNull(ControlAppCatalog.activeOwner(apps, presence.packagesFor("BB")))
    }
    @Test fun onlySamsungControllersParticipate() {
        SamsungBuds2ProAdapter().controlApps.forEach { assertTrue(SamsungHandoff.isController(it)) }
        assertFalse(SamsungHandoff.isController(ControlAppCatalog.sonySoundConnect))
    }

    @Test fun acceptsOnlyBudsAndLegacySerialServices() {
        assertTrue(SamsungHandoff.isBudsService(UUID.fromString(SamsungBuds2ProAdapter.BUDS2_PRO_UUID)))
        assertTrue(SamsungHandoff.isBudsService(UUID.fromString(SamsungBuds2ProAdapter.STANDARD_SPP_UUID)))
        assertFalse(SamsungHandoff.isBudsService(UUID(0, 0)))
        assertFalse(SamsungHandoff.isBudsService(null))
    }
}
