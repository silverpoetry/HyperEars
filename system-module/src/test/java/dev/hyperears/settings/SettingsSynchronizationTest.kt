package dev.hyperears.settings

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class SettingsSynchronizationTest {
    private val local = MemoryPreferences()
    private val remote = MemoryPreferences()

    @Test
    fun failedRemoteCommitKeepsPendingIntentAcrossTwoRebinds() {
        local.entries.putAll(mapOf("remote_migration_complete" to true, "remote_write_pending" to true,
            "retain_case_battery" to true))
        remote.entries["retain_case_battery"] = false
        remote.fail = true
        assertTrue(sync().batteryPresentation.retainCase)
        assertEquals(true, local.entries["remote_write_pending"])
        remote.fail = false
        repeat(2) { assertTrue(sync().batteryPresentation.retainCase) }
        assertEquals(false, local.entries["remote_write_pending"])
        assertEquals(true, remote.entries["retain_case_battery"])
    }

    @Test
    fun offlineEditsAreAtomicAndOnlyTheLatestIsReplayed() {
        val first = ModuleSettings(modulePaused = true)
        val latest = ModuleSettings(diagnosticLogging = true)
        for (choice in listOf(first, latest)) {
            assertEquals(SettingsCommit.PENDING, ModuleSettingsStore.save(local.prefs, null, choice).status)
        }
        assertEquals(2, local.commits)
        repeat(2) { assertEquals(latest, sync()) }
        assertEquals(1, remote.commits)
        assertEquals(latest, ModuleSettingsStore.read(remote.prefs))
    }

    @Test
    fun localFailureDoesNotPublishOrReportSuccess() {
        local.fail = true
        val result = ModuleSettingsStore.save(local.prefs, remote.prefs, ModuleSettings(modulePaused = true))
        assertEquals(SettingsCommit.LOCAL_ERROR, result.status)
        assertEquals(ModuleSettings(), result.settings)
        assertEquals(0, remote.commits)
    }

    @Test
    fun legacyNavigationMigratesOnceAndNewDestinationHasPrecedence() {
        remote.entries["prefer_vendor_control_app"] = true
        assertEquals(MoreSettingsTarget.VENDOR_APP, sync().moreSettingsTarget)
        assertEquals("VENDOR_APP", remote.entries["more_settings_target"])
        remote.entries["more_settings_target"] = "HYPEREARS"
        assertEquals(MoreSettingsTarget.HYPEREARS, sync().moreSettingsTarget)
        assertEquals(1, remote.commits)
    }

    @Test
    fun reconnectDoesNotOverwriteConfiguredRemoteWithFreshLocalDefaults() {
        remote.entries["module_paused"] = true
        assertTrue(sync().modulePaused)
        assertEquals(0, remote.commits)
    }

    @Test
    fun aLateCallbackFromThePreviousBindingCannotRevertActiveSettings() {
        val first = MemoryPreferences()
        val second = MemoryPreferences()
        second.entries["module_paused"] = true
        ModuleSettingsRuntime.bind(first.prefs)
        val delayed = requireNotNull(first.listener)
        ModuleSettingsRuntime.bind(second.prefs)
        assertNull(first.listener)
        delayed.onSharedPreferenceChanged(first.prefs, "module_paused")
        assertTrue(ModuleSettingsRuntime.current.modulePaused)
        second.entries["module_paused"] = false
        second.listener!!.onSharedPreferenceChanged(second.prefs, "module_paused")
        assertFalse(ModuleSettingsRuntime.current.modulePaused)
    }

    @Test
    fun legacySelectionsAndOfflineAppearanceChangesUseOneSettingsTransaction() {
        val address = "AA:BB:CC:DD:EE:01"
        remote.entries["forced_adapter_ids"] = hashSetOf("$address=vivo-tws-air3-pro")
        val previous = sync()
        assertEquals("vivo-tws-air3-pro", previous.device(address).forcedAdapterId)
        val changed = previous.withFinish(address, HeadsetFinish.Custom(0x005afe))
            .withShape(address, dev.hyperears.integration.HeadsetShape.CLIP)
        assertEquals(SettingsCommit.PENDING, ModuleSettingsStore.save(local.prefs, null, changed).status)
        assertEquals(changed, ModuleSettingsStore.read(local.prefs))
        repeat(2) { assertEquals(changed, sync()) }
        assertEquals(changed, ModuleSettingsStore.read(remote.prefs))
        for (key in listOf("forced_adapter_ids", "headset_shapes", "headset_finishes")) {
            assertTrue(key, remote.entries[key] is java.util.HashSet<*>)
        }
        ModuleSettingsStore.save(local.prefs, remote.prefs, previous)
        assertEquals(previous, sync())
        assertEquals(emptySet<String>(), remote.entries["headset_finishes"])
        assertEquals(emptySet<String>(), remote.entries["headset_shapes"])
    }

    private fun sync() = ModuleSettingsStore.synchronizeRemote(local.prefs, remote.prefs).settings

    private class MemoryPreferences {
        val entries = mutableMapOf<String, Any?>()
        var fail = false
        var commits = 0
        var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

        val prefs = proxy<SharedPreferences> { _, method, args ->
            when (method) {
                "registerOnSharedPreferenceChangeListener" -> {
                    listener = args[0] as SharedPreferences.OnSharedPreferenceChangeListener
                    null
                }
                "unregisterOnSharedPreferenceChangeListener" -> {
                    assertSame(listener, args[0])
                    listener = null
                    null
                }
                "contains" -> entries.containsKey(args[0])
                "edit" -> editor()
                else -> entries.getOrDefault(args[0], args[1])
            }
        }

        private fun editor(): SharedPreferences.Editor {
            val writes = mutableMapOf<String, Any?>()
            return proxy { editor, method, args ->
                if (method == "commit") {
                    commits++
                    if (!fail) entries.putAll(writes)
                    !fail
                } else {
                    writes[args[0] as String] = args[1]
                    editor
                }
            }
        }

        private inline fun <reified T> proxy(crossinline invoke: (Any, String, Array<out Any?>) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args ->
                invoke(self, method.name, args ?: emptyArray())
            } as T
    }
}
