package dev.hyperears.hook

import dev.hyperears.integration.SamsungMiLinkPresentationIds

/** Keeps MiLink's native ANC/off/ambient row. Gesture settings remain in Galaxy Wearable. */
internal object SamsungBuds2ProMiLinkCardAdapter : NativeAncToggleMiLinkCardAdapter(
    presentationId = SamsungMiLinkPresentationIds.BUDS2_PRO,
    modelLabel = "Samsung Galaxy Buds",
    toggles = emptyList(),
)
