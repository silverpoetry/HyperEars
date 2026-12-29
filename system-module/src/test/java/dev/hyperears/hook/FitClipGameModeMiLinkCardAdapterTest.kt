package dev.hyperears.hook

import dev.hyperears.integration.AdapterRuntimeState
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.EdifierGameModeFeatureState
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.SimgotControlRequest
import dev.hyperears.integration.SimgotFld200Adapter
import dev.hyperears.integration.SimgotGameModeFeatureState
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.SystemProfileState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FitClipGameModeMiLinkCardAdapterTest {
    @Test
    fun gameModePresentationUsesTheStockThreeStateSurface() {
        assertEquals(
            MiLinkNativeCardSurface.ANC_THREE_STATE,
            FitClipUltraGameModeMiLinkCardAdapter.nativeSurface,
        )
        assertEquals(
            NoiseMode.OFF,
            FitClipUltraGameModeMiLinkCardAdapter.nativeSurfaceNoiseMode(
                connectedState(gameMode = false),
            ),
        )
        assertEquals(
            NoiseMode.ANC,
            FitClipUltraGameModeMiLinkCardAdapter.nativeSurfaceNoiseMode(
                connectedState(gameMode = true),
            ),
        )
    }

    @Test
    fun confirmedFeatureEnablesTheToggleAndProjectsTheReportedValue() {
        val enabled = connectedState(gameMode = true)
        val disabled = connectedState(gameMode = false)

        assertEquals(
            MiLinkToggleState(checked = true, enabled = true),
            EdifierGameModeToggleSpec.render(enabled),
        )
        assertEquals(
            MiLinkToggleState(checked = false, enabled = true),
            EdifierGameModeToggleSpec.render(disabled),
        )
    }

    @Test
    fun missingProtocolEvidenceNeverCreatesAnActionableControl() {
        val state = connectedState(gameMode = null)

        assertFalse(EdifierGameModeToggleSpec.render(state).enabled)
        assertNull(FitBudsTurboGameModePolicy.request(state, checked = true))
    }

    @Test
    fun onlyAConnectedSessionMaySendARealStateTransition() {
        val off = connectedState(gameMode = false)
        val disconnected = off.copy(
            lifecycle = off.lifecycle.copy(systemProfile = SystemProfileState.DISCONNECTED),
        )

        assertEquals(true, FitBudsTurboGameModePolicy.request(off, checked = true))
        assertNull(FitBudsTurboGameModePolicy.request(off, checked = false))
        assertNull(FitBudsTurboGameModePolicy.request(disconnected, checked = true))
    }

    @Test
    fun simgotAndEdifierUseTheSameHostWithSeparateEvidenceAndCommands() {
        val edifier = connectedState(gameMode = false)
        val simgot = connectedState(gameMode = null).copy(
            features = AdapterRuntimeState().features.update(SimgotGameModeFeatureState(false)),
        )
        assertEquals(SimgotFld200CardAdapter, MiLinkCardAdapterRegistry.resolve(SimgotFld200Adapter.PRESENTATION_ID))
        assertNull(SimgotGameModeToggleSpec.request(edifier, true))
        assertNull(EdifierGameModeToggleSpec.request(simgot, true))
        assertEquals(SimgotControlRequest.SetGameMode(true), SimgotGameModeToggleSpec.request(simgot, true))
        assertNull(SimgotGameModeToggleSpec.request(simgot, false))
    }

    private fun connectedState(gameMode: Boolean?): EarbudState {
        val runtime = AdapterRuntimeState().let { state ->
            if (gameMode == null) state else state.copy(
                features = state.features.update(EdifierGameModeFeatureState(gameMode)),
            )
        }
        return EarbudState(
            lifecycle = DeviceLifecycle(
                systemProfile = SystemProfileState.CONNECTED,
                privateTransport = PrivateTransportState.CONNECTED,
                protocolHandshake = ProtocolHandshakeState.CONFIRMED,
            ),
            features = runtime.features,
        )
    }
}
