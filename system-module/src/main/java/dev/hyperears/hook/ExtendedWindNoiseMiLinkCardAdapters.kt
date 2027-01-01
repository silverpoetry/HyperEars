package dev.hyperears.hook

import dev.hyperears.integration.NiceHckYuanDaoOrigAdapter
import dev.hyperears.integration.RoseBudsFeelMk2Adapter
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.ControlRequest
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.RoseCambrianAdapter
import dev.hyperears.integration.RoseCambrianGameModeFeatureState
import dev.hyperears.integration.RoseCambrianSetGameModeRequest
import dev.hyperears.integration.StandardControlRequest
import dev.hyperears.integration.RoseEarfreeI5Adapter
import dev.hyperears.integration.RoseLuliXAdapter
import dev.hyperears.localization.cardText

/** Model-owned registrations reusing the same native MiLink wind-noise accessory contract. */
internal object RoseLuliXMiLinkCardAdapter : WindNoiseToggleMiLinkCardAdapter(
    presentationId = RoseLuliXAdapter.PRESENTATION_ID,
    modelLabel = "ROSE Ceramics X (Luli X)",
)

internal object RoseEarfreeI5MiLinkCardAdapter : WindNoiseToggleMiLinkCardAdapter(
    presentationId = RoseEarfreeI5Adapter.PRESENTATION_ID,
    modelLabel = "ROSE EARFREE protocol family",
)

internal object RoseBudsFeelMk2MiLinkCardAdapter : WindNoiseToggleMiLinkCardAdapter(
    presentationId = RoseBudsFeelMk2Adapter.PRESENTATION_ID,
    modelLabel = "ROSE BudsFeel protocol family",
)

internal object RoseCambrianMiLinkCardAdapter : NativeAncToggleMiLinkCardAdapter(
    presentationId = RoseCambrianAdapter.PRESENTATION_ID,
    modelLabel = "ROSE CAMBRIAN",
    toggles = listOf(RoseCambrianWindNoiseToggleSpec, RoseCambrianGameModeToggleSpec),
)

internal object RoseCambrianWindNoiseToggleSpec : MiLinkToggleSpec {
    override val label: String get() = cardText("wind_noise_reduction")
    override val restoreUntilReported: Boolean get() = false

    override fun render(state: EarbudState): MiLinkToggleState {
        val value = WindNoiseToggleControlPolicy.render(state)
        return MiLinkToggleState(
            checked = value.checked,
            enabled = value.enabled,
            available = state.adapter?.capabilities?.windNoiseControl == true,
        )
    }

    override fun request(state: EarbudState, checked: Boolean): ControlRequest? =
        WindNoiseToggleControlPolicy.request(state, checked)?.let(StandardControlRequest::SetNoiseMode)
}

internal object RoseCambrianGameModeToggleSpec : MiLinkToggleSpec {
    override val label: String get() = cardText("game_mode")
    override val restoreUntilReported: Boolean get() = false

    override fun render(state: EarbudState): MiLinkToggleState {
        val feature = state.features.get<RoseCambrianGameModeFeatureState>()
        return MiLinkToggleState(
            checked = feature?.enabled == true,
            enabled = state.sessionActive && state.privateChannelConnected && state.handshakeAccepted &&
                state.lifecycle.controlOwnership == ControlOwnership.MODULE && feature != null,
            available = feature != null,
        )
    }

    override fun request(state: EarbudState, checked: Boolean): ControlRequest? =
        render(state).let { current ->
            if (current.enabled && current.checked != checked) {
                RoseCambrianSetGameModeRequest(checked)
            } else {
                null
            }
        }
}

internal object NiceHckOrigMiLinkCardAdapter : WindNoiseToggleMiLinkCardAdapter(
    presentationId = NiceHckYuanDaoOrigAdapter.PRESENTATION_ID,
    modelLabel = "NiceHCK YuanDao OriG in",
)
