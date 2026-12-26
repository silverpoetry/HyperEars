package dev.hyperears.presentation

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.net.Uri
import dev.hyperears.hook.HookContext
import dev.hyperears.hook.ModuleLog
import dev.hyperears.hook.maskBluetoothAddress
import dev.hyperears.motion.ClipSlot
import java.lang.reflect.Method

/** Reuses the native AirPods connection notification, with a call-scoped read-only state source. */
internal class NativeConnectionHint(
    private val context: Context,
    private val stateGetter: Method,
) : HookContext(), NativeConnectionPresenter {
    private class Call(val projection: NativeHeadsetProjection, val icons: Map<String, Uri>)
    private val current = ThreadLocal<Call?>()
    private lateinit var notificationType: Class<*>
    private var resourceUri: Method? = null
    private var motion: NativeHintMotion? = null

    override fun prepare(projection: NativeHeadsetProjection) {
        motion?.prepare(projection)
    }

    override fun install() {
        notificationType = findClass("com.android.bluetooth.ble.app.MiuiBluetoothNotification")
        NativeMembers.method(notificationType, "showConnectToastForAirPods",
            Int::class.javaPrimitiveType!!, BluetoothDevice::class.java, Int::class.javaPrimitiveType!!)
        require(stateGetter.parameterTypes.contentEquals(arrayOf(String::class.java, Context::class.java)))
        require(stateGetter.returnType == Array<String>::class.java)
        hookBefore(stateGetter) {
            val state = current.get()?.projection ?: return@hookBefore
            if (args[0] != state.address) return@hookBefore
            // This native getter uses a different ordering from the popup Controller's getter.
            result = arrayOf("false", state.left.percent?.toString() ?: "-",
                "false", state.right.percent?.toString() ?: "-",
                state.chargingCase.percent?.toString() ?: "-", state.left.charging.toString(),
                state.right.charging.toString(), state.chargingCase.charging.toString(), "", "true")
        }
        runCatching {
            val resource = NativeMembers.method(notificationType, "getResourceUri",
                String::class.java, String::class.java)
            require(resource.returnType == Uri::class.java)
            hookBefore(resource) {
                val call = current.get() ?: return@hookBefore
                if (args[1] == null) call.icons[args[0] as? String]?.let { uri ->
                    result = uri
                    ModuleLog.debug("NativeHint") { "resource slot=${args[0]} file=${uri.lastPathSegment}" }
                }
            }
            resourceUri = resource
            motion = NativeHintMotion(context) { name ->
                val host = NativeMembers.field(notificationType, "mMiuiBluetoothNotification").get(null)
                if (host == null) null else resource.invoke(host, name, null) as? Uri
            }
        }.onFailure { ModuleLog.debug("NativeHint", "motion resource entry unavailable") }
    }

    override fun show(
        projection: NativeHeadsetProjection,
        device: BluetoothDevice,
        latest: () -> NativeHeadsetProjection?,
    ): NativePresentationResult {
        val state = latest() ?: return NativePresentationResult.NO_DEVICE
        if (!state.canShowConnectionHint) {
            ModuleLog.debug("NativeHint", "not submitted: usable ear battery unavailable " +
                "form=${state.form} single=${state.singleBattery}")
            return NativePresentationResult.NO_BATTERY
        }
        val deferred = motion?.deferIfPreparing(state) {
            runCatching {
                val active = latest() ?: return@runCatching
                if (active.canShowConnectionHint) dispatch(active, device)
            }.onFailure { ModuleLog.warn("NativeHint", "deferred connection hint failed", it) }
        } == true
        return if (deferred) NativePresentationResult.SUBMITTED else dispatch(state, device)
    }

    private fun dispatch(state: NativeHeadsetProjection, device: BluetoothDevice): NativePresentationResult {
        val native = NativeMembers.field(notificationType, "mMiuiBluetoothNotification").get(null)
            ?: return NativePresentationResult.HOST_UNAVAILABLE
        val icons = motion?.ready(state).orEmpty().ifEmpty {
            if (state.singleBattery && state.singleBatteryHintArtwork != ClipSlot.PAIR.hostName) {
                val builtIn = runCatching { resourceUri?.invoke(native, state.singleBatteryHintArtwork, null) as? Uri }
                    .getOrNull()
                if (builtIn != null) return@ifEmpty mapOf(ClipSlot.PAIR.hostName to builtIn)
            }
            emptyMap()
        }
        val previous = current.get()
        current.set(Call(state, icons))
        return try {
            NativeMembers.method(notificationType, "showConnectToastForAirPods",
                Int::class.javaPrimitiveType!!, BluetoothDevice::class.java, Int::class.javaPrimitiveType!!)
                .invoke(native, 2, device, if (state.singleBattery) 3 else 0)
            ModuleLog.debug("NativeHint", "submitted address=${maskBluetoothAddress(state.address)} " +
                "left=${state.left.percent} right=${state.right.percent} single=${state.singleBattery} " +
                "artworkSlots=${icons.size}")
            NativePresentationResult.SUBMITTED
        } finally {
            if (previous == null) current.remove() else current.set(previous)
        }
    }

}
