package dev.hyperears.runtime

import android.os.IBinder
import dev.hyperears.bridge.ModuleContract.ControlAppRegistration
import dev.hyperears.integration.ControlAppCatalog
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class ControlAppPresenceRegistryTest {
    private val owner = ControlAppCatalog.bose.packageName
    private val changes = mutableListOf<Set<String>>()
    private val queries = mutableListOf<String>()
    private val registry = ControlAppPresenceRegistry(
        onChanged = { changes += it.packagesFor("AA") },
        isUidOwner = { uid, name -> uid == 123 && name == owner },
        sendQuery = { queries += it },
    )

    @Test
    fun samePackageYieldsUntilTheLastProcessExits() {
        val main = ProcessToken()
        val background = ProcessToken()
        val registration = ControlAppRegistration(owner, owner, main.token)
        assertTrue(registry.register(registration, owner, 123))
        assertTrue(registry.register(registration, owner, 123))
        assertEquals(1, main.recipients.size)
        assertTrue(registry.register(ControlAppRegistration(owner, "$owner:ble", background.token), null, 123))
        main.die()
        assertEquals(listOf(setOf(owner)), changes)
        assertEquals(setOf(owner), registry.activePackages())
        background.die()
        assertEquals(listOf(setOf(owner), emptySet()), changes)
        registry.close()
        assertEquals(2, changes.size)
    }

    @Test
    fun unauthenticatedSendersCannotTakeControlAndShutdownUnlinksTokens() {
        val main = ProcessToken()
        val registration = ControlAppRegistration(owner, owner, main.token)
        assertFalse(registry.register(registration, null, -1))
        assertFalse(registry.register(registration, "other", 123))
        assertFalse(registry.register(registration, owner, 999))
        assertTrue(main.recipients.isEmpty())
        assertTrue(changes.isEmpty())
        registry.requestAnnouncements()
        assertEquals(ControlAppCatalog.packageNames.toList(), queries)
        assertTrue(registry.register(registration, owner, -1))
        registry.close()
        assertTrue(main.recipients.isEmpty())
        assertTrue(registry.activePackages().isEmpty())
    }

    @Test
    fun sameProcessChangingDevicesUpdatesOnlyTheMatchingAddress() {
        val process = ProcessToken()
        fun report(revision: Long, address: String) {
            val channels = dev.hyperears.bridge.ModuleContract.ControllerChannels(revision, setOf(address))
            assertTrue(registry.register(ControlAppRegistration(owner, owner, process.token, channels), owner, 123))
        }
        report(1, "AA")
        report(2, "BB")
        report(1, "AA")
        assertEquals(listOf(setOf(owner), emptySet()), changes)
        registry.close()
    }

    private class ProcessToken {
        val recipients = mutableSetOf<IBinder.DeathRecipient>()
        val token = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IBinder::class.java)) { proxy, method, args ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args!![0]
                "linkToDeath" -> { recipients += args!![0] as IBinder.DeathRecipient; null }
                "unlinkToDeath" -> recipients.remove(args!![0])
                else -> error("Unexpected Binder call: $method")
            }
        } as IBinder

        fun die() = recipients.toList().forEach { it.binderDied() }
    }
}
