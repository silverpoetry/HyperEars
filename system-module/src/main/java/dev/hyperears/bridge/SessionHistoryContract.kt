package dev.hyperears.bridge

import android.content.Intent
import android.os.Bundle
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.diagnostics.SessionHistorySnapshot

/** Requested only by the module UI; history never travels to MiLink or native presentation hosts. */
internal object SessionHistoryContract {
    const val ACTION_REQUEST = "dev.hyperears.esnative.action.REQUEST_SESSION_HISTORY"
    const val ACTION_RESPONSE = "dev.hyperears.esnative.action.SESSION_HISTORY"
    private const val ADDRESS = "address"
    private const val TOKEN = "session_token"
    private const val EVENTS = "events"

    data class Request(val address: String, val sessionToken: String)

    fun request(address: String, sessionToken: String): Intent = Intent(ACTION_REQUEST)
        .setPackage(ModuleContract.BLUETOOTH_PACKAGE)
        .putExtra(ADDRESS, address)
        .putExtra(TOKEN, sessionToken)

    fun readRequest(intent: Intent): Request? {
        val address = intent.getStringExtra(ADDRESS)?.takeIf { it.isNotBlank() && it.length <= 32 } ?: return null
        val token = intent.getStringExtra(TOKEN)?.takeIf { it.isNotBlank() && it.length <= 128 } ?: return null
        return Request(address, token)
    }

    fun response(history: SessionHistorySnapshot): Intent = Intent(ACTION_RESPONSE)
        .setPackage(ModuleContract.MODULE_PACKAGE)
        .putExtra(ADDRESS, history.address)
        .putExtra(TOKEN, history.sessionToken)
        .putParcelableArrayListExtra(EVENTS, ArrayList(history.events.takeLast(SessionEvent.MAX_EVENTS).map { event ->
            Bundle().apply {
                putLong("sequence", event.sequence)
                putLong("time", event.occurredAtMillis)
                putString("kind", event.kind.name)
                putString("subject", event.subject)
                putString("previous", event.previous)
            }
        }))

    fun readResponse(intent: Intent): SessionHistorySnapshot? {
        val identity = readRequest(intent) ?: return null
        val bundles = intent.getParcelableArrayListExtra(EVENTS, Bundle::class.java) ?: return null
        if (bundles.size > SessionEvent.MAX_EVENTS) return null
        val events = bundles.mapNotNull { item ->
            val sequence = item.getLong("sequence").takeIf { it > 0 } ?: return@mapNotNull null
            val time = item.getLong("time").takeIf { it > 0 } ?: return@mapNotNull null
            val kind = SessionEventKind.entries.firstOrNull { it.name == item.getString("kind") } ?: return@mapNotNull null
            val subject = item.getString("subject")
            val previous = item.getString("previous")
            if ((subject?.length ?: 0) > SessionEvent.MAX_TEXT_LENGTH ||
                (previous?.length ?: 0) > SessionEvent.MAX_TEXT_LENGTH) return@mapNotNull null
            SessionEvent(sequence, time, kind, subject, previous)
        }.distinctBy { it.sequence }.sortedBy { it.sequence }
        return SessionHistorySnapshot(identity.address, identity.sessionToken, events)
    }
}
