package dev.hyperears.presentation

import android.bluetooth.BluetoothDevice
import android.content.Context
import dev.hyperears.hook.HookContext
import dev.hyperears.hook.ModuleLog
import dev.hyperears.hook.maskBluetoothAddress
import java.lang.reflect.Method

/** Reuses the native AirPods connection notification, with a call-scoped read-only state source. */
internal class NativeConnectionHint(private val stateGetter: Method) : HookContext(), NativeConnectionPresenter {
    private class Call(val projection: NativeHeadsetProjection, val artworkUri: Any?)
    private val current = ThreadLocal<Call?>()
    private lateinit var notificationType: Class<*>
    private var singleBatteryResource: Method? = null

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
            hookBefore(resource) {
                val uri = current.get()?.artworkUri ?: return@hookBefore
                if (args[0] == "single_battery_head" && args[1] == null) result = uri
            }
            singleBatteryResource = resource
        }.onFailure { ModuleLog.debug("NativeHint", "single-battery resource entry unavailable") }
    }

    override fun show(
        projection: NativeHeadsetProjection,
        device: BluetoothDevice,
        latest: () -> NativeHeadsetProjection?,
    ): NativePresentationResult {
        if (latest() == null) return NativePresentationResult.NO_DEVICE
        if (!projection.canShowConnectionHint) {
            ModuleLog.debug("NativeHint", "not submitted: usable ear battery unavailable " +
                "form=${projection.form} single=${projection.singleBattery}")
            return NativePresentationResult.NO_BATTERY
        }
        val native = NativeMembers.field(notificationType, "mMiuiBluetoothNotification").get(null)
            ?: return NativePresentationResult.HOST_UNAVAILABLE
        // Resolve once before the hook becomes active. Older hosts retain their built-in fallback.
        val uri = if (projection.singleBattery && projection.singleBatteryHintArtwork != "single_battery_head") {
            runCatching { singleBatteryResource?.invoke(native, projection.singleBatteryHintArtwork, null) }.getOrNull()
        } else null
        val previous = current.get()
        current.set(Call(projection, uri))
        return try {
            NativeMembers.method(notificationType, "showConnectToastForAirPods",
                Int::class.javaPrimitiveType!!, BluetoothDevice::class.java, Int::class.javaPrimitiveType!!)
                .invoke(native, 2, device, if (projection.singleBattery) 3 else 0)
            ModuleLog.debug("NativeHint", "submitted address=${maskBluetoothAddress(projection.address)} " +
                "left=${projection.left.percent} right=${projection.right.percent} single=${projection.singleBattery}")
            NativePresentationResult.SUBMITTED
        } finally {
            if (previous == null) current.remove() else current.set(previous)
        }
    }

}
