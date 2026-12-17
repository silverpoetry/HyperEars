package dev.hyperears.ui.dashboard

import dev.hyperears.localization.localizedText

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.integration.NoiseMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DashboardDetailContent(
    detail: DashboardDetail,
    session: DeviceSessionUiModel,
    style: DashboardCardStyle,
    onRefreshHistory: () -> Unit,
) {
    if (detail == DashboardDetail.DEVICE) {
        SelectionContainer {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                session.details.forEach { field ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BasicText(field.label, style = style.body.copy(color = style.secondary), modifier = Modifier.weight(0.32f))
                        BasicText(field.value, style = style.body.copy(color = style.foreground), modifier = Modifier.weight(0.68f))
                    }
                }
            }
        }
        return
    }
    val records = remember(detail, session.sessionHistory, session.miLinkObservations) {
        if (detail == DashboardDetail.SESSION_HISTORY) {
            session.sessionHistory.orEmpty().asReversed().map { it.toUiRecord() }
        } else {
            session.miLinkObservations.filter { detail.observationKind == null || it.kind == detail.observationKind }
                .map { EventRecord("${it.kind}:${it.process}", it.event, it.process, it.observedAtMillis) }
        }
    }
    val context = LocalContext.current
    val timeFormat = remember(context) {
        val locale = Locale.getDefault()
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hms" else "hms"), locale)
    }
    val dateFormat = remember(context) { DateFormat.getDateFormat(context) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                localizedText("this_connection_records", records.size),
                style = style.annotation.copy(color = style.secondary),
                modifier = Modifier.weight(1f),
            )
            if (detail == DashboardDetail.SESSION_HISTORY) {
                Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onRefreshHistory)
                    .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    BasicText(localizedText("refresh"), style = style.body.copy(color = style.accent))
                }
            }
        }
        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (records.isEmpty()) {
                item {
                    BasicText(
                        if (detail == DashboardDetail.SESSION_HISTORY) localizedText("no_headset_events_received_yet") else localizedText("no_record_of_this_interaction_yet"),
                        style = style.body.copy(color = style.secondary),
                    )
                }
            }
            items(records, key = EventRecord::key) { record ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val dot = when (record.tone) {
                        DashboardStatusTone.NORMAL -> style.positive
                        DashboardStatusTone.WAITING -> style.waiting
                        DashboardStatusTone.ERROR -> style.error
                        null -> style.secondary.copy(alpha = 0.4f)
                    }
                    Spacer(Modifier.padding(top = 7.dp).size(6.dp).background(dot, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BasicText(record.title, style = style.body.copy(color = style.foreground, fontWeight = FontWeight.Medium))
                        record.description?.let {
                            SelectionContainer { BasicText(it, style = style.annotation.copy(color = style.secondary)) }
                        }
                        BasicText(
                            record.time?.let {
                                val date = Date(it)
                                "${dateFormat.format(date)} ${timeFormat.format(date)}"
                            } ?: localizedText("time_not_recorded"),
                            style = style.annotation.copy(color = style.secondary),
                        )
                    }
                }
            }
        }
    }
}

private data class EventRecord(
    val key: String,
    val title: String,
    val description: String?,
    val time: Long?,
    val tone: DashboardStatusTone? = DashboardStatusTone.NORMAL,
)

private fun SessionEvent.toUiRecord(): EventRecord {
    val mode = NoiseMode.entries.firstOrNull { it.name == subject }?.displayName() ?: localizedText("unknown_mode")
    val title = when (kind) {
        SessionEventKind.ADAPTER_SELECTED -> localizedText("select_adapter")
        SessionEventKind.PROBE_STARTED -> localizedText("start_protocol_probe")
        SessionEventKind.PROBE_FAILED -> localizedText("this_probe_did_not_complete")
        SessionEventKind.PROTOCOL_CONFIRMED -> localizedText("protocol_confirmed")
        SessionEventKind.PROTOCOL_REJECTED -> localizedText("protocol_confirmation_failed")
        SessionEventKind.ADAPTER_CHANGED -> localizedText("change_adapter")
        SessionEventKind.ADAPTER_FALLBACK -> localizedText("fall_back_to_standard_bluetooth_capabilities")
        SessionEventKind.CONTROL_RECOVERING -> localizedText("try_restoring_headset_control")
        SessionEventKind.CONTROL_DORMANT -> localizedText("pause_control_recovery_attempts")
        SessionEventKind.CONTROL_YIELDED -> localizedText("yield_control_to", subject ?: localizedText("vendor_app"))
        SessionEventKind.CONTROL_RESUMED -> localizedText("hyperears_resumed_control")
        SessionEventKind.MODE_REQUESTED -> localizedText("request_switch_to", mode)
        SessionEventKind.MODE_SENT -> localizedText("send_command", mode)
        SessionEventKind.MODE_REJECTED -> localizedText("cannot_switch_to_right_now", mode)
        SessionEventKind.MODE_FAILED -> localizedText("failed_to_send_command", mode)
        SessionEventKind.MODE_READBACK_FAILED -> localizedText("failed_to_query_status_after_switching")
        SessionEventKind.MODE_CANCELLED -> localizedText("switch_interrupted", mode)
        SessionEventKind.MODE_REPORTED -> localizedText("headset_reported", mode)
    }
    val description = when (kind) {
        SessionEventKind.ADAPTER_SELECTED, SessionEventKind.PROBE_STARTED, SessionEventKind.PROBE_FAILED,
        SessionEventKind.PROTOCOL_CONFIRMED, SessionEventKind.PROTOCOL_REJECTED -> subject
        SessionEventKind.ADAPTER_CHANGED, SessionEventKind.ADAPTER_FALLBACK -> listOfNotNull(previous, subject).joinToString(" → ")
        else -> null
    }
    val tone = when (kind) {
        SessionEventKind.PROTOCOL_CONFIRMED, SessionEventKind.CONTROL_RESUMED, SessionEventKind.MODE_REPORTED -> DashboardStatusTone.NORMAL
        SessionEventKind.PROTOCOL_REJECTED, SessionEventKind.MODE_FAILED, SessionEventKind.MODE_READBACK_FAILED -> DashboardStatusTone.ERROR
        SessionEventKind.PROBE_FAILED, SessionEventKind.ADAPTER_FALLBACK, SessionEventKind.CONTROL_RECOVERING,
        SessionEventKind.CONTROL_DORMANT, SessionEventKind.CONTROL_YIELDED, SessionEventKind.MODE_REJECTED,
        SessionEventKind.MODE_CANCELLED -> DashboardStatusTone.WAITING
        else -> null
    }
    return EventRecord(sequence.toString(), title, description, occurredAtMillis, tone)
}
