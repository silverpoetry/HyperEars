package dev.hyperears.hook

import java.util.Collections
import java.util.IdentityHashMap

/** Optional callbacks are independent. A missing battery reading must not suppress a mode change. */
internal object MiLinkCallbacks {
    fun notify(
        owners: List<Any>,
        device: Any,
        deviceId: String?,
        battery: IntArray?,
        anc: Int?,
        connected: Boolean?,
    ): Boolean {
        var delivered = false
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        for (owner in owners) {
            for (field in listOf("mCallbacks", "callbacks")) {
                val callbacks = runCatching { (getObjectField(owner, field) as? Collection<*>)?.toList() }
                    .getOrNull() ?: continue
                for (callback in callbacks) {
                    if (callback == null || !seen.add(callback)) continue
                    fun send(name: String, value: Any) {
                        runCatching { callMethod(callback, name, device, value) }.onSuccess { delivered = true }
                    }
                    if (deviceId != null) send("onDeviceIdUpdate", deviceId)
                    if (battery != null) send("onBatteryLevel", battery)
                    if (anc != null) {
                        send("onAncStateChanged", anc)
                        send("onReportAncState", anc)
                    }
                    if (connected != null) send("onConnectMmaStateChanged", connected)
                }
            }
        }
        return delivered
    }

    fun notifyProperties(device: Any, updateTypes: Set<Int>, listeners: List<Any>): Int =
        listeners.count { listener ->
            var delivered = false
            for (type in updateTypes) {
                runCatching { callMethod(listener, "invoke", device, type) }
                    .onSuccess { delivered = true }
                    .onFailure { ModuleLog.warn("MiLink", "headset property callback failed type=$type", it) }
            }
            delivered
        }
}
