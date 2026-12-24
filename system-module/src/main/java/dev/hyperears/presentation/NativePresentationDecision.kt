package dev.hyperears.presentation

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.localization.localizedText

internal data class NativeFlowState(
    val connecting: Boolean = false,
    val showing: Boolean = false,
    val shownBefore: Boolean = false,
) {
    // Nearby discovery writes a global owner even for unrelated devices. ConnectManager
    // tracks the actual flow for this headset, independently of our own window lifetime.
    fun busyReason(manual: Boolean, ownWindow: Boolean = false): String? = when {
        ownWindow -> "own-window"
        connecting -> "connecting"
        showing -> "native-window"
        !manual && shownBefore -> "already-shown"
        else -> null
    }
}

/** Submission is observable; the native void API does not confirm that SystemUI rendered it. */
internal enum class NativePresentationResult(@StringRes private val messageRes: Int) {
    SUBMITTED(R.string.preview_submitted),
    NO_DEVICE(R.string.no_connected_headsets),
    PAUSED(R.string.module_paused),
    OWNERSHIP_UNAVAILABLE(R.string.ownership_unavailable),
    SYNC_PENDING(R.string.preview_syncing),
    SYSTEM_DEVICE(R.string.this_headset_is_managed_by_the_system),
    HOST_UNAVAILABLE(R.string.system_presentation_entry_unavailable),
    SCREEN_UNAVAILABLE(R.string.unlock_and_turn_on_the_screen_to_preview),
    BUSY(R.string.presentation_busy),
    NATIVE_DISABLED(R.string.fast_connect_disabled),
    NO_BATTERY(R.string.headset_battery_is_not_ready),
    RESOURCE_UNAVAILABLE(R.string.presentation_resources_missing),
    FAILED(R.string.preview_failed_check_the_detailed_logs),
    ;

    val message: String get() = localizedText(messageRes)
}

/** A fresh host check requests the canonical Bluetooth update; it cannot forge a newer snapshot. */
internal fun previewAdmissionResult(confirmed: NativeAdmission, published: NativeAdmission): NativePresentationResult? = when {
    confirmed == NativeAdmission.SYSTEM || published == NativeAdmission.SYSTEM -> NativePresentationResult.SYSTEM_DEVICE
    confirmed == NativeAdmission.UNKNOWN -> NativePresentationResult.OWNERSHIP_UNAVAILABLE
    published == NativeAdmission.UNKNOWN -> NativePresentationResult.SYNC_PENDING
    else -> null
}
