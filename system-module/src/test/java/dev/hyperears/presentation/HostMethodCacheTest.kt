package dev.hyperears.presentation

import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HostMethodCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private val operation = HostOperation.DETAIL_NOTIFICATION
    private val loader = javaClass.classLoader!!
    private val owner = Example::class.java
    private val first = owner.getDeclaredMethod("notify", String::class.java, IntArray::class.java)
    private val methods = listOf(first, owner.getDeclaredMethod("enabled"))
    private val valid: (List<Method>) -> Boolean = { it == methods }
    private fun cache(stamp: String = "rom1", cl: ClassLoader = loader) =
        HostMethodCache(folder.root, stamp, cl)

    @Test
    fun restoresTheExactOverloadInOrderWithoutOpeningAnIndex() {
        cache().resolve(operation, valid) { methods }
        NativeHostScan("unused", loader) { cache() }.use { scan ->
            assertEquals(methods, scan.methods(operation, valid) { error("unexpected search") })
            assertEquals(1, scan.cacheHits)
            assertFalse(scan.opened)
        }
    }

    @Test
    fun hostUpgradeAndChangedSignatureInvalidateOnlyTheAffectedEntry() {
        var count = 0
        fun fetch(stamp: String, expected: List<Method>) =
            cache(stamp).resolve(operation, { it == expected }) { count++; expected }
        fetch("rom1", methods)
        fetch("rom1", methods)
        fetch("rom2", methods)
        fetch("rom2", methods.reversed())
        fetch("rom2", methods.reversed())
        assertEquals(3, count)
        val other = cache("rom2")
        other.resolve(HostOperation.AIRPODS_STATE, valid) { methods }
        assertEquals(0, other.hits)
        fetch("rom2", methods.reversed())
        assertEquals(3, count)
    }

    @Test
    fun missingClassAndCorruptEntriesFallBackAndRepairTheGroup() {
        cache().resolve(operation, valid) { methods }
        val incompatible = cache(cl = object : ClassLoader(loader) {
            override fun loadClass(name: String): Class<*> {
                if (name == owner.name) throw ClassNotFoundException(name)
                return super.loadClass(name)
            }
        })
        incompatible.resolve(operation, valid) { methods }
        assertEquals(0, incompatible.hits)
        val file = File(folder.root, operation.name)
        val complete = file.readBytes()
        val changed = complete.copyOf().apply { this[lastIndex] = (last() + 1).toByte() }
        listOf(complete.copyOf(6), complete + byteArrayOf(1), changed, ByteArray(64_000)).forEach { damaged ->
            file.writeBytes(damaged)
            val cold = cache()
            cold.resolve(operation, valid) { methods }
            assertEquals(0, cold.hits)
            assertArrayEquals(complete, file.readBytes())
            cache().resolve(operation, valid) { error("repair failed") }
        }
    }

    @Test
    fun anAmbiguousOrFailedLookupIsNeverRememberedOrRunTwice() {
        var count = 0
        assertThrows(IllegalStateException::class.java) {
            cache().resolve(operation, valid) {
                count++
                listOf(methods.singleNativeContract("ambiguous"))
            }
        }
        assertEquals(1, count)
        assertFalse(File(folder.root, operation.name).exists())
        cache().resolve(operation, valid) { methods }
        assertEquals(methods, cache().resolve(operation, valid) { error("unexpected search") })
    }

    @Test
    fun unavailableStorageDoesNotBlockResolution() {
        val unavailable = HostMethodCache(folder.newFile(), "rom1", loader)
        assertEquals(methods, unavailable.resolve(operation, valid) { methods })
        assertEquals(0, unavailable.hits)
    }

    @Test
    fun concurrentWorkersBuildOneCompleteEntry() {
        val pool = Executors.newFixedThreadPool(5)
        val start = CountDownLatch(1)
        val searches = AtomicInteger()
        try {
            val tasks = List(5) {
                pool.submit<List<Method>> {
                    start.await()
                    cache().resolve(operation, valid) { searches.incrementAndGet(); methods }
                }
            }
            start.countDown()
            tasks.forEach { assertEquals(methods, it.get(5, TimeUnit.SECONDS)) }
            assertEquals(1, searches.get())
        } finally {
            pool.shutdownNow()
        }
    }

    private class Example {
        fun notify(tag: String, values: IntArray) = tag.length + values.size
        fun notify(tag: String) = tag.length
        fun enabled() = true
    }
}
