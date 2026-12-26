package dev.hyperears.artwork

import androidx.core.graphics.ColorUtils
import dev.hyperears.settings.HeadsetFinish

/** Luminance response shared by neutral artwork, color previews and the lit 3D surfaces. */
internal object HeadsetPalette {
    private val stops = intArrayOf(0, 60, 106, 145, 190, 224, 245, 255)

    internal fun shades(finish: HeadsetFinish): IntArray = when (finish) {
        is HeadsetFinish.Custom -> customShades(finish.rgb)
        HeadsetFinish.Preset.PEARL -> error("Pearl uses the original artwork")
        HeadsetFinish.Preset.GRAPHITE -> intArrayOf(0x05070a, 0x1c1e23, 0x30333a, 0x40434a, 0x52565e, 0x737882, 0xa2a7af, 0xd4d8dc)
        HeadsetFinish.Preset.SAND -> intArrayOf(0x161310, 0x3c3530, 0x72635a, 0x9f8875, 0xd4bca4, 0xe7d2bd, 0xfff0de, 0xfffbf4)
        HeadsetFinish.Preset.BLUE -> intArrayOf(0x090b0f, 0x2d3036, 0x424d5d, 0x576f8c, 0x819fc1, 0xa2bfda, 0xdceafb, 0xf5faff)
        HeadsetFinish.Preset.LILAC -> intArrayOf(0x110e14, 0x343338, 0x645d6f, 0x887b9e, 0xb7a6ce, 0xd4c7e9, 0xf6efff, 0xfffbff)
    }

    fun colors(finish: HeadsetFinish): IntArray {
        if (finish == HeadsetFinish.Preset.PEARL) return IntArray(256) { it * 0x010101 }
        val shades = shades(finish)
        var high = 1
        return IntArray(256) { luma ->
            if (luma > stops[high]) high++
            val low = high - 1
            val t = (luma - stops[low]).toFloat() / (stops[high] - stops[low])
            ColorUtils.blendARGB(shades[low], shades[high], t) and 0xffffff
        }
    }

    // Keep dark vents neutral and let the brightest reflections approach white, even on black.
    private fun customShades(rgb: Int): IntArray {
        val tone = ColorUtils.blendARGB(rgb, 0x9297a1, .09f)
        fun shade(base: Int, amount: Float) = ColorUtils.blendARGB(base, tone, amount)
        return intArrayOf(
            0x090a0d, shade(0x1e2025, .15f), shade(0x141619, .47f), shade(0x101217, .74f),
            shade(0x42454a, .96f), shade(0xe4e8ef, .78f), shade(0xf6f8fb, .41f), shade(0xffffff, .10f),
        )
    }
}
