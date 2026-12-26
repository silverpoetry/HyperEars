package dev.hyperears.hook

import dev.hyperears.presentation.HostOperation
import dev.hyperears.presentation.NativeHostScan
import dev.hyperears.presentation.singleNativeContract
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.CompletableFuture

/** Last resort after the named controller and verified legacy symbols. */
internal object MiLinkHeadsetSettingsDexResolver {
    data class Resolution(val method: Method, val detail: String)

    fun isController(method: Method, serviceInfo: Class<*>): Boolean =
        method.declaringClass.name.startsWith("$HEADSET_PACKAGE.") &&
            !Modifier.isStatic(method.modifiers) &&
            method.parameterTypes.contentEquals(arrayOf(serviceInfo)) &&
            CompletableFuture::class.java.isAssignableFrom(method.returnType)

    fun resolve(scan: NativeHostScan, serviceInfo: Class<*>): Resolution {
        val hits = scan.cacheHits
        val method = scan.method(HostOperation.MILINK_SETTINGS, { isController(it, serviceInfo) }) { dex ->
            // The operation is specific. A logger tag or executor implementation can change independently.
            dex.findMethod {
                searchPackages(HEADSET_PACKAGE)
                matcher {
                    returnType = CompletableFuture::class.java.name
                    paramTypes(serviceInfo.name)
                    usingEqStrings("switch to headset activity")
                }
            }.singleNativeContract("headset settings navigation")
                .getMethodInstance(scan.loader).apply { isAccessible = true }
        }
        return Resolution(method, if (scan.cacheHits > hits) "cached" else "unique")
    }

    private const val HEADSET_PACKAGE = "com.miui.circulate.api.protocol.headset"
}
