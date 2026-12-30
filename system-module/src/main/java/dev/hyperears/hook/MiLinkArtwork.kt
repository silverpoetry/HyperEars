package dev.hyperears.hook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.OneShotPreDrawListener
import dev.hyperears.bridge.ModuleRuntimeGate
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.presentation.NativeArtworkLoader
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.ModuleSettingsRuntime
import dev.hyperears.settings.device
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal fun EarbudState.miLinkAppearance(settings: ModuleSettings): HeadsetAppearance? {
    val device = address ?: return null
    if (settings.modulePaused || !sessionActive || lifecycle.controlOwnership != ControlOwnership.MODULE) return null
    return adapter?.let { settings.device(device).appearance(it) }
}

/** One source for DeviceInfo.icon and the two MiLink views that only accept local resource IDs. */
internal class MiLinkArtwork(
    private val context: () -> Context?,
    private val stateForAddress: (String) -> EarbudState,
) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val requests = mutableMapOf<String, HeadsetAppearance>()
    private val images = mutableMapOf<String, Bitmap>()
    private val bindings = WeakHashMap<ImageView, Binding>()
    private val pendingDetails = WeakHashMap<View, WeakReference<OneShotPreDrawListener>>()
    private val viewIds = mutableMapOf<String, Int>()
    private var provider = false

    @Volatile
    private var icons = emptyMap<String, String>()

    fun install(hooks: HookContext) {
        runCatching { MiLinkDeviceIcon.install(hooks) { icons } }
            .onSuccess {
                provider = true
                ModuleLog.debug(TAG, "device icon query connected")
            }
            .onFailure { ModuleLog.debug(TAG, "device icon query unavailable") }
        // The provider can be queried during startup. Load the optional view hierarchies
        // off the package-loading thread, before this worker starts serving images.
        worker.launch {
            val detail = runCatching { MiLinkArtworkTargets.detail(hooks.appClassLoader) }
            val list = runCatching { MiLinkArtworkTargets.list(hooks.appClassLoader) }
            main.post {
                detail.mapCatching { hookDetailRefresh(hooks, it) }
                    .onFailure { ModuleLog.debug(TAG, "detail image refresh unavailable") }
                list.mapCatching { hookDeviceList(hooks, it) }
                    .onFailure { ModuleLog.debug(TAG, "local headset list unavailable") }
            }
        }
    }

    fun refreshAll() = onMain {
        (requests.keys + bindings.values.map { it.address }).forEach(::update)
    }

    fun refresh(address: String) = onMain { update(address.uppercase()) }

    private fun current(address: String) = if (ModuleRuntimeGate.paused) null
        else stateForAddress(address).miLinkAppearance(ModuleSettingsRuntime.current)

    private fun update(address: String) {
        val app = context() ?: return
        val appearance = current(address)
        if (requests[address] == appearance) return
        if (appearance == null) {
            requests.remove(address)
            images.remove(address)
            applyToViews(address, null)
            publish(app, address, null)
            return
        }
        requests[address] = appearance
        val keep = requests.values.mapTo(mutableSetOf(), MiLinkDeviceIcon::filename)
        worker.launch {
            val bitmap = runCatching {
                NativeArtworkLoader(app).bitmap(
                    appearance.artwork.headset, HeadsetArtwork.EARBUDS.headset, appearance.finish,
                )
            }.onFailure { ModuleLog.warn(TAG, "headset artwork unavailable", it) }.getOrNull()
            val icon = if (provider && bitmap != null) runCatching {
                MiLinkDeviceIcon.publish(app, appearance, bitmap, keep)
            }.onFailure { ModuleLog.warn(TAG, "device icon URI unavailable", it) }.getOrNull() else null
            main.post {
                if (requests[address] !== appearance || current(address) != appearance) return@post
                if (bitmap == null) {
                    // A temporarily unavailable module resource must not suppress the next refresh.
                    requests.remove(address)
                    images.remove(address)
                } else {
                    images[address] = bitmap
                }
                applyToViews(address, bitmap)
                publish(app, address, icon)
            }
        }
    }

    private fun publish(app: Context, address: String, icon: String?) {
        if (icons[address] == icon) return
        icons = if (icon == null) icons - address else icons + (address to icon)
        ModuleLog.debug(TAG) { "device icon updated active=${icons.size}" }
        worker.launch {
            runCatching { MiLinkDeviceIcon.notify(app, address) }
                .onFailure { ModuleLog.warn(TAG, "device center refresh unavailable", it) }
        }
    }

    private class Binding(val address: String, val original: Drawable?) {
        var displayed = original

        fun show(view: ImageView, bitmap: Bitmap?) {
            if (view.drawable !== displayed) return
            displayed = bitmap?.toDrawable(view.resources) ?: original
            view.setImageDrawable(displayed)
        }
    }

    private fun applyToViews(address: String, bitmap: Bitmap?) {
        bindings.forEach { (view, binding) ->
            if (binding.address == address) binding.show(view, bitmap)
        }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    fun bind(root: View, address: String?, viewId: String = "device_item") {
        val id = viewIds[viewId] ?: root.resources.getIdentifier(viewId, "id", "com.milink.service")
            .takeIf { it != 0 }?.also { viewIds[viewId] = it } ?: return
        val image = root.findViewById<View>(id) as? ImageView ?: return
        val key = address?.takeUnless { ModuleRuntimeGate.paused }?.uppercase()
        val previous = bindings[image]
        if (previous != null && previous.address == key && previous.displayed === image.drawable) return
        bindings.remove(image)
        if (previous != null && previous.displayed !== previous.original) previous.show(image, null)
        if (key == null) return
        val binding = Binding(key, image.drawable)
        bindings[image] = binding
        images[key]?.let { binding.show(image, it) }
    }

    // The selector returns a resource ID before the host writes it. Restore the current device
    // artwork after that write but before drawing, even when several updates share one frame.
    private fun hookDetailRefresh(hooks: HookContext, target: MiLinkArtworkTargets.Detail) {
        val (selector, info, deviceId) = target
        hooks.hookAfter(selector) {
            val root = instance as? View ?: return@hookAfter
            onMain {
                pendingDetails.remove(root)?.get()?.removeListener()
                val listener = OneShotPreDrawListener.add(root) {
                    pendingDetails.remove(root)
                    val address = runCatching { info.invoke(root)?.let { deviceId.get(it) as? String } }.getOrNull()
                    bind(root, address)
                }
                pendingDetails[root] = WeakReference(listener)
            }
        }
    }

    private fun hookDeviceList(hooks: HookContext, target: MiLinkArtworkTargets.DeviceList) {
        val (binder, item, service, deviceId) = target
        hooks.hookAfter(binder) {
            val view = item.get(instance) as? View ?: return@hookAfter
            val row = args[0]
            val address = if (service.declaringClass.isInstance(row)) {
                service.get(row)?.let { deviceId.get(it) as? String }
            } else null
            bind(view, address, "ivItem")
        }
    }

    private inline fun onMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == main.looper) block() else main.post { block() }
    }

    private companion object {
        const val TAG = "MiLinkArtwork"
    }
}
