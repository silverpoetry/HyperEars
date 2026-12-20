package dev.hyperears.settings

import android.content.SharedPreferences
import java.io.Closeable
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Process-local view of the module's RemotePreferences.
 *
 * Each injected process reads exactly the same persisted source and receives settings changes
 * directly from libxposed. No target process needs to wake the companion application.
 */
internal object ModuleSettingsRuntime {
    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<(ModuleSettings) -> Unit>()

    @Volatile
    private var settings = ModuleSettings()

    @Volatile
    var diagnosticSession: Long = 0
        private set

    private var preferences: SharedPreferences? = null
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { source, _ ->
        refresh(source)
    }

    val current: ModuleSettings
        get() = settings

    fun bind(remotePreferences: SharedPreferences) {
        synchronized(lock) {
            if (preferences === remotePreferences) return
            preferences?.unregisterOnSharedPreferenceChangeListener(preferenceListener)
            remotePreferences.registerOnSharedPreferenceChangeListener(preferenceListener)
            preferences = remotePreferences
        }
        refresh(remotePreferences)
    }

    fun observe(listener: (ModuleSettings) -> Unit): Closeable {
        listeners += listener
        listener(current)
        return Closeable { listeners -= listener }
    }

    private fun refresh(source: SharedPreferences) {
        val updated = synchronized(lock) {
            if (preferences !== source) return
            val next = ModuleSettingsStore.read(source)
            if (next == settings) return
            if (next.diagnosticLogging && !settings.diagnosticLogging) diagnosticSession++
            settings = next
            next
        }
        listeners.forEach { listener -> runCatching { listener(updated) } }
    }
}
