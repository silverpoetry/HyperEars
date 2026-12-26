package dev.hyperears.hook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.core.graphics.drawable.toDrawable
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
    private val thumbnails = mutableMapOf<String, Bitmap>()
    private val bindings = WeakHashMap<ImageView, Binding>()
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
        runCatching { hookDetailRefresh(hooks) }
            .onFailure { ModuleLog.debug(TAG, "detail image refresh unavailable") }
        runCatching { hookDeviceList(hooks) }
            .onFailure { ModuleLog.debug(TAG, "local headset list unavailable") }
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
            thumbnails.remove(address)
            applyToViews(address, null)
            publish(app, address, null)
            return
        }
        requests[address] = appearance
        val keep = requests.values.mapTo(mutableSetOf(), MiLinkDeviceIcon::filename)
        worker.launch {
            val bitmap = runCatching {
                NativeArtworkLoader(app).bitmap(
                    appearance.artwork.headset, HeadsetArtwork.EARBUDS.headset, appearance.finish, thumbnail = true,
                )
            }.onFailure { ModuleLog.warn(TAG, "headset thumbnail unavailable", it) }.getOrNull()
            val icon = if (provider && bitmap != null) runCatching {
                MiLinkDeviceIcon.publish(app, appearance, bitmap, keep)
            }.onFailure { ModuleLog.warn(TAG, "device icon URI unavailable", it) }.getOrNull() else null
            main.post {
                if (requests[address] !== appearance || current(address) != appearance) return@post
                if (bitmap == null) thumbnails.remove(address) else thumbnails[address] = bitmap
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
        val id = viewIds.getOrPut(viewId) { root.resources.getIdentifier(viewId, "id", "com.milink.service") }
        if (id == 0) return
        val image = root.findViewById<View>(id) as? ImageView ?: return
        val key = address?.takeUnless { ModuleRuntimeGate.paused }?.uppercase()
        val previous = bindings[image]
        if (previous != null && previous.address == key && previous.displayed === image.drawable) return
        bindings.remove(image)
        if (previous != null && previous.displayed !== previous.original) previous.show(image, null)
        if (key == null) return
        val binding = Binding(key, image.drawable)
        bindings[image] = binding
        thumbnails[key]?.let { binding.show(image, it) }
    }

    // The host reselects an integer drawable on every service refresh. Read the bound device
    // again after that setter runs, so a recycled detail never inherits a previous device's tint.
    private fun hookDetailRefresh(hooks: HookContext) {
        val detail = hooks.findClass("com.miui.circulateplus.world.headset.HeadSetsDetail")
        val info = detail.getMethod("getHeadsetInfo")
        val selector = detail.declaredMethods.single {
            it.returnType == Int::class.javaPrimitiveType && it.parameterTypes.singleOrNull()?.name == HEADSET_INFO
        }
        hooks.hookAfter(selector) {
            val root = instance as? View ?: return@hookAfter
            main.post {
                val address = runCatching { getObjectField(info.invoke(root), "deviceId") as? String }.getOrNull()
                bind(root, address)
            }
        }
    }

    private fun hookDeviceList(hooks: HookContext) {
        val root = hooks.findClass("com.miui.circulate.world.view.ball.RootLayout")
        val binder = root.declaredFields.asSequence().map { it.type }.distinct()
            .filter { it.name.startsWith("com.miui.circulate.world.view.ball.") }
            .flatMap { it.declaredClasses.asSequence() }.flatMap { it.declaredMethods.asSequence() }
            .single { method ->
                val args = method.parameterTypes
                method.returnType == Void.TYPE && args.size == 3 && args[0].name.startsWith(DEVICE_LIST) &&
                    args[1] == String::class.java && args[2] == Set::class.java
            }
        val holder = binder.declaringClass
        val item = holder.getField("itemView")
        val service = holder.declaredMethods.asSequence().flatMap { it.parameterTypes.asSequence() }
            .filter { it.name.startsWith(DEVICE_LIST) }.distinct()
            .single { model -> model.declaredFields.any { it.type.name == HEADSET_INFO } }
            .declaredFields.single { it.type.name == SERVICE_INFO }.apply { isAccessible = true }
        val deviceId = service.type.getField("deviceId")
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
        const val HEADSET_INFO = "com.miui.circulate.api.protocol.headset.HeadsetDeviceInfo"
        const val SERVICE_INFO = "com.miui.circulate.api.service.CirculateServiceInfo"
        const val DEVICE_LIST = "com.miui.circulate.world.ui.devicelist."
    }
}
