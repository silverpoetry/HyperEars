package dev.hyperears.ui.components

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.integration.HeadsetShape

@get:StringRes
internal val HeadsetShape.label: Int
    get() = when (this) {
        HeadsetShape.IN_EAR -> R.string.headset_shape_in_ear
        HeadsetShape.OPEN_STEM -> R.string.headset_shape_open_stem
        HeadsetShape.BUD -> R.string.headset_shape_bud
        HeadsetShape.BEAN -> R.string.headset_shape_bean
        HeadsetShape.CLIP -> R.string.headset_shape_clip
        HeadsetShape.RING -> R.string.headset_shape_ring
        HeadsetShape.HOOK -> R.string.headset_shape_hook
        HeadsetShape.OVER_EAR -> R.string.headset_shape_over_ear
        HeadsetShape.NECKBAND -> R.string.headset_shape_neckband
    }
