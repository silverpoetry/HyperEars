package dev.hyperears.hook

import dev.hyperears.integration.SamsungMiLinkPresentationIds

/** 保留 MiLink 原生的降噪、关闭和通透选项，手势由 Galaxy Wearable 管理。 */
internal object SamsungBuds2ProMiLinkCardAdapter : NativeAncToggleMiLinkCardAdapter(
    presentationId = SamsungMiLinkPresentationIds.BUDS2_PRO,
    modelLabel = "Samsung Galaxy Buds",
    toggles = emptyList(),
)
