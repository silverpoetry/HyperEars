package dev.hyperears.ui.settings

import dev.hyperears.localization.localizedText

import dev.hyperears.integration.EarbudAdapterKind
import dev.hyperears.settings.MoreSettingsTarget

internal val MoreSettingsTarget.actionLabel: String
    get() = when (this) {
        MoreSettingsTarget.SYSTEM_SETTINGS -> localizedText("open_system_settings")
        MoreSettingsTarget.VENDOR_APP -> localizedText("open_vendor_app")
        MoreSettingsTarget.HYPEREARS -> localizedText("open_hyperears")
    }

internal val EarbudAdapterKind.sectionTitle: String
    get() = when (this) {
        EarbudAdapterKind.MODEL -> localizedText("specific_model")
        EarbudAdapterKind.FAMILY -> localizedText("family_fallback")
        EarbudAdapterKind.STANDARD -> localizedText("standard_fallback")
    }
