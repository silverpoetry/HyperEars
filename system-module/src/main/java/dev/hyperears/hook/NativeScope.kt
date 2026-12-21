package dev.hyperears.hook

import dev.hyperears.bridge.ModuleContract
import dev.hyperears.integration.ControlAppCatalog

internal object NativeScope {
    val hosts = setOf(
        ModuleContract.BLUETOOTH_PACKAGE, ModuleContract.MILINK_PACKAGE,
        ModuleContract.NATIVE_HEADSET_PACKAGE, ControlAppCatalog.moondrop.packageName,
    )
}
