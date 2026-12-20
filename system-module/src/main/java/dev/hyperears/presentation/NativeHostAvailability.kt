package dev.hyperears.presentation

/** Main-thread-confined initialization outcome, not an event history or device-ownership cache. */
internal class NativeHostAvailability {
    private var environment = "initialization not completed"
    private val capabilities = mutableMapOf<String, Result<Unit>>()
    private val durations = mutableMapOf<String, Long>()

    fun record(name: String, result: Result<*>, durationMs: Long) {
        capabilities[name] = result.map { Unit }
        durations[name] = durationMs
    }

    fun complete(
        environment: String,
        capabilities: Map<String, Result<Unit>>,
        durationsMs: Map<String, Long> = emptyMap(),
    ) {
        durations.putAll(durationsMs)
        this.environment = environment
        this.capabilities.putAll(capabilities)
    }

    /** No resolver retry or logging work occurs while diagnostics are disabled. */
    fun report(enabled: Boolean, reason: String, emit: (String, Throwable?) -> Unit) {
        if (!enabled) return
        emit("host status reason=$reason $environment", null)
        capabilities.forEach { (name, result) ->
            val duration = durations[name]?.let { " durationMs=$it" }.orEmpty()
            emit("host capability=$name ready=${result.isSuccess}$duration", result.exceptionOrNull())
        }
    }
}

/** Gives a failed fingerprint a stable operation name without accepting absent/ambiguous matches. */
internal fun <T> List<T>.singleNativeContract(role: String): T {
    check(size == 1) { "Native contract '$role' expected one match, found $size" }
    return first()
}
