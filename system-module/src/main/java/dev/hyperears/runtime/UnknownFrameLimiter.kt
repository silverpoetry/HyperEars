package dev.hyperears.runtime

/** One bounded history per earbud session. Re-enabling diagnostics starts a new capture. */
internal class UnknownFrameLimiter {
    private val lastSeen = linkedMapOf<Long, Long>()
    private var capture: Long? = null

    fun accept(vendor: Int, command: Int, now: Long, session: Long): Boolean {
        if (capture != session) {
            lastSeen.clear()
            capture = session
        }
        val key = (vendor.toLong() shl 32) or (command.toLong() and 0xffff_ffffL)
        val last = lastSeen[key]
        if (last != null && now - last in 0 until 300_000L) return false
        if (last == null && lastSeen.size >= 128) lastSeen.remove(lastSeen.keys.first())
        lastSeen[key] = now
        return true
    }
}
