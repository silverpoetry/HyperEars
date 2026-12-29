package dev.hyperears.ui.dashboard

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.integration.NoiseMode
import dev.hyperears.localization.localizedText
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.ui.components.HeadsetColorPicker
import dev.hyperears.ui.components.motionItem
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun DashboardDetailContent(
    detail: DashboardDetail,
    session: DeviceSessionUiModel,
    style: DashboardCardStyle,
    onRefreshHistory: () -> Unit,
    onFinish: (HeadsetFinish) -> Unit,
) {
    if (detail == DashboardDetail.FINISH) {
        session.appearance?.let { appearance ->
            // Preview each tap, but only persist and encode the last choice in a burst.
            var pending by remember { mutableStateOf<HeadsetFinish?>(null) }
            val save by rememberUpdatedState(onFinish)
            LaunchedEffect(pending) {
                val target = pending ?: return@LaunchedEffect
                delay(240)
                if (pending == target) {
                    save(target)
                    pending = null
                }
            }
            DisposableEffect(Unit) {
                onDispose { pending?.let(save) }
            }
            Column(Modifier.heightIn(max = 464.dp).verticalScroll(rememberScrollState())) {
                HeadsetColorPicker(style.uiStyle, appearance.copy(finish = pending ?: appearance.finish)) { selected ->
                    pending = selected.takeUnless { it == appearance.finish }
                }
            }
        }
        return
    }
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
    val locale = LocalConfiguration.current.locales[0]
    val use24Hour = DateFormat.is24HourFormat(context)
    val timeFormat = remember(locale, use24Hour) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hms" else "hms")
        SimpleDateFormat(pattern, locale)
    }
    val dateFormat = remember(context, locale) { DateFormat.getDateFormat(context) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                pluralStringResource(R.plurals.this_connection_records, records.size, records.size),
                style = style.annotation.copy(color = style.secondary),
                modifier = Modifier.weight(1f),
            )
            if (detail == DashboardDetail.SESSION_HISTORY) {
                Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onRefreshHistory)
                    .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    BasicText(stringResource(R.string.refresh), style = style.body.copy(color = style.accent))
                }
            }
        }
        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (records.isEmpty()) {
                item {
                    BasicText(
                        if (detail == DashboardDetail.SESSION_HISTORY) stringResource(R.string.no_headset_events_received_yet) else stringResource(R.string.no_record_of_this_interaction_yet),
                        style = style.body.copy(color = style.secondary),
                    )
                }
            }
            items(records, key = EventRecord::key) { record ->
                Row(Modifier.motionItem(this, style.uiStyle), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            remember(record.time, dateFormat, timeFormat) {
                                record.time?.let {
                                    val date = Date(it)
                                    "${dateFormat.format(date)} ${timeFormat.format(date)}"
                                }
                            } ?: stringResource(R.string.time_not_recorded),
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
    val mode = NoiseMode.entries.firstOrNull { it.name == subject }?.displayName() ?: localizedText(R.string.unknown_mode)
    val title = when (kind) {
        SessionEventKind.ADAPTER_SELECTED -> localizedText(R.string.select_adapter)
        SessionEventKind.PROBE_STARTED -> localizedText(R.string.start_protocol_probe)
        SessionEventKind.PROBE_FAILED -> localizedText(R.string.this_probe_did_not_complete)
        SessionEventKind.PROTOCOL_CONFIRMED -> localizedText(R.string.protocol_confirmed)
        SessionEventKind.PROTOCOL_REJECTED -> localizedText(R.string.protocol_confirmation_failed)
        SessionEventKind.ADAPTER_CHANGED -> localizedText(R.string.change_adapter)
        SessionEventKind.ADAPTER_FALLBACK -> localizedText(R.string.fallback_to_bluetooth)
        SessionEventKind.CONTROL_RECOVERING -> localizedText(R.string.try_restoring_headset_control)
        SessionEventKind.CONTROL_DORMANT -> localizedText(R.string.pause_control_recovery_attempts)
        SessionEventKind.CONTROL_YIELDED -> localizedText(R.string.yield_control_to, subject ?: localizedText(R.string.vendor_app))
        SessionEventKind.CONTROL_RESUMED -> localizedText(R.string.hyperears_resumed_control)
        SessionEventKind.MODE_REQUESTED -> localizedText(R.string.request_switch_to, mode)
        SessionEventKind.MODE_SENT -> localizedText(R.string.send_command, mode)
        SessionEventKind.MODE_REJECTED -> localizedText(R.string.cannot_switch_to_right_now, mode)
        SessionEventKind.MODE_FAILED -> localizedText(R.string.failed_to_send_command, mode)
        SessionEventKind.MODE_READBACK_FAILED -> localizedText(R.string.failed_to_query_status_after_switching)
        SessionEventKind.MODE_CANCELLED -> localizedText(R.string.switch_interrupted, mode)
        SessionEventKind.MODE_REPORTED -> localizedText(R.string.headset_reported, mode)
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
