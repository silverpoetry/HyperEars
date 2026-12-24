package dev.hyperears.ui.settings

import dev.hyperears.R
import dev.hyperears.integration.EarbudAdapterKind
import dev.hyperears.localization.localizedText
import dev.hyperears.settings.MoreSettingsTarget

internal val MoreSettingsTarget.actionLabel: String
    get() = when (this) {
        MoreSettingsTarget.SYSTEM_SETTINGS -> localizedText(R.string.open_system_settings)
        MoreSettingsTarget.VENDOR_APP -> localizedText(R.string.open_vendor_app)
        MoreSettingsTarget.HYPEREARS -> localizedText(R.string.open_hyperears)
    }

internal val EarbudAdapterKind.sectionTitle: String
    get() = when (this) {
        EarbudAdapterKind.MODEL -> localizedText(R.string.specific_model)
        EarbudAdapterKind.FAMILY -> localizedText(R.string.family_fallback)
        EarbudAdapterKind.STANDARD -> localizedText(R.string.standard_fallback)
    }
