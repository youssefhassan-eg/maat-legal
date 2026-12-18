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
import com.maat.legal.lawyer.sessions.SessionDraft
import com.maat.legal.lawyer.sessions.SessionLead
import com.maat.legal.lawyer.sessions.SessionRow
import com.maat.legal.lawyer.sessions.SessionTimes
import com.maat.legal.ui.SessionViewModel

/** أفعال شاشة الجلسات، مجمّعة عشان الشاشة تفضل عرض بس. / The screen's actions, so the screen stays display only. */
interface SessionActions {
    fun onFormChange(form: SessionDraft)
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
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        SessionFormSection(state.form, actions)
        SessionLeadSection(state.form, actions)
        SessionMessages(state)
        SessionSaveButtons(state, actions)
        SessionListSection(state, actions)
        SessionFooter()
    }

    if (state.askingDelete.isNotEmpty()) {
        SessionDeleteDialog(state.askingDeleteLabel, actions)
    }
}

/** خانات الجلسة: التاريخ والوقت والمحكمة والموكل والملاحظة. / The session's fields. */
@Composable
private fun SessionFormSection(form: SessionDraft, actions: SessionActions) {
    MaatSectionTitle(stringResource(R.string.session_add_h))
    LawyerField(
        label = stringResource(R.string.session_field_day),
        value = form.day,
        onChange = { actions.onFormChange(form.copy(day = it)) },
        tag = "session_day"
    )
    LawyerField(
        label = stringResource(R.string.session_field_time),
        value = form.time,
        onChange = { actions.onFormChange(form.copy(time = it)) },
        tag = "session_time"
    )
    LawyerField(
        label = stringResource(R.string.session_field_court),
        value = form.court,
        onChange = { actions.onFormChange(form.copy(court = it)) },
        tag = "session_court"
    )
    LawyerField(
        label = stringResource(R.string.session_field_client),
        value = form.clientName,
        onChange = { actions.onFormChange(form.copy(clientName = it)) },
        tag = "session_client"
    )
    LawyerField(
        label = stringResource(R.string.session_field_note),
        value = form.note,
        onChange = { actions.onFormChange(form.copy(note = it)) },
        tag = "session_note",
        multiline = true
    )
}

/** خيار التنبيه: أربع اختيارات، واحد بس مختار. / The reminder choice: four options, one chosen. */
@Composable
private fun SessionLeadSection(form: SessionDraft, actions: SessionActions) {
    MaatSectionTitle(stringResource(R.string.session_lead_h))
    for (lead in SessionLead.shown) {
        LawyerToggle(
            text = stringResource(lead.labelRes),
            checked = form.remindMinutes == lead.minutes,
            onToggle = { actions.onFormChange(form.copy(remindMinutes = lead.minutes)) },
            tag = "session_lead_" + lead.minutes
        )
    }
}

/** رسالة الخطأ أو رسالة النجاح، واحدة بس في المرة. / The error or the confirmation, one at a time. */
@Composable
private fun SessionMessages(state: SessionViewModel.UiState) {
    val c = LocalMaatColors.current
    val message = if (state.error != 0) state.error else state.notice
    if (message == 0) return
    Text(
        text = stringResource(message),
        color = c.accent2,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag(if (state.error != 0) "session_error" else "session_notice")
    )
}

/** أزرار الحفظ وإلغاء التعديل. / The save button and the cancel-edit button. */
@Composable
private fun SessionSaveButtons(state: SessionViewModel.UiState, actions: SessionActions) {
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
}

/** القايمة: الجاي الأول، واللي فات بعده، وكل صف بيتفتح للتعديل. / The list: coming first, then the past. */
@Composable
private fun SessionListSection(state: SessionViewModel.UiState, actions: SessionActions) {
    val c = LocalMaatColors.current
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
        SessionRowItem(row, actions)
    }
}

/** صف جلسة واحدة وزر حذفها. / One session row and its delete button. */
@Composable
private fun SessionRowItem(row: SessionRow, actions: SessionActions) {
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

/** السطر اللي بيقول إن الجلسات على الجهاز بس. / The line saying the sessions live on the device only. */
@Composable
private fun SessionFooter() {
    val c = LocalMaatColors.current
    Text(
        text = stringResource(R.string.session_local_note),
        color = c.textSecondary,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).testTag("session_local_note")
    )
}

/** تأكيد الحذف: زر الحذف وزر الرجوع، والقارئ بيقول تاريخ الجلسة في السؤال. */
/** The delete confirmation: a delete button and a back button, with the session's date read in the question. */
@Composable
private fun SessionDeleteDialog(label: String, actions: SessionActions) {
    AlertDialog(
        onDismissRequest = actions::onCancelDelete,
        title = { Text(stringResource(R.string.session_delete_title)) },
        text = { Text(stringResource(R.string.session_delete_ask, label)) },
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
