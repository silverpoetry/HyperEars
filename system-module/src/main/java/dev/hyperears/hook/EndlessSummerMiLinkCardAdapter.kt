package dev.hyperears.hook

import dev.hyperears.integration.EndlessSummerAdapter

internal object EndlessSummerMiLinkCardAdapter : MiLinkCardAdapter {
    override val presentationId = EndlessSummerAdapter.PRESENTATION_ID
    override fun bind(root: android.view.View, address: String, environment: MiLinkCardEnvironment): MiLinkCardBinding? = null
}
