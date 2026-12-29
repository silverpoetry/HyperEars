package dev.hyperears.presentation

import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetConnectionPresentation
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.device

/** Physical connection provenance is separate from a replaceable protocol session. */
data class HeadsetConnection(
    val id: String,
    val connectedAtElapsedMs: Long,
)

enum class NativeAdmission { UNKNOWN, HYPEREARS, SYSTEM }

data class NativePresentationMetadata(
    val connection: HeadsetConnection,
    val admission: NativeAdmission = NativeAdmission.UNKNOWN,
    val replay: Boolean = false,
)

/** A read-only projection. Aggregate values copied into MiLink slots are not component telemetry. */
data class NativeHeadsetProjection(
    val address: String,
    val name: String,
    val form: HeadsetFormFactor,
    val artwork: HeadsetArtwork,
    val singleBattery: Boolean,
    val left: BatteryReading,
    val right: BatteryReading,
    val chargingCase: BatteryReading,
    val hasLiveBattery: Boolean = left.available || right.available || chargingCase.available,
    val finish: HeadsetFinish = HeadsetFinish.Preset.PEARL,
) {
    val hasBattery: Boolean get() = left.available || right.available || chargingCase.available

    val showCaseInPopup: Boolean
        get() = form == HeadsetFormFactor.TWS && !singleBattery && chargingCase.available

    // The native connected island needs ear/headphone telemetry. Its single-battery template
    // becomes an invalid icon-only model before a reading exists; a case reading cannot fill it.
    val canShowConnectionHint: Boolean get() = left.available || right.available

    /** Built-in animation for the single-value template. The host chooses each split icon from its battery field. */
    val singleBatteryHintArtwork: String
        get() = when (HeadsetShape.fromArtwork(artwork.headset) ?: HeadsetShape.forModel(form, null)) {
            HeadsetShape.NECKBAND -> "single_battery_earphone"
            HeadsetShape.OVER_EAR -> "single_battery_head"
            else -> "earphone"
        }

    companion object {
        fun from(state: EarbudState, settings: ModuleSettings? = null): NativeHeadsetProjection? {
            val adapter = state.adapter ?: return null
            val address = state.address ?: return null
            if (!state.sessionActive) return null
            val appearance = settings?.device(address)?.appearance(adapter)
            val live = state.battery
            val battery = state.batteryForDisplay
            val single = adapter.batterySource == BatterySource.SYSTEM_AGGREGATE ||
                battery.overall.available || adapter.formFactor == HeadsetFormFactor.HEADPHONES
            val unknown = BatteryReading(null, false)
            return NativeHeadsetProjection(
                address = address,
                name = state.deviceName?.takeIf(String::isNotBlank) ?: adapter.displayName,
                form = adapter.formFactor,
                artwork = appearance?.artwork ?: adapter.artwork,
                finish = appearance?.finish ?: HeadsetFinish.Preset.PEARL,
                singleBattery = single,
                left = if (single) battery.overall else battery.left,
                right = if (single) unknown else battery.right,
                chargingCase = if (single) unknown else battery.case,
                hasLiveBattery = if (single) live.overall.available
                else live.left.available || live.right.available || live.case.available,
            )
        }
    }
}

/** Native FastConnect uses independent bits for left, right, and charging-case state. */
internal fun NativeHeadsetProjection.chargingMask(): Int =
    (if (left.charging) 1 else 0) or
        (if (right.charging) 2 else 0) or
        (if (chargingCase.charging) 4 else 0)

internal enum class NativePresentationTarget { POPUP, ISLAND }

/** Unknown native scene information cannot authorize an automatic popup. */
internal fun resolveNativePresentationTarget(
    selection: HeadsetConnectionPresentation,
    onHomeOrCoverScreen: Boolean?,
): NativePresentationTarget? = when (selection) {
    HeadsetConnectionPresentation.SMART -> when (onHomeOrCoverScreen) {
        true -> NativePresentationTarget.POPUP
        false -> NativePresentationTarget.ISLAND
        null -> null
    }
    HeadsetConnectionPresentation.BATTERY_POPUP -> NativePresentationTarget.POPUP
    HeadsetConnectionPresentation.SYSTEM_HINT -> NativePresentationTarget.ISLAND
    HeadsetConnectionPresentation.OFF -> null
}

/** No timers or IO; failed eligibility/display checks do not consume a connection. */
internal class ConnectionPresentationGate(private val freshnessMs: Long = 10_000) {
    private val consumed = mutableMapOf<String, Long>()
    private val pending = mutableMapOf<String, Long>()

    fun tryPresent(
        metadata: NativePresentationMetadata,
        now: Long,
        onDecision: (String) -> Unit = {},
        submit: () -> Boolean,
    ): Boolean {
        fun skip(reason: String): Boolean { onDecision(reason); return false }
        consumed.entries.removeAll { now - it.value > freshnessMs }
        pending.entries.removeAll { now - it.value > freshnessMs }
        if (metadata.replay) {
            // A startup replay cannot itself open a window. It must not cancel a live connection
            // already waiting for native admission, plugin readiness or battery telemetry either.
            if (metadata.connection.id !in pending) {
                consumed[metadata.connection.id] = metadata.connection.connectedAtElapsedMs
            }
            return skip("replay")
        }
        if (now - metadata.connection.connectedAtElapsedMs !in 0..freshnessMs) return skip("expired")
        if (metadata.connection.id in consumed) return skip("consumed")
        pending[metadata.connection.id] = metadata.connection.connectedAtElapsedMs
        if (metadata.admission != NativeAdmission.HYPEREARS) return skip("admission-${metadata.admission}")
        if (!submit()) return skip("not-submitted")
        pending.remove(metadata.connection.id)
        consumed[metadata.connection.id] = metadata.connection.connectedAtElapsedMs
        onDecision("submitted")
        return true
    }

    fun retire(id: String) { consumed.remove(id); pending.remove(id) }
    fun clear() { consumed.clear(); pending.clear() }
}
