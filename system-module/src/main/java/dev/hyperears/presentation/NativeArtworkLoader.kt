package dev.hyperears.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.core.graphics.drawable.toDrawable
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.integration.HeadsetArtworkId
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetFinish

/** Only bundled, namespaced resources can cross into the native host. No paths or network URLs. */
internal class NativeArtworkLoader(context: Context) {
    private val resources = if (context.packageName == ModuleContract.MODULE_PACKAGE) context.resources
        else context.packageManager.getResourcesForApplication(ModuleContract.MODULE_PACKAGE)
    private companion object {
        val cache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
        }
    }

    fun load(id: HeadsetArtworkId, fallback: HeadsetArtworkId, finish: HeadsetFinish): BitmapDrawable =
        bitmap(id, fallback, finish).toDrawable(resources)

    fun bitmap(
        id: HeadsetArtworkId,
        fallback: HeadsetArtworkId,
        finish: HeadsetFinish,
        thumbnail: Boolean = false,
    ): Bitmap {
        val edge = if (thumbnail) 320 else 640
        return checkNotNull(cached(id, finish, edge) ?: if (id == fallback) null else cached(fallback, finish, edge)) {
            "Missing headset resource ${fallback.value}"
        }
    }

    private fun cached(id: HeadsetArtworkId, finish: HeadsetFinish, edge: Int): Bitmap? {
        // Model-specific images may already be colored. Only grade the neutral built-in set.
        val tone = if (id == HeadsetArtwork.CASE || HeadsetShape.fromArtwork(id) != null) finish
            else HeadsetFinish.Preset.PEARL
        val key = "${id.value}/${tone.storageKey}/$edge"
        cache[key]?.let { return it }
        return synchronized(cache) {
            cache[key] ?: decode(id, tone, edge)?.also { cache.put(key, it) }
        }
    }

    @Suppress("DiscouragedApi")
    @android.annotation.SuppressLint("DiscouragedApi")
    private fun decode(id: HeadsetArtworkId, finish: HeadsetFinish, edge: Int): Bitmap? {
        val resource = resources.getIdentifier(id.value, "drawable", ModuleContract.MODULE_PACKAGE)
        if (resource == 0) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, resource, bounds)
        if (bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        val cleanEdge = id == HeadsetArtwork.HEADPHONES.headset
        return BitmapFactory.decodeResource(resources, resource, BitmapFactory.Options().apply {
            inSampleSize = 1
            while (longest > edge * inSampleSize) inSampleSize *= 2
            inScaled = false
            inMutable = cleanEdge || finish != HeadsetFinish.Preset.PEARL
        })?.let {
            if (cleanEdge) HeadsetMaterial.cleanHeadbandEdge(it)
            HeadsetMaterial.apply(it, finish)
        }
    }
}
