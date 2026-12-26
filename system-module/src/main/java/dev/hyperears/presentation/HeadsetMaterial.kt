package dev.hyperears.presentation

import android.graphics.Bitmap
import android.graphics.Color
import dev.hyperears.artwork.HeadsetPalette
import dev.hyperears.settings.HeadsetFinish

/** Apply to a newly decoded mutable neutral master before it enters the drawable cache. */
internal object HeadsetMaterial {
    // The neutral headphone master has white matte in the partially covered pixels along
    // the inner band. Extend adjacent opaque material through the edge, preserving coverage.
    fun cleanHeadbandEdge(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * minOf(h, 34))
        for (start in 0 until h step 32) {
            val end = minOf(start + 32, h)
            val top = maxOf(0, start - 1)
            val bottom = minOf(h - 1, end)
            bitmap.getPixels(pixels, 0, w, 0, top, w, bottom - top + 1)
            for (y in start until end) for (x in 0 until w) {
                val index = (y - top) * w + x
                val color = pixels[index]
                val alpha = color ushr 24
                if (alpha == 0 || alpha >= 240) continue
                var solid = color
                for (v in maxOf(0, y - 1)..minOf(bottom, y + 1)) {
                    for (u in maxOf(0, x - 1)..minOf(w - 1, x + 1)) {
                        val neighbor = pixels[(v - top) * w + u]
                        if ((neighbor ushr 24) > (solid ushr 24)) solid = neighbor
                    }
                }
                if ((solid ushr 24) >= 240 && Color.red(solid) < Color.red(color)) {
                    pixels[index] = (color and Color.BLACK) or (solid and 0xffffff)
                }
            }
            bitmap.setPixels(pixels, (start - top) * w, w, 0, start, w, end - start)
        }
    }

    fun apply(bitmap: Bitmap, finish: HeadsetFinish): Bitmap {
        if (finish == HeadsetFinish.Preset.PEARL) return bitmap
        val colors = HeadsetPalette.colors(finish)
        val width = bitmap.width
        val pixels = IntArray(width * minOf(32, bitmap.height))
        for (y in 0 until bitmap.height step 32) {
            val rows = minOf(32, bitmap.height - y)
            bitmap.getPixels(pixels, 0, width, 0, y, width, rows)
            for (i in 0 until rows * width) {
                val value = pixels[i]
                if (value == 0) continue
                val luma = (Color.red(value) * 54 + Color.green(value) * 183 + Color.blue(value) * 19) shr 8
                pixels[i] = (value and Color.BLACK) or colors[luma]
            }
            bitmap.setPixels(pixels, 0, width, 0, y, width, rows)
        }
        return bitmap
    }
}
