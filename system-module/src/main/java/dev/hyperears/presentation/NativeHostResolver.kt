package dev.hyperears.presentation

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData

/** Verified OS3/OS4 operations. Obfuscated names are results, never matching criteria. */
@SuppressLint("PrivateApi") // Classes belong to the explicitly scoped Xiaomi app, not Android hidden APIs.
internal object NativeHostResolver {
    data class Core(
        val ownership: Result<NativeOwnershipStore>,
        val connectionHint: Result<NativeHintSource>,
        val flow: Result<NativePresentationFlow>,
        val legacyVerified: Boolean,
        val legacyFingerprint: String?,
    )

    fun resolve(context: Context, scan: NativeHostScan, onOwnershipChanged: (String?) -> Unit): Core {
        val loader = scan.loader
        val legacy = runCatching { LegacyNativeHostContract.inspect(context) }
            .getOrElse { LegacyNativeHostContract.Verification(false) }
        val legacyVerified = legacy.verified
        return Core(
            ownership = scan.resolve("ownership", { stableOwnership(loader) }) {
                verifyOwnershipReaders(scan, legacyVerified)
            }.mapCatching { NativeOwnershipStore.openVerified(context, onOwnershipChanged) },
            connectionHint = scan.resolve<NativeHintSource>("connection-hint", {
                NativeMembers.method(Class.forName(OFFLINE_PROVIDER, false, loader),
                    "getAirPodsState", String::class.java, Context::class.java).also {
                    require(isStateReader(it))
                }.let(NativeHintSource::AirPods)
            }) {
                if (legacyVerified) legacyHint(scan)
                else NativeHintSource.AirPods(airPodsState(scan))
            },
            flow = scan.resolve("circulation", {
                val record = Class.forName("$NOTIFICATION\$ConnectManager", false, loader)
                NativeMembers.method(record, "getRequestFlag").also { require(isFlag(it)) }
            }) { requestFlag(scan) }.mapCatching { NativePresentationFlow(loader, it) },
            legacyVerified = legacyVerified,
            legacyFingerprint = legacy.digest,
        )
    }

    internal fun legacyHint(scan: NativeHostScan): NativeHintSource.LegacyXiaomi {
        val group = scan.methods(HostOperation.LEGACY_HINT, ::isLegacyGroup) { dex ->
            val predicate = dex.findMethod {
                matcher {
                    declaredClass = NOTIFICATION
                    name = "isSupportShowNotificationForSpecialHeadsets"
                    returnType = "boolean"
                    paramTypes("java.lang.String", "android.content.Context")
                    usingEqStrings("singlebatteryheadset")
                }
            }.singleNativeContract("native single-battery renderer predicate")
            val accessors = predicate.callers.filter {
                it.declaredClassName == NOTIFICATION && it.returnTypeName == "boolean" &&
                    it.paramTypeNames == listOf(NOTIFICATION, "java.lang.String", "android.content.Context")
            }
            (listOf(NativeDetailNotificationResolver.notificationType(dex), predicate) + accessors)
                .distinctBy(MethodData::descriptor).map { it.reflected(scan.loader) }
        }
        return NativeHintSource.LegacyXiaomi(group.first(), group.drop(1))
    }

    private fun isLegacyGroup(group: List<Method>): Boolean {
        if (group.size < 2 || !NativeDetailNotificationResolver.isNotificationType(group.first())) return false
        val predicate = group[1]
        val owner = predicate.declaringClass
        return owner.name == NOTIFICATION && predicate.name == "isSupportShowNotificationForSpecialHeadsets" &&
            predicate.returnType == Boolean::class.java &&
            predicate.parameterTypes.contentEquals(arrayOf(String::class.java, Context::class.java)) &&
            group.drop(2).all { it.declaringClass == owner &&
                it.staticSignature(Boolean::class.java, owner, String::class.java, Context::class.java) }
    }

