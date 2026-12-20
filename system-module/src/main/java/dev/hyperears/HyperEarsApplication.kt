package dev.hyperears

import android.app.Application
import android.content.SharedPreferences
import dev.hyperears.integration.EarbudAdapterRegistry
import dev.hyperears.localization.AndroidStrings
import dev.hyperears.localization.appStrings
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.ModuleSettingsStore
import dev.hyperears.settings.SettingsCommit
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Owns the companion application's connection to the official libxposed configuration service. */
class HyperEarsApplication : Application(), XposedServiceHelper.OnServiceListener {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val local by lazy { ModuleSettingsStore.localPreferences(this) }
    private val current by lazy { MutableStateFlow(ModuleSettingsStore.read(local)) }
    internal val settings by lazy { current.asStateFlow() }
    private var service: XposedService? = null
    private var remote: SharedPreferences? = null

    // A multi-key commit can deliver many callbacks. Drain a single signal on the main
    // dispatcher after acknowledgement, always reading the currently bound service.
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        changes.trySend(Unit)
    }

    override fun onCreate() {
        super.onCreate()
        appStrings = AndroidStrings(this)
        applicationScope.launch {
            for (change in changes) {
                val source = remote ?: continue
                if (!ModuleSettingsStore.hasPendingWrite(local)) synchronize(source)
            }
        }
        XposedServiceHelper.registerListener(this)
        applicationScope.launch(Dispatchers.Default) {
            EarbudAdapterRegistry.preloadCatalog()
        }
    }

    internal fun saveSettings(updated: ModuleSettings): SettingsCommit {
        val result = ModuleSettingsStore.save(local, remote, updated)
        current.value = result.settings
        return result.status
    }

    override fun onServiceBind(boundService: XposedService) {
        applicationScope.launch {
            detach()
            service = boundService
            val preferences = runCatching {
                boundService.getRemotePreferences(ModuleSettingsStore.PREFERENCES_GROUP)
            }.getOrNull() ?: return@launch
            remote = preferences
            runCatching { preferences.registerOnSharedPreferenceChangeListener(listener) }
            synchronize(preferences)
        }
    }

    private fun synchronize(preferences: SharedPreferences) {
        runCatching { ModuleSettingsStore.synchronizeRemote(local, preferences) }
            .onSuccess { current.value = it.settings }
    }

    override fun onServiceDied(deadService: XposedService) {
        applicationScope.launch {
            if (service == deadService) detach()
        }
    }

    private fun detach() {
        runCatching { remote?.unregisterOnSharedPreferenceChangeListener(listener) }
        remote = null
        service = null
    }
}
