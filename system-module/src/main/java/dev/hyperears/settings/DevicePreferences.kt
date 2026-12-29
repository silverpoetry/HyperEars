package dev.hyperears.settings

import dev.hyperears.integration.AdapterResolution
import dev.hyperears.integration.AdapterSnapshot
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.integration.HeadsetShape

sealed interface HeadsetFinish {
    val swatch: Int
    val storageKey: String

    enum class Preset(override val swatch: Int) : HeadsetFinish {
        PEARL(0xffe6e8ed.toInt()),
        GRAPHITE(0xff464951.toInt()),
        SAND(0xffd5bda3.toInt()),
        BLUE(0xff7897bd.toInt()),
        LILAC(0xffb5a3d8.toInt());

        override val storageKey get() = name
    }

    data class Custom(val rgb: Int) : HeadsetFinish {
        init {
            require(rgb in 0..0xffffff)
        }

        override val swatch get() = rgb or 0xff000000.toInt()
        override val storageKey = "#" + rgb.toString(16).padStart(6, '0').uppercase()
    }

    companion object {
        private val hex = Regex("#[0-9A-Fa-f]{6}")

        fun fromStorage(key: String): HeadsetFinish? =
            if (hex.matches(key)) Custom(key.substring(1).toInt(16))
            else Preset.entries.find { it.name == key }
    }
}

data class HeadsetAppearance(val artwork: HeadsetArtwork, val finish: HeadsetFinish)

/** Only the adapter ID participates in selection. Reconnecting and renaming preserve the finish. */
data class DevicePreferences(
    val forcedAdapterId: String? = null,
    val shapeOverride: HeadsetShape? = null,
    val finish: HeadsetFinish = HeadsetFinish.Preset.PEARL,
) {
    fun canChooseShape(adapter: AdapterSnapshot): Boolean = when (adapter.resolution) {
        AdapterResolution.STANDARD, AdapterResolution.FAMILY_MATCH -> true
        AdapterResolution.EXACT_MATCH, AdapterResolution.PROTOCOL_CONFIRMED -> forcedAdapterId == adapter.id
    }

    fun appearance(adapter: AdapterSnapshot): HeadsetAppearance {
        val artwork = if (shapeOverride != null && canChooseShape(adapter)) shapeOverride.artwork else adapter.artwork
        return HeadsetAppearance(artwork, finish)
    }

    companion object {
        val DEFAULT = DevicePreferences()
    }
}

internal fun ModuleSettings.device(address: String) = devices[address.uppercase()] ?: DevicePreferences.DEFAULT

private inline fun ModuleSettings.updateDevice(
    address: String,
    update: DevicePreferences.() -> DevicePreferences,
): ModuleSettings {
    val key = deviceAddressKey(address) ?: return this
    val current = devices[key] ?: DevicePreferences.DEFAULT
    val next = current.update()
    if (current == next) return this
    return copy(devices = if (next == DevicePreferences.DEFAULT) devices - key else devices + (key to next))
}

internal fun ModuleSettings.withForcedAdapter(address: String, adapterId: String?): ModuleSettings =
    updateDevice(address) {
        if (forcedAdapterId == adapterId || (adapterId != null && !DevicePreferenceEntries.isAdapterId(adapterId))) this
        else copy(forcedAdapterId = adapterId, shapeOverride = null)
    }

internal fun ModuleSettings.withFinish(address: String, finish: HeadsetFinish): ModuleSettings =
    updateDevice(address) { copy(finish = finish) }

internal fun ModuleSettings.withShape(address: String, shape: HeadsetShape?): ModuleSettings =
    updateDevice(address) { copy(shapeOverride = shape) }

private val addressPattern = Regex("(?:[0-9A-F]{2}:){5}[0-9A-F]{2}")
internal fun deviceAddressKey(value: String): String? = value.uppercase().takeIf(addressPattern::matches)

/** Keep the original forced_adapter_ids wire format. A bad field cannot discard another preference. */
internal object DevicePreferenceEntries {
    private val adapterPattern = Regex("[a-z0-9][a-z0-9._-]*")
    fun isAdapterId(id: String) = adapterPattern.matches(id)

    private inline fun <T : Any> parse(records: Set<String>, decode: (String) -> T?): Map<String, T> {
        val values = mutableMapOf<String, T>()
        val conflicts = mutableSetOf<String>()
        for (record in records) {
            val key = deviceAddressKey(record.substringBefore('=')) ?: continue
            val value = decode(record.substringAfter('=', "")) ?: continue
            val previous = values.put(key, value)
            if (previous != null && previous != value) conflicts += key
        }
        values.keys.removeAll(conflicts)
        return values
    }

    fun read(forced: Set<String>, shapes: Set<String>, finishes: Set<String>): Map<String, DevicePreferences> {
        val adapters = parse(forced) { it.takeIf(::isAdapterId) }
        val models = parse(shapes) { value -> HeadsetShape.entries.find { it.name == value } }
        val colors = parse(finishes, HeadsetFinish::fromStorage)
        return buildMap {
            for (key in adapters.keys + models.keys + colors.keys) {
                val value = DevicePreferences(adapters[key], models[key], colors[key] ?: HeadsetFinish.Preset.PEARL)
                if (value != DevicePreferences.DEFAULT) put(key, value)
            }
        }
    }

    fun write(devices: Map<String, DevicePreferences>, field: (DevicePreferences) -> String?): Set<String> =
        devices.mapNotNullTo(HashSet()) { (address, prefs) ->
            val key = deviceAddressKey(address) ?: return@mapNotNullTo null
            field(prefs)?.let { "$key=$it" }
        }
}
