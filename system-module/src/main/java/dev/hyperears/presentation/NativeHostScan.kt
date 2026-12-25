package dev.hyperears.presentation

import dev.hyperears.hook.ModuleLog
import java.io.Closeable
import org.luckypray.dexkit.DexKitBridge

/** One worker and one lazy DEX index per initialization. No APK handles survive the scan. */
internal class NativeHostScan(private val apk: String) : Closeable {
    private val index = lazy(LazyThreadSafetyMode.NONE) {
        runCatching {
            System.loadLibrary("dexkit")
            DexKitBridge.create(apk).apply { setThreadNum(1) }
        }
    }
    val dex: DexKitBridge get() = index.value.getOrThrow()
    val opened: Boolean get() = index.isInitialized() && index.value.isSuccess

    private val durations = mutableMapOf<String, Long>()

    fun <T> resolve(name: String, stable: () -> T, fallback: (DexKitBridge) -> T): Result<T> {
        val start = System.nanoTime()
        val result = runCatching(stable).recoverCatching { fallback(dex) }
        durations[name] = System.nanoTime() - start
        return result
    }

    fun timingsMs() = durations.mapValues { (_, nanos) -> nanos / 1_000_000L }

    override fun close() {
        if (opened) runCatching { dex.close() }
            .onFailure { ModuleLog.warn("NativeHostScan", "Could not close the host DEX index", it) }
    }
}
