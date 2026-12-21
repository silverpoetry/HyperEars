package dev.hyperears.runtime

import dev.hyperears.integration.ControlRequest
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.StandardControlRequest

/** Pure pre-check for the 2.7 opt-in Endless Summer control path. */
internal object EndlessSummerWritePolicy {
    private val selectableModes = setOf(
        NoiseMode.OFF,
        NoiseMode.ANC,
        NoiseMode.TRANSPARENCY,
    )

    fun allows(request: ControlRequest, writesEnabled: Boolean): Boolean {
        if (request === StandardControlRequest.Refresh) return true
        if (!writesEnabled || request !is StandardControlRequest.SetNoiseMode) return false
        return request.mode in selectableModes
    }
}
