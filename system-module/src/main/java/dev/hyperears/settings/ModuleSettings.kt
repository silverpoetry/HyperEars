package dev.hyperears.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import java.util.HashSet

/** Shared destination for headset card settings, battery notifications and connection windows. */
enum class MoreSettingsTarget {
    SYSTEM_SETTINGS,
    VENDOR_APP,
    HYPEREARS,
    ;

    companion object {
        fun fromStoredValue(value: String?): MoreSettingsTarget? =
            entries.firstOrNull { it.name == value }
    }
}

enum class HeadsetConnectionPresentation(@StringRes private val titleRes: Int) {
    SMART(R.string.smart),
    BATTERY_POPUP(R.string.popup_only),
    SYSTEM_HINT(R.string.super_island_only),
    OFF(R.string.off),
    ;

    val title: String get() = localizedText(titleRes)
    companion object {
        // Persist names, not menu positions: existing explicit selections survive upgrades.
        fun fromStoredValue(value: String?): HeadsetConnectionPresentation =
            entries.firstOrNull { it.name == value } ?: SMART
    }
}

/** User-controlled integration, navigation and diagnostics policy. */
data class ModuleSettings(
    val moreSettingsTarget: MoreSettingsTarget = MoreSettingsTarget.SYSTEM_SETTINGS,
    val yieldToVendorControlApp: Boolean = false,
    val modulePaused: Boolean = false,
    val diagnosticLogging: Boolean = false,
    val disabledAdapterIds: Set<String> = emptySet(),
    val devices: Map<String, DevicePreferences> = emptyMap(),
    val headsetConnectionPresentation: HeadsetConnectionPresentation = HeadsetConnectionPresentation.SMART,
    val headsetDetailNotification: Boolean = false,
    val batteryPresentation: BatteryPresentationSettings = BatteryPresentationSettings(),
) {
    val forcedAdapterIds: Map<String, String> = buildMap {
        devices.forEach { (key, device) -> device.forcedAdapterId?.let { put(key, it) } }
    }
}

enum class BatteryReminderThreshold(val percent: Int?) {
    OFF(null),
    TEN(10),
    TWENTY(20),
    THIRTY(30),
    ;

    val title: String get() = percent?.let { "$it%" } ?: localizedText(R.string.off)

    companion object {
        fun fromStoredValue(value: Int): BatteryReminderThreshold =
            entries.firstOrNull { it.percent == value } ?: OFF
    }
}

data class BatteryPresentationSettings(
    val retainCase: Boolean = false,
    val headsetLow: BatteryReminderThreshold = BatteryReminderThreshold.OFF,
    val caseLow: BatteryReminderThreshold = BatteryReminderThreshold.OFF,
) {
    val remindersEnabled: Boolean get() = headsetLow.percent != null || caseLow.percent != null
}

internal enum class SettingsCommit { SYNCED, PENDING, LOCAL_ERROR }

internal data class SettingsResult(val settings: ModuleSettings, val status: SettingsCommit)

/** Persist the latest user choice and its retry marker in the same local transaction. */
@SuppressLint("ApplySharedPref", "UseKtx")
object ModuleSettingsStore {
    const val PREFERENCES_GROUP = "hyper_ears_settings"

    private const val MORE_SETTINGS_TARGET = "more_settings_target"
    private const val LEGACY_PREFER_VENDOR_CONTROL_APP = "prefer_vendor_control_app"
    private const val YIELD_TO_VENDOR_CONTROL_APP = "yield_to_vendor_control_app"
    private const val MODULE_PAUSED = "module_paused"
    private const val DIAGNOSTIC_LOGGING = "diagnostic_logging"
    private const val DISABLED_ADAPTER_IDS = "disabled_adapter_ids"
    private const val HEADSET_SHAPES = "headset_shapes"
    private const val HEADSET_FINISHES = "headset_finishes"
    private const val FORCED_ADAPTER_IDS = "forced_adapter_ids"
    private const val HEADSET_CONNECTION_PRESENTATION = "headset_connection_presentation"
    private const val HEADSET_DETAIL_NOTIFICATION = "headset_detail_notification"
    private const val RETAIN_CASE_BATTERY = "retain_case_battery"
    private const val HEADSET_LOW_BATTERY = "headset_low_battery"
    private const val CASE_LOW_BATTERY = "case_low_battery"
    private const val REMOTE_MIGRATION_COMPLETE = "remote_migration_complete"
    private const val REMOTE_WRITE_PENDING = "remote_write_pending"

