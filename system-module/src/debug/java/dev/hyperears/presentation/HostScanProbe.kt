package dev.hyperears.presentation

import dalvik.system.PathClassLoader
import dev.hyperears.hook.MiLinkArtworkTargets
import dev.hyperears.hook.MiLinkHeadsetSettingsDexResolver
import java.io.File

/** app_process probe for local ROM fixtures. Forces the DEX fallback without installing any hooks. */
object HostScanProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val (kind, path, cachePath) = args
        require(kind in setOf("milink", "art", "bt", "legacy"))
        val file = File(path)
        val legacy = kind == "legacy"
        val loader = PathClassLoader(path, javaClass.classLoader)
        val stamp = "$kind|$path|${file.length()}|${file.lastModified()}"
        val start = System.nanoTime()
        NativeHostScan(path, loader) { HostMethodCache(File(cachePath), stamp, loader) }.use { scan ->
            val failures = mutableListOf<String>()
            fun probe(label: String, work: () -> Any) {
                runCatching(work).onSuccess { println("$label $it") }.onFailure { error ->
                    failures += label
                    println("$label FAILED $error")
                }
            }
            if (kind == "art") {
                probe("query") { MiLinkArtworkTargets.query(loader) }
                probe("detail") { MiLinkArtworkTargets.detail(loader) }
                probe("list") { MiLinkArtworkTargets.list(loader) }
            } else if (kind == "milink") {
                val info = loader.loadClass("com.miui.circulate.api.service.CirculateServiceInfo")
                probe("settings") { MiLinkHeadsetSettingsDexResolver.resolve(scan, info) }
            } else {
                probe("ownership") { NativeHostResolver.verifyOwnershipReaders(scan, legacy) }
                if (legacy) probe("legacy") { NativeHostResolver.legacyHint(scan) }
                else probe("state") { NativeHostResolver.airPodsState(scan) }
                probe("flow") { NativeHostResolver.requestFlag(scan) }
                probe("detail") { NativeDetailNotificationResolver.resolve(scan) }
            }
            println("scan $path hits=${scan.cacheHits} dex=${scan.opened} ms=${(System.nanoTime() - start) / 1_000_000}")
            check(failures.isEmpty()) { "Unresolved operations: $failures" }
            if (kind == "art") check(!scan.opened)
            if (args.getOrNull(3) == "warm") check(!scan.opened && scan.cacheHits > 0)
        }
    }
}
