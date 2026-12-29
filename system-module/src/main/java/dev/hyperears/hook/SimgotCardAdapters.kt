package dev.hyperears.hook

import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.SimgotControlRequest
import dev.hyperears.integration.SimgotEh500Adapter
import dev.hyperears.integration.SimgotFld200Adapter
import dev.hyperears.integration.SimgotGameModeFeatureState
import dev.hyperears.localization.cardText

internal object SimgotFld200CardAdapter : NativeGameModeCardAdapter(
    SimgotFld200Adapter.PRESENTATION_ID, SimgotGameModeToggleSpec,
)

internal object SimgotEh500CardAdapter : NativeAncToggleMiLinkCardAdapter(
    SimgotEh500Adapter.PRESENTATION_ID,
    "SIMGOT EH500",
    listOf(WindNoiseToggleSpec, SimgotGameModeToggleSpec),
)

internal object SimgotGameModeToggleSpec : MiLinkToggleSpec {
    override val label: String get() = cardText("game_mode")

    override fun render(state: EarbudState): MiLinkToggleState {
        val feature = state.features.get<SimgotGameModeFeatureState>()
        return MiLinkToggleState(
            checked = feature?.enabled == true,
            enabled = state.connected && state.sessionActive && feature != null,
            available = feature != null,
        )
    }

    override fun request(state: EarbudState, checked: Boolean): SimgotControlRequest.SetGameMode? {
        val current = render(state)
        if (!current.enabled || current.checked == checked) return null
        return SimgotControlRequest.SetGameMode(checked)
    }
}