    fun read(preferences: SharedPreferences): ModuleSettings = ModuleSettings(
        moreSettingsTarget = readMoreSettingsTarget(preferences),
        yieldToVendorControlApp = preferences.getBoolean(YIELD_TO_VENDOR_CONTROL_APP, false),
        modulePaused = preferences.getBoolean(MODULE_PAUSED, false),
        diagnosticLogging = preferences.getBoolean(DIAGNOSTIC_LOGGING, false),
        headsetConnectionPresentation = HeadsetConnectionPresentation.fromStoredValue(
            preferences.getString(HEADSET_CONNECTION_PRESENTATION, null),
        ),
        headsetDetailNotification = preferences.getBoolean(HEADSET_DETAIL_NOTIFICATION, false),
        batteryPresentation = BatteryPresentationSettings(
            retainCase = preferences.getBoolean(RETAIN_CASE_BATTERY, false),
            headsetLow = BatteryReminderThreshold.fromStoredValue(preferences.getInt(HEADSET_LOW_BATTERY, 0)),
            caseLow = BatteryReminderThreshold.fromStoredValue(preferences.getInt(CASE_LOW_BATTERY, 0)),
        ),
        disabledAdapterIds = preferences
            .getStringSet(DISABLED_ADAPTER_IDS, emptySet())
            .orEmpty()
            .toSet(),
        devices = DevicePreferenceEntries.read(
            preferences.getStringSet(FORCED_ADAPTER_IDS, emptySet()).orEmpty(),
            preferences.getStringSet(HEADSET_SHAPES, emptySet()).orEmpty(),
            preferences.getStringSet(HEADSET_FINISHES, emptySet()).orEmpty(),
        ),
    )

    private fun edit(preferences: SharedPreferences, settings: ModuleSettings): SharedPreferences.Editor =
        preferences.edit()
            .putString(MORE_SETTINGS_TARGET, settings.moreSettingsTarget.name)
            // Keep the former boolean synchronized so a temporary downgrade retains the closest
            // representable behavior. HYPEREARS degrades to the legacy system-settings path.
            .putBoolean(
                LEGACY_PREFER_VENDOR_CONTROL_APP,
                settings.moreSettingsTarget == MoreSettingsTarget.VENDOR_APP,
            )
            .putBoolean(YIELD_TO_VENDOR_CONTROL_APP, settings.yieldToVendorControlApp)
            .putBoolean(MODULE_PAUSED, settings.modulePaused)
            .putBoolean(DIAGNOSTIC_LOGGING, settings.diagnosticLogging)
            .putString(HEADSET_CONNECTION_PRESENTATION, settings.headsetConnectionPresentation.name)
            .putBoolean(HEADSET_DETAIL_NOTIFICATION, settings.headsetDetailNotification)
            .putBoolean(RETAIN_CASE_BATTERY, settings.batteryPresentation.retainCase)
            .putInt(HEADSET_LOW_BATTERY, settings.batteryPresentation.headsetLow.percent ?: 0)
            .putInt(CASE_LOW_BATTERY, settings.batteryPresentation.caseLow.percent ?: 0)
            .putStringSet(DISABLED_ADAPTER_IDS, settings.disabledAdapterIds.toRemotePreferencesSet())
            .putStringSet(FORCED_ADAPTER_IDS, DevicePreferenceEntries.write(settings.devices) {
                it.forcedAdapterId?.takeIf(DevicePreferenceEntries::isAdapterId)
            })
            .putStringSet(HEADSET_SHAPES, DevicePreferenceEntries.write(settings.devices) { it.shapeOverride?.name })
            .putStringSet(HEADSET_FINISHES, DevicePreferenceEntries.write(settings.devices) {
                it.finish.takeUnless { color -> color == HeadsetFinish.Preset.PEARL }?.storageKey
            })

    fun readLocal(context: Context): ModuleSettings = read(localPreferences(context))

    internal fun hasPendingWrite(local: SharedPreferences): Boolean = local.getBoolean(REMOTE_WRITE_PENDING, false)

