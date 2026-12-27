package dev.hyperears.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toDrawable
import android.util.LruCache
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.HeadsetArtworkId

/** Only bundled, namespaced resources can cross into the native host. No paths or network URLs. */
internal class NativeArtworkLoader(context: Context) {
    private val resources = context.packageManager.getResourcesForApplication(ModuleContract.MODULE_PACKAGE)
    private val cache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun load(id: HeadsetArtworkId, fallback: HeadsetArtworkId): Drawable {
        val bitmap = cached(id) ?: if (id == fallback) null else cached(fallback)
        // Each view owns its drawable bounds while all models share the same fallback bitmap.
        return requireNotNull(bitmap) { "Missing headset resource ${fallback.value}" }.toDrawable(resources)
    }

    private fun cached(id: HeadsetArtworkId): Bitmap? {
        cache[id.value]?.let { return it }
        return synchronized(cache) {
            cache[id.value] ?: decode(id)?.also { cache.put(id.value, it) }
        }
    }

    @Suppress("DiscouragedApi")
    @android.annotation.SuppressLint("DiscouragedApi")
    private fun decode(id: HeadsetArtworkId): Bitmap? {
        val resource = resources.getIdentifier(id.value, "drawable", ModuleContract.MODULE_PACKAGE)
        if (resource == 0) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, resource, bounds)
        if (bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        return BitmapFactory.decodeResource(resources, resource, BitmapFactory.Options().apply {
            inSampleSize = 1
            while (longest > 640 * inSampleSize) inSampleSize *= 2
            inScaled = false
        })
    }
}
