package dev.hyperears.presentation

import android.bluetooth.BluetoothDevice
import android.content.Context
import java.lang.reflect.Method
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData

internal object NativeDetailNotificationResolver {
    data class Methods(
        val create: Method,
        val cancel: Method,
        val support: Method,
        val notificationType: Method,
        val publish: Method,
    )

    fun resolve(scan: NativeHostScan): Methods {
        val group = scan.methods(HostOperation.DETAIL_NOTIFICATION, ::valid) { discover(it, scan.loader) }
        return Methods(group[0], group[1], group[2], group[3], group[4])
    }

    private fun valid(methods: List<Method>): Boolean {
        if (methods.size != 5) return false
        val (create, cancel, support, type, publish) = methods
        val owner = create.declaringClass
        return owner.name.startsWith("$HEADSET_PACKAGE.") &&
            create.staticSignature(Void.TYPE, Context::class.java, BluetoothDevice::class.java,
                IntArray::class.java, Boolean::class.java, Boolean::class.java) &&
            cancel.declaringClass == owner &&
            cancel.staticSignature(Void.TYPE, Context::class.java, BluetoothDevice::class.java) &&
            support.declaringClass == owner &&
            support.staticSignature(Boolean::class.java, Context::class.java, String::class.java) &&
            isNotificationType(type) && isNativeDetailPublication(
                publish.declaringClass.name, publish.name, publish.parameterTypes.map { it.name },
            )
    }

    private fun discover(dex: DexKitBridge, loader: ClassLoader): List<Method> {
        val create = dex.findMethod {
            searchPackages(HEADSET_PACKAGE)
            matcher {
                returnType = "void"
                paramTypes("android.content.Context", "android.bluetooth.BluetoothDevice", "int[]", "boolean", "boolean")
                usingEqStrings("com.android.bluetooth.headset.click.detail_notification")
            }
        }.singleNativeContract("native detail creation")
        val calls = create.invokes
        val publication = calls.filter {
            isNativeDetailPublication(it.declaredClassName, it.name, it.paramTypeNames)
        }.distinctBy { it.descriptor }.singleNativeContract("native detail publication")
        val owner = create.declaredClassName
        val cancel = dex.findMethod {
            matcher {
                declaredClass = owner
                returnType = "void"
                paramTypes("android.content.Context", "android.bluetooth.BluetoothDevice")
            }
        }.filter { candidate ->
            candidate.invokes.any { it.declaredClassName == "android.app.NotificationManager" &&
                (it.name == "cancel" || it.name == "cancelAsUser") }
        }.singleNativeContract("native detail cancellation")
        val support = dex.findMethod {
            matcher {
                declaredClass = owner
                returnType = "boolean"
                paramTypes("android.content.Context", "java.lang.String")
                usingEqStrings("feature")
            }
        }.singleNativeContract("native detail support")
        val type = notificationType(dex, calls)
        return listOf(create, cancel, support, type, publication).map { it.reflected(loader) }
    }

    fun isNotificationType(method: Method) = method.declaringClass.name.startsWith("$APP_PACKAGE.") &&
        method.staticSignature(String::class.java, String::class.java, Context::class.java)

    fun notificationType(dex: DexKitBridge, calls: List<MethodData> = emptyList()): MethodData {
        // Both the XML reader and a separate plugin reader know this key. Prefer the
        // actual call site. Older inlined builds can still be identified by the XML file.
        val readers = dex.findMethod {
            searchPackages(APP_PACKAGE)
            matcher {
                returnType = "java.lang.String"
                paramTypes("java.lang.String", "android.content.Context")
                usingEqStrings("show_new_notification_type")
            }
        }
        val direct = readers.filter { reader -> calls.any { it.descriptor == reader.descriptor } }
        return direct.ifEmpty { readers.filter { "resource_record.xml" in it.usingStrings } }
            .singleNativeContract("notification type reader")
    }

    private const val APP_PACKAGE = "com.android.bluetooth.ble.app"
    private const val HEADSET_PACKAGE = "$APP_PACKAGE.headset"
}