    internal fun save(local: SharedPreferences, remote: SharedPreferences?, updated: ModuleSettings): SettingsResult {
        val previous = read(local)
        if (!edit(local, updated).putBoolean(REMOTE_WRITE_PENDING, true).commit()) {
            return SettingsResult(previous, SettingsCommit.LOCAL_ERROR)
        }
        return publish(local, remote, updated)
    }

    private fun publish(local: SharedPreferences, remote: SharedPreferences?, value: ModuleSettings): SettingsResult {
        val written = remote != null && runCatching { edit(remote, value).commit() }.getOrDefault(false)
        if (!written) return SettingsResult(value, SettingsCommit.PENDING)
        val acknowledged = local.edit()
            .putBoolean(REMOTE_WRITE_PENDING, false)
            .putBoolean(REMOTE_MIGRATION_COMPLETE, true)
            .commit()
        return SettingsResult(value, if (acknowledged) SettingsCommit.SYNCED else SettingsCommit.LOCAL_ERROR)
    }

    internal fun synchronizeRemote(local: SharedPreferences, remote: SharedPreferences): SettingsResult {
        val cached = read(local)
        if (hasPendingWrite(local)) return publish(local, remote, cached)
        // A populated remote may predate a reinstall. A pending local edit always wins above.
        if (PREFERENCE_KEYS.none(remote::contains)) return save(local, remote, cached)
        val live = read(remote)
        if (!remote.contains(MORE_SETTINGS_TARGET) && remote.contains(LEGACY_PREFER_VENDOR_CONTROL_APP)) {
            return save(local, remote, live)
        }
        if (cached == live && local.getBoolean(REMOTE_MIGRATION_COMPLETE, false)) {
            return SettingsResult(live, SettingsCommit.SYNCED)
        }
        val mirrored = edit(local, live)
            .putBoolean(REMOTE_MIGRATION_COMPLETE, true)
            .putBoolean(REMOTE_WRITE_PENDING, false)
            .commit()
        return SettingsResult(live, if (mirrored) SettingsCommit.SYNCED else SettingsCommit.LOCAL_ERROR)
    }

    internal fun localPreferences(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFERENCES_GROUP, Context.MODE_PRIVATE)

    private fun readMoreSettingsTarget(preferences: SharedPreferences): MoreSettingsTarget {
        val stored = runCatching { preferences.getString(MORE_SETTINGS_TARGET, null) }.getOrNull()
        val legacyPreference = if (preferences.contains(LEGACY_PREFER_VENDOR_CONTROL_APP)) {
            preferences.getBoolean(LEGACY_PREFER_VENDOR_CONTROL_APP, false)
        } else {
            null
        }
        return resolveMoreSettingsTarget(stored, legacyPreference)
    }

    private val PREFERENCE_KEYS = setOf(
        MORE_SETTINGS_TARGET,
        LEGACY_PREFER_VENDOR_CONTROL_APP,
        YIELD_TO_VENDOR_CONTROL_APP,
        MODULE_PAUSED,
        DIAGNOSTIC_LOGGING,
        DISABLED_ADAPTER_IDS,
        FORCED_ADAPTER_IDS,
        HEADSET_SHAPES,
        HEADSET_FINISHES,
        HEADSET_CONNECTION_PRESENTATION,
        HEADSET_DETAIL_NOTIFICATION,
        RETAIN_CASE_BATTERY,
        HEADSET_LOW_BATTERY,
        CASE_LOW_BATTERY,
    )
}

internal fun resolveMoreSettingsTarget(
    storedValue: String?,
    legacyPreferVendorApp: Boolean?,
): MoreSettingsTarget = MoreSettingsTarget.fromStoredValue(storedValue)
    ?: if (legacyPreferVendorApp == true) {
        MoreSettingsTarget.VENDOR_APP
    } else {
        MoreSettingsTarget.SYSTEM_SETTINGS
    }

/**
 * RemotePreferences serializes values in the module process and deserializes them in the LSPosed
 * daemon. Copy sets to a Java platform collection so an empty Kotlin singleton never crosses that
 * process boundary and requires the daemon to load Kotlin runtime classes.
 */
internal fun Set<String>.toRemotePreferencesSet(): HashSet<String> = HashSet(this)
