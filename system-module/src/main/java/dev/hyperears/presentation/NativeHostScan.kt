package dev.hyperears.presentation

import android.content.Context
import dev.hyperears.hook.ModuleLog
import java.io.Closeable
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData

internal fun MethodData.reflected(loader: ClassLoader): Method =
    getMethodInstance(loader).apply { isAccessible = true }

internal fun Method.staticSignature(result: Class<*>, vararg parameters: Class<*>): Boolean =
    Modifier.isStatic(modifiers) && returnType == result && parameterTypes.contentEquals(parameters)

/** One worker and one lazy DEX index per initialization. No APK handles survive the scan. */
internal class NativeHostScan(
    private val apk: String,
    val loader: ClassLoader,
    openCache: () -> HostMethodCache?,
) : Closeable {
    constructor(context: Context, loader: ClassLoader = context.classLoader) :
        this(context.applicationInfo.sourceDir, loader, { HostMethodCache.open(context, loader) })

    private val cache = lazy(LazyThreadSafetyMode.NONE, openCache)
    val cacheHits: Int get() = if (cache.isInitialized()) cache.value?.hits ?: 0 else 0

    private val index = lazy(LazyThreadSafetyMode.NONE) {
        runCatching {
            System.loadLibrary("dexkit")
            DexKitBridge.create(apk).apply { setThreadNum(1) }
        }
    }
    private val dex: DexKitBridge get() = index.value.getOrThrow()
    val opened: Boolean get() = index.isInitialized() && index.value.isSuccess

    private val durations = mutableMapOf<String, Long>()

    fun methods(
        operation: HostOperation,
        valid: (List<Method>) -> Boolean,
        search: (DexKitBridge) -> List<Method>,
    ): List<Method> {
        fun discover() = search(dex).also {
            require(valid(it)) { "Unexpected host signature for $operation" }
        }
        return cache.value?.resolve(operation, valid, ::discover) ?: discover()
    }

    fun method(
        operation: HostOperation,
        valid: (Method) -> Boolean,
        search: (DexKitBridge) -> Method,
    ): Method = methods(operation, { it.size == 1 && valid(it.single()) }) { listOf(search(it)) }.single()

    fun <T> resolve(name: String, stable: () -> T, fallback: () -> T): Result<T> {
        val start = System.nanoTime()
        val result = runCatching(stable).recoverCatching { fallback() }
        durations[name] = System.nanoTime() - start
        return result
    }

    fun timingsMs() = durations.mapValues { (_, nanos) -> nanos / 1_000_000L }

    override fun close() {
        if (opened) runCatching { dex.close() }
            .onFailure { ModuleLog.warn("NativeHostScan", "Could not close the host DEX index", it) }
    }
}
