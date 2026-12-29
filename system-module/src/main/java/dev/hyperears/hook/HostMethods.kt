package dev.hyperears.hook

import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Exact host contracts for hooks. Optional symbols are resolved independently. */
internal fun Class<*>.instanceMethod(name: String, result: Class<*>, vararg parameters: Class<*>): Method =
    declaredMethods.single {
        it.name == name && !Modifier.isStatic(it.modifiers) && it.returnType == result &&
            it.parameterTypes.contentEquals(parameters)
    }.apply { isAccessible = true }

internal enum class HeadsetProperty(val getter: String, val component: String, val result: Class<*>) {
    BATTERY("getPowers", "component4", List::class.java),
    MODE("getMode", "component5", Integer.TYPE),
    SWITCH("getSwitchState", "component8", Integer.TYPE),
    AUDIO_EFFECT("getAudioEffectState", "component10", Integer.TYPE),
}

private fun Class<*>.boxed(): Class<*> = when (this) {
    Int::class.javaPrimitiveType -> Int::class.javaObjectType
    Boolean::class.javaPrimitiveType -> Boolean::class.javaObjectType
    else -> this
}

/** Prefer a typed override to a Kotlin erased invoke bridge. Never guess between overloads. */
internal fun callMethod(instance: Any, methodName: String, vararg arguments: Any): Any? {
    var type: Class<*>? = instance.javaClass
    while (type != null) {
        val candidates = type.declaredMethods.filter { method ->
            method.name == methodName && !Modifier.isStatic(method.modifiers) &&
                method.parameterCount == arguments.size && method.parameterTypes.let { types ->
                    types.indices.all { types[it].boxed().isInstance(arguments[it]) }
                }
        }
        if (candidates.isNotEmpty()) {
            val concrete = candidates.filterNot(Method::isBridge).ifEmpty { candidates }
            val exact = concrete.filter { method ->
                method.parameterTypes.let { types -> types.indices.all { types[it].boxed() == arguments[it].javaClass } }
            }
            val match = exact.ifEmpty { concrete }.singleOrNull() ?: throw NoSuchMethodException("Ambiguous $methodName")
            match.isAccessible = true
            return match.invoke(instance, *arguments)
        }
        type = type.superclass
    }
    throw NoSuchMethodException(methodName)
}
