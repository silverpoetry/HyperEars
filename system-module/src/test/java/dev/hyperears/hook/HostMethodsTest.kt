package dev.hyperears.hook

import org.junit.Assert.*
import org.junit.Test

class HostMethodsTest {
    @Suppress("UNUSED_PARAMETER")
    private class Host {
        fun state(device: String, previous: Int, current: Int) = Unit
        fun state(device: Int, previous: String, current: String) = Unit
        fun state(device: Any, previous: Int, current: Int) = true
        fun getMode() = 1
        fun component5() = "shifted"
        fun component8() = 1
        fun invoke(value: Number) = 2
        fun invoke(value: java.io.Serializable) = 1
        fun send(value: Int) = value
        fun send(value: String) = -1
        companion object { @JvmStatic fun getSwitchState() = 2 }
    }

    @Test
    fun exactInstanceSignatureSurvivesOverloads() {
        val owner = Host::class.java
        val selected = owner.instanceMethod("state", Void.TYPE, String::class.java, Integer.TYPE, Integer.TYPE)
        assertEquals(String::class.java, selected.parameterTypes.first())
        assertThrows(NoSuchElementException::class.java) {
            owner.instanceMethod("state", Void.TYPE, Any::class.java, Integer.TYPE, Integer.TYPE)
        }
        assertThrows(NoSuchElementException::class.java) { owner.instanceMethod("getSwitchState", Integer.TYPE) }
    }

    @Test
    fun optionalComponentWithDifferentTypeDoesNotAffectIndependentProperties() {
        val owner = Host::class.java
        val compatible = HeadsetProperty.entries.flatMap { property ->
            listOf(property.getter, property.component).mapNotNull { name ->
                runCatching { owner.instanceMethod(name, property.result).name }.getOrNull()
            }
        }
        assertEquals(listOf("getMode", "component8"), compatible)
    }

    @Test
    fun callbacksUseActualArgumentTypesAndSkipAmbiguity() {
        val host = Host()
        assertEquals(7, callMethod(host, "send", 7))
        assertThrows(NoSuchMethodException::class.java) { callMethod(host, "invoke", 7) }
    }

    private class Listener {
        var count = 0
        fun onAncStateChanged(device: String, mode: Int) {
            if (device == "device" && mode == 1) count++
        }
    }

    private class Owner(val callbacks: List<Listener>)

    @Test
    fun aMissingBatteryDoesNotHideModeOrNotifyTheSameListenerTwice() {
        val listener = Listener()
        val owners = listOf(Owner(listOf(listener)), Owner(listOf(listener)))
        assertTrue(MiLinkCallbacks.notify(owners, "device", "id", null, 1, null))
        assertEquals(1, listener.count)
        assertFalse(MiLinkCallbacks.notify(owners, "device", null, null, null, false))
    }
}