    internal fun verifyOwnershipReaders(scan: NativeHostScan, legacyVerified: Boolean) {
        // Only the audited legacy build has no Apple registration store.
        scan.methods(HostOperation.OWNERSHIP, { readers ->
            readers.size == (if (legacyVerified) 1 else 2) &&
                readers[0].declaringClass.name == HEADSET_SERVICE &&
                readers[0].returnType == Boolean::class.java &&
                readers[0].parameterTypes.contentEquals(arrayOf(String::class.java)) &&
                (legacyVerified || readers[1].staticSignature(Boolean::class.java, String::class.java, Context::class.java))
        }) { dex ->
            val readers = dex.findMethod {
                matcher {
                    declaredClass = HEADSET_SERVICE
                    returnType = "boolean"
                    paramTypes("java.lang.String")
                    usingEqStrings("DeviceIdCached", "HEADSET_DEVICE_ID_INFO", "saved")
                }
            }
            // checkIsMiTWS also filters by the catalog. Only isMiTWS reports all registrations.
            val xiaomi = readers.filter { reader ->
                reader.callers.any { it.declaredClassName == "$HEADSET_SERVICE\$HeadsetBinder" && it.name == "isMiTWS" }
            }.ifEmpty {
                readers.filter { "isMiTWS: deviceId = " in it.usingStrings }
            }.singleNativeContract("Xiaomi registration reader").reflected(scan.loader)
            if (legacyVerified) return@methods listOf(xiaomi)
            val apple = dex.findMethod {
                matcher {
                    returnType = "boolean"
                    paramTypes("java.lang.String", "android.content.Context")
                    usingEqStrings("AirpodsModel", "-type")
                }
            }.singleNativeContract("Apple registration reader").reflected(scan.loader)
            listOf(xiaomi, apple)
        }
    }

    private fun isStateReader(method: Method) =
        method.staticSignature(Array<String>::class.java, String::class.java, Context::class.java)

    internal fun airPodsState(scan: NativeHostScan): Method =
        scan.method(HostOperation.AIRPODS_STATE, ::isStateReader) { dex ->
            dex.findMethod {
                matcher {
                    returnType = "java.lang.String[]"
                    paramTypes("java.lang.String", "android.content.Context")
                    usingEqStrings("AirpodsModel", "-state")
                }
            }.singleNativeContract("AirPods state reader").reflected(scan.loader)
        }

    private fun stableOwnership(loader: ClassLoader) {
        val binder = Class.forName("$HEADSET_SERVICE\$HeadsetBinder", false, loader)
        listOf("isMiTWS", "checkIsMiTWS", "checkIsAirPods", "checkIsThirdPartyHeadset").forEach { name ->
            require(NativeMembers.method(binder, name, String::class.java).returnType == Boolean::class.javaPrimitiveType)
        }
        val handler = Class.forName("com.android.bluetooth.ble.app.headset.FragmentHandler", false, loader)
        require(NativeMembers.field(handler, "HEADSET_DEVICE_INFO").get(null) == "DeviceIdCached")
    }

    private fun isFlag(method: Method) = method.returnType == Int::class.java &&
        method.parameterCount == 0 && !Modifier.isStatic(method.modifiers)

    internal fun requestFlag(scan: NativeHostScan): Method {
        val group = scan.methods(HostOperation.REQUEST_FLAG, { methods ->
            methods.size == 2 && methods[0].declaringClass.name == NOTIFICATION &&
                methods[0].name == "addConnectManagerList" && methods[0].returnType == Void.TYPE &&
                methods[0].parameterTypes.contentEquals(arrayOf(BluetoothDevice::class.java, methods[1].declaringClass)) &&
                isFlag(methods[1])
        }) { discoverFlow(it, scan.loader) }
        return group[1]
    }

    private fun discoverFlow(dex: DexKitBridge, loader: ClassLoader): List<Method> {
        val insertion = dex.findMethod {
            matcher {
                declaredClass = NOTIFICATION
                name = "addConnectManagerList"
                returnType = "void"
                paramCount = 2
            }
        }.singleNativeContract("circulation record boundary")
        require(insertion.paramTypeNames.first() == BluetoothDevice::class.java.name)
        val recordType = insertion.paramTypeNames[1]
        val handler = dex.findMethod {
            matcher {
                name = "handleMessage"
                returnType = "void"
                paramTypes("android.os.Message")
                usingEqStrings("com.xiaomi.bluetooth.headset.autoswitch.connect")
            }
        }.singleNativeContract("circulation message handler")
        // In the verified handler this is the only zero-argument int read from the exact record
        // type accepted by addConnectManagerList: requestFlag. connectCount is only written here.
        val requestFlag = handler.invokes.filter {
            it.declaredClassName == recordType && it.paramCount == 0 && it.returnTypeName == "int"
        }.distinctBy(MethodData::descriptor).singleNativeContract("circulation request flag").reflected(loader)
        return listOf(insertion.reflected(loader), requestFlag)
    }

    private const val HEADSET_SERVICE = "com.android.bluetooth.ble.app.headset.BluetoothHeadsetService"
    private const val OFFLINE_PROVIDER = "com.android.bluetooth.ble.app.offlinefind.OfflineFindProvider"
    internal const val NOTIFICATION = "com.android.bluetooth.ble.app.MiuiBluetoothNotification"
}
