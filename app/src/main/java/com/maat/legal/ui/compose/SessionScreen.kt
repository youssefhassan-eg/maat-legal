package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.lawyer.sessions.SessionLead
import com.maat.legal.lawyer.sessions.SessionTimes
import com.maat.legal.ui.SessionViewModel

/** أفعال شاشة الجلسات، مجمّعة عشان الشاشة تفضل عرض بس. / The screen's actions, so the screen stays display only. */
interface SessionActions {
    fun onDayChange(text: String)
    fun onTimeChange(text: String)
    fun onCourtChange(text: String)
    fun onClientChange(text: String)
    fun onNoteChange(text: String)
    fun onLeadChange(minutes: Int)
    fun onSave()
    fun onCancelEdit()
    fun onOpen(id: String)
    fun onAskDelete(id: String)
    fun onConfirmDelete()
    fun onCancelDelete()
}

/**
 * جدول الجلسات: خانات الجلسة فوق، وخيار التنبيه تحتها، وبعدهم القايمة اللي الجاي فيها الأول.
 * الجلسة اللي فاتت مكتوب عليها «فاتت» بالكلام، مش بلون، وقارئ الشاشة بيقولها في وصف الصف.
 *
 * The session table: the session's fields on top, the reminder choice under them, then the list with
 * the coming sessions first. A past session says "passed" in words, not in colour, and the screen
 * reader says it in the row's description.
 */
@Composable
fun SessionScreen(state: SessionViewModel.UiState, actions: SessionActions) {
    val c = LocalMaatColors.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        MaatSectionTitle(stringResource(R.string.session_add_h))
        LawyerField(
            label = stringResource(R.string.session_field_day),
            value = state.day,
            onChange = actions::onDayChange,
            tag = "session_day"
        )
        LawyerField(
            label = stringResource(R.string.session_field_time),
            value = state.time,
            onChange = actions::onTimeChange,
            tag = "session_time"
        )
        LawyerField(
            label = stringResource(R.string.session_field_court),
            value = state.court,
            onChange = actions::onCourtChange,
            tag = "session_court"
        )
        LawyerField(
            label = stringResource(R.string.session_field_client),
            value = state.client,
            onChange = actions::onClientChange,
            tag = "session_client"
        )
        LawyerField(
            label = stringResource(R.string.session_field_note),
            value = state.note,
            onChange = actions::onNoteChange,
            tag = "session_note",
            multiline = true
        )

        MaatSectionTitle(stringResource(R.string.session_lead_h))
        for (lead in SessionLead.shown) {
            LawyerToggle(
                text = stringResource(lead.labelRes),
                checked = state.leadMinutes == lead.minutes,
                onToggle = { actions.onLeadChange(lead.minutes) },
                tag = "session_lead_" + lead.minutes
            )
        }

        if (state.error != 0) {
            Text(
                text = stringResource(state.error),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("session_error")
            )
        }
        if (state.notice != 0) {
            Text(
                text = stringResource(state.notice),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("session_notice")
            )
        }

        LawyerAction(
            text = stringResource(
                if (state.editingId.isEmpty()) R.string.session_add else R.string.session_save
            ),
            primary = true,
            onClick = actions::onSave,
            tag = "session_save"
        )
        if (state.editingId.isNotEmpty()) {
            LawyerAction(
                text = stringResource(R.string.session_cancel_edit),
                primary = false,
                onClick = actions::onCancelEdit,
                tag = "session_cancel_edit"
            )
        }

        MaatSectionTitle(stringResource(R.string.session_list_h))
        if (state.rows.isEmpty() && !state.loading) {
            Text(
                text = stringResource(R.string.session_empty),
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("session_empty")
            )
        }
        for (row in state.rows) {
            val session = row.session
            val whenLine = SessionTimes.dayLine(session.day) + "، " + SessionTimes.timeLine(session.time)
            val head = if (row.past) stringResource(R.string.session_past) + " · " + whenLine else whenLine
            val court = session.court.ifBlank { stringResource(R.string.session_no_court) }
            val client = session.clientName.ifBlank { stringResource(R.string.session_no_client) }
            LawyerRow(
                text = head + "\n" + court + " · " + client,
                description = stringResource(R.string.session_row, head, court, client),
                tag = "session_" + session.id,
                onClick = { actions.onOpen(session.id) }
            )
            LawyerAction(
                text = stringResource(R.string.session_delete),
                primary = false,
                onClick = { actions.onAskDelete(session.id) },
                tag = "session_delete_" + session.id
            )
        }

        Text(
            text = stringResource(R.string.session_local_note),
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).testTag("session_local_note")
        )
    }

    if (state.askingDelete.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = actions::onCancelDelete,
            title = { Text(stringResource(R.string.session_delete_title)) },
            text = { Text(stringResource(R.string.session_delete_ask, state.askingDeleteLabel)) },
            confirmButton = {
                TextButton(onClick = actions::onConfirmDelete) {
                    Text(stringResource(R.string.session_delete_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = actions::onCancelDelete) {
                    Text(stringResource(R.string.session_delete_no))
                }
            },
            modifier = Modifier.testTag("session_delete_dialog")
        )
    }
}
