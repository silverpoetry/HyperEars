package dev.hyperears.diagnostics

/** Small, in-memory facts for the current connection, independent of verbose diagnostic logs. */
data class SessionEvent(
    val sequence: Long,
    val occurredAtMillis: Long,
    val kind: SessionEventKind,
    val subject: String? = null,
    val previous: String? = null,
) {
    companion object {
        const val MAX_EVENTS = 64
        const val MAX_TEXT_LENGTH = 160
    }
}

enum class SessionEventKind {
    ADAPTER_SELECTED,
    PROBE_STARTED,
    PROBE_FAILED,
    PROTOCOL_CONFIRMED,
    PROTOCOL_REJECTED,
    ADAPTER_CHANGED,
    ADAPTER_FALLBACK,
    CONTROL_RECOVERING,
    CONTROL_DORMANT,
    CONTROL_YIELDED,
    CONTROL_RESUMED,
    MODE_REQUESTED,
    MODE_SENT,
    MODE_REJECTED,
    MODE_FAILED,
    MODE_READBACK_FAILED,
    MODE_CANCELLED,
    MODE_REPORTED,
    RESPONSE_TIMEOUT,
    NATIVE_TRANSACTION,
}

data class SessionHistorySnapshot(
    val address: String,
    val sessionToken: String,
    val events: List<SessionEvent>,
)
