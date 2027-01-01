package dev.hyperears.integration

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Transparency effect levels reported by ROSE CAMBRIAN on field 0x2D. */
@Serializable
enum class RoseCambrianTransparencyLevel(val wireValue: Int) {
    @SerialName("standard")
    STANDARD(0x02),

    @SerialName("voice")
    VOICE(0x03),

    @SerialName("comfort")
    COMFORT(0x01),
}

/** Present only after a valid 0x2D transparency report from the headset. */
@Serializable
@SerialName("rose_cambrian.transparency_level")
data class RoseCambrianTransparencyFeatureState(
    val level: RoseCambrianTransparencyLevel,
) : DeviceFeatureState {
    @Transient
    override val featureId: String = FEATURE_ID

    companion object {
        const val FEATURE_ID = "rose_cambrian.transparency_level"
    }
}

@Serializable
sealed interface RoseCambrianControlRequest : ControlRequest {
    @Serializable
    @SerialName("rose_cambrian.set_transparency_level")
    data class SetTransparencyLevel(
        val level: RoseCambrianTransparencyLevel,
    ) : RoseCambrianControlRequest
}
