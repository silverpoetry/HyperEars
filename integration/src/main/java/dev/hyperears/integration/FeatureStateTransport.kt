package dev.hyperears.integration

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Versioned state envelope shared by the Bluetooth and MiLink processes. */
@Serializable
private data class DeviceFeatureStateEnvelope(
    val schemaVersion: Int,
    val snapshot: DeviceFeatureSnapshot,
)

/**
 * Framework-owned serialization for device feature state.
 *
 * Adapter and card implementations exchange typed [DeviceFeatureState] values only. JSON, Intent
 * extras and process boundaries remain an integration concern owned here.
 */
object FeatureStateTransport {
    private const val SCHEMA_VERSION = 1
    private const val MAX_ENCODED_BYTES = 16 * 1024

    private val json = Json {
        classDiscriminator = "feature"
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = false
    }

    fun encode(snapshot: DeviceFeatureSnapshot): String {
        val encoded = json.encodeToString(
            DeviceFeatureStateEnvelope(
                schemaVersion = SCHEMA_VERSION,
                snapshot = snapshot,
            ),
        )
        require(encoded.toByteArray(Charsets.UTF_8).size <= MAX_ENCODED_BYTES) {
            "Device feature state exceeds the transport payload limit"
        }
        return encoded
    }

    fun decode(encoded: String): DeviceFeatureSnapshot? {
        if (encoded.length > MAX_ENCODED_BYTES || encoded.toByteArray(Charsets.UTF_8).size > MAX_ENCODED_BYTES) return null
        return runCatching { json.decodeFromString<DeviceFeatureStateEnvelope>(encoded) }
            .recoverCatching { readMixedVersion(encoded) }
            .getOrNull()?.takeIf { it.schemaVersion == SCHEMA_VERSION }?.snapshot
    }

    // Only the optional feature list can differ while scoped processes restart. Keep the
    // envelope, known feature payloads and the separate command decoder strictly typed.
    private val knownFeatures by lazy {
        DeviceFeatureState.serializer().descriptor.getElementDescriptor(1).elementNames.toSet()
    }

    private fun readMixedVersion(encoded: String): DeviceFeatureStateEnvelope {
        val root = json.parseToJsonElement(encoded).jsonObject
        val snapshot = root.getValue("snapshot").jsonObject
        val list = snapshot.getValue("values").jsonArray
        val supported = list.filter { item ->
            val feature = item.jsonObject.getValue("feature").jsonPrimitive
            require(feature.isString && feature.content.isNotBlank())
            feature.content in knownFeatures
        }
        require(supported.isNotEmpty() && supported.size < list.size)
        val filtered = JsonObject(snapshot + ("values" to JsonArray(supported)))
        return json.decodeFromJsonElement(JsonObject(root + ("snapshot" to filtered)))
    }
}
