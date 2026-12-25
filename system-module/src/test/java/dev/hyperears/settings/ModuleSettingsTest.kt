package dev.hyperears.settings

import java.util.HashSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleSettingsTest {
    @Test
    fun vendorApplicationIntegrationIsOptIn() {
        val defaults = ModuleSettings()

        assertEquals(MoreSettingsTarget.SYSTEM_SETTINGS, defaults.moreSettingsTarget)
        assertFalse(defaults.yieldToVendorControlApp)
        assertTrue(defaults.disabledAdapterIds.isEmpty())
    }

    @Test
    fun connectionPresentationDefaultsToSmartAndPreservesExistingSelections() {
        assertEquals(HeadsetConnectionPresentation.SMART, ModuleSettings().headsetConnectionPresentation)
        assertFalse(ModuleSettings().headsetDetailNotification)
        assertEquals(HeadsetConnectionPresentation.SMART, HeadsetConnectionPresentation.fromStoredValue(null))
        assertEquals(HeadsetConnectionPresentation.SMART, HeadsetConnectionPresentation.fromStoredValue("unknown"))
        for (stored in listOf("OFF", "SYSTEM_HINT", "BATTERY_POPUP", "SMART")) {
            assertEquals(stored, HeadsetConnectionPresentation.fromStoredValue(stored).name)
        }
    }

    @Test
    fun moreSettingsTargetRejectsUnknownStoredValues() {
        assertEquals(
            MoreSettingsTarget.VENDOR_APP,
            MoreSettingsTarget.fromStoredValue("VENDOR_APP"),
        )
        assertEquals(null, MoreSettingsTarget.fromStoredValue("vendor"))
        assertEquals(null, MoreSettingsTarget.fromStoredValue(null))
    }

    @Test
    fun legacyVendorBooleanMigratesToTheClosestNavigationTarget() {
        assertEquals(
            MoreSettingsTarget.VENDOR_APP,
            resolveMoreSettingsTarget(storedValue = null, legacyPreferVendorApp = true),
        )
        assertEquals(
            MoreSettingsTarget.SYSTEM_SETTINGS,
            resolveMoreSettingsTarget(storedValue = null, legacyPreferVendorApp = false),
        )
        assertEquals(
            MoreSettingsTarget.HYPEREARS,
            resolveMoreSettingsTarget(
                storedValue = "HYPEREARS",
                legacyPreferVendorApp = true,
            ),
        )
    }

    @Test
    fun remotePreferenceSetsAlwaysUseAPlatformCollection() {
        val empty = emptySet<String>().toRemotePreferencesSet()
        val populated = setOf("vivo-family", "vivo-tws-air3-pro").toRemotePreferencesSet()

        assertEquals(HashSet::class.java, empty.javaClass)
        assertEquals(HashSet::class.java, populated.javaClass)
        assertTrue(empty.isEmpty())
        assertEquals(setOf("vivo-family", "vivo-tws-air3-pro"), populated)
    }
}

/** Minimal in-memory SharedPreferences for JVM unit tests (no Robolectric dependency). */
private class FakePreferences : android.content.SharedPreferences {
    private val values = mutableMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? =
        values[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValue: MutableSet<String>?): MutableSet<String>? =
        (values[key] as? Set<*>)?.mapNotNull { it as? String }?.toMutableSet() ?: defValue
    override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        values[key as String] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = values.containsKey(key)
    override fun edit(): android.content.SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(
        listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(
        listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : android.content.SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var clear = false
        override fun putString(key: String?, value: String?) = apply { pending[key!!] = value }
        override fun putStringSet(key: String?, value: MutableSet<String>?) = apply { pending[key!!] = value }
        override fun putInt(key: String?, value: Int) = apply { pending[key!!] = value }
        override fun putLong(key: String?, value: Long) = apply { pending[key!!] = value }
        override fun putFloat(key: String?, value: Float) = apply { pending[key!!] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { pending[key!!] = value }
        override fun remove(key: String?) = apply { pending.remove(key) }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            if (clear) values.clear()
            values.putAll(pending)
            pending.clear()
            clear = false
            return true
        }
        override fun apply() { commit() }
    }
}
