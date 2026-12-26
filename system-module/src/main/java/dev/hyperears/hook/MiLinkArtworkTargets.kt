package dev.hyperears.hook

import android.net.Uri
import dev.hyperears.presentation.NativeMembers
import java.lang.reflect.Field
import java.lang.reflect.Method

/** Resolved once per MiLink UI process. Only cached fields are read while a row is bound. */
internal object MiLinkArtworkTargets {
    data class Detail(val selector: Method, val info: Method, val deviceId: Field)
    data class DeviceList(val binder: Method, val item: Field, val service: Field, val deviceId: Field)

    fun query(loader: ClassLoader): Method =
        loader.loadClass("com.miui.circulate.device.service.DeviceControlProvider").getDeclaredMethod(
            "query", Uri::class.java, Array<String>::class.java, String::class.java,
            Array<String>::class.java, String::class.java,
        ).apply { isAccessible = true }

    fun detail(loader: ClassLoader): Detail {
        val detail = loader.loadClass("com.miui.circulateplus.world.headset.HeadSetsDetail")
        val info = detail.getMethod("getHeadsetInfo")
        val selector = detail.declaredMethods.single {
            it.returnType == Int::class.java && it.parameterTypes.singleOrNull()?.name == HEADSET_INFO
        }
        return Detail(selector, info, NativeMembers.field(info.returnType, "deviceId"))
    }

    fun list(loader: ClassLoader): DeviceList {
        val root = loader.loadClass("com.miui.circulate.world.view.ball.RootLayout")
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
        val deviceId = NativeMembers.field(service.type, "deviceId")
        return DeviceList(binder, item, service, deviceId)
    }

    private const val HEADSET_INFO = "com.miui.circulate.api.protocol.headset.HeadsetDeviceInfo"
    private const val SERVICE_INFO = "com.miui.circulate.api.service.CirculateServiceInfo"
    private const val DEVICE_LIST = "com.miui.circulate.world.ui.devicelist."
}
