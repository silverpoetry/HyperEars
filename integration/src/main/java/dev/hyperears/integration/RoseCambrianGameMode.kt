package dev.hyperears.integration

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Low-latency game mode reported by ROSE CAMBRIAN on field 0x0E. */
@Serializable
@SerialName("rose_cambrian.game_mode")
data class RoseCambrianGameModeFeatureState(
    val enabled: Boolean,
) : DeviceFeatureState {
    @Transient
    override val featureId: String = FEATURE_ID

    companion object {
        const val FEATURE_ID = "rose_cambrian.game_mode"
    }
}

@Serializable
@SerialName("rose_cambrian.set_game_mode")
data class RoseCambrianSetGameModeRequest(
    val enabled: Boolean,
) : RoseCambrianControlRequest
