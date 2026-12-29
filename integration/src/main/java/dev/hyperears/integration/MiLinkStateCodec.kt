package dev.hyperears.integration

object MiLinkStateCodec {
    /** MiLink's native sentinel for hiding the ANC section when no state is available. */
    const val ANC_STATE_UNAVAILABLE = -1

    /** MiLink's native sentinel for hiding the spatial-audio card when unavailable. */
    const val SPATIAL_AUDIO_UNAVAILABLE = -1

    /** MiLink's two-state spatial-audio values (hides head-tracking pill in HeadSetsDetail). */
    const val SPATIAL_AUDIO_TWO_STATE_OFF = 20
    const val SPATIAL_AUDIO_TWO_STATE_ON = 21

    /**
     * MiLink always transports six integers, but their presentation depends on HeadsetInfo.type.
     *
     * Single-battery presentations read the level and charging flag from slots 2 and 5, so an
     * over-ear headset must not be projected onto the left/right UI.
     */
    fun batteryLevels(
        state: EarbudState,
        formFactor: HeadsetFormFactor = HeadsetFormFactor.TWS,
    ): List<Int> {
        if (formFactor == HeadsetFormFactor.HEADPHONES) {
            val aggregate = state.battery.overall.takeIf(BatteryReading::available)
                ?: state.battery.right.takeIf(BatteryReading::available)
                ?: state.battery.left
            return listOf(
                -1,
                -1,
                batteryPercent(aggregate),
                0,
                0,
                charging(aggregate),
            )
        }
        val battery = state.batteryForDisplay
        return listOf(
            batteryPercent(battery.case),
            batteryPercent(battery.left),
            batteryPercent(battery.right),
            charging(battery.case),
            charging(battery.left),
            charging(battery.right),
        )
    }

    fun regularBatteryLevel(state: EarbudState): Int {
        state.battery.overall.percent?.let { return it }
        val availableEars = listOf(state.battery.left, state.battery.right)
            .mapNotNull(BatteryReading::percent)
        return availableEars.minOrNull() ?: -1
    }

    /**
     * Encodes MiLink's stock three-state transport ABI.
     *
     * WIND uses the ANC-compatible value because it is presented as an ANC-branch option by the
     * model-specific card adapter, while MiLink continues to own its native three-state row.
     */
    fun ancState(state: EarbudState): Int = when (state.noiseMode) {
        NoiseMode.ANC, NoiseMode.WIND -> 1
        NoiseMode.TRANSPARENCY -> 2
        NoiseMode.OFF -> 0
        null -> ANC_STATE_UNAVAILABLE
    }

    /** ProfileContext click codes are distinct from display values and service dispatch results. */
    fun spatialAudioRequest(code: Int): StandardControlRequest.SetSpatialAudio? = when (code) {
        0 -> StandardControlRequest.SetSpatialAudio(false)
        1 -> StandardControlRequest.SetSpatialAudio(true)
        else -> null
    }

    /** Encodes spatial audio onto MiLink's two-option native card (20 = off, 21 = on). */
    fun spatialAudioState(state: EarbudState): Int = when (state.spatialAudioEnabled) {
        true -> SPATIAL_AUDIO_TWO_STATE_ON
        false -> SPATIAL_AUDIO_TWO_STATE_OFF
        null -> SPATIAL_AUDIO_UNAVAILABLE
    }

    private fun batteryPercent(reading: BatteryReading): Int = reading.percent ?: -1

    private fun charging(reading: BatteryReading): Int =
        if (reading.available && reading.charging) 1 else 0
}
