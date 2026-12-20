package dev.hyperears.presentation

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
internal enum class NativePresentationResult(private val messageKey: String) {
    SUBMITTED("preview_submitted"),
    NO_DEVICE("no_connected_headsets"),
    PAUSED("module_paused"),
    OWNERSHIP_UNAVAILABLE("system_headset_registration_check_unavailable"),
    SYNC_PENDING("headset_state_is_syncing_preview_again_later"),
    SYSTEM_DEVICE("this_headset_is_managed_by_the_system"),
    HOST_UNAVAILABLE("system_presentation_entry_unavailable"),
    SCREEN_UNAVAILABLE("unlock_and_turn_on_the_screen_to_preview"),
    BUSY("the_system_is_handling_another_connection_presenta"),
    NATIVE_DISABLED("system_quick_connection_presentation_is_disabled"),
    NO_BATTERY("headset_battery_is_not_ready"),
    RESOURCE_UNAVAILABLE("system_headset_presentation_resources_unavailable"),
    FAILED("preview_failed_check_the_detailed_logs"),
    ;

    val message: String get() = localizedText(messageKey)
}

/** A fresh host check requests the canonical Bluetooth update; it cannot forge a newer snapshot. */
internal fun previewAdmissionResult(confirmed: NativeAdmission, published: NativeAdmission): NativePresentationResult? = when {
    confirmed == NativeAdmission.SYSTEM || published == NativeAdmission.SYSTEM -> NativePresentationResult.SYSTEM_DEVICE
    confirmed == NativeAdmission.UNKNOWN -> NativePresentationResult.OWNERSHIP_UNAVAILABLE
    published == NativeAdmission.UNKNOWN -> NativePresentationResult.SYNC_PENDING
    else -> null
}
