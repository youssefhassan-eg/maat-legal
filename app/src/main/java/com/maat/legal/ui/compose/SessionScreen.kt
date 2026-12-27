package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.lawyer.sessions.SessionDraft
import com.maat.legal.lawyer.sessions.SessionLead
import com.maat.legal.lawyer.sessions.SessionRow
import com.maat.legal.lawyer.sessions.SessionText
import com.maat.legal.ui.SessionViewModel

/** أفعال الجلسة نفسها: الحفظ والتعديل والحذف. / The session's own actions: saving, editing and deleting. */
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
 * أفعال ربط الموكل: البحث في الأرشيف، والاختيار، وشيل الاختيار، وتسجيل موكل جديد. منفصلة عن أفعال
 * الجلسة لأنها بتتعامل مع الأرشيف مش مع الجلسة.
 *
 * The client link's actions: the archive search, picking, clearing the pick, and registering a new
 * client. Kept apart from the session's actions because they work on the archive, not the session.
 */
interface SessionClientActions {
    fun onClientQueryChange(text: String)
    fun onPickClient(id: String)
    fun onClearClient()
    fun onCreateClient()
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
fun SessionScreen(
    state: SessionViewModel.UiState,
    actions: SessionActions,
    clientActions: SessionClientActions
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        SessionFormSection(state.form, linked = state.selectedClient, clientLoading = state.clientLoading, actions)
        SessionClientSection(state, clientActions)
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
private fun SessionFormSection(
    form: SessionDraft,
    linked: com.maat.legal.lawyer.ClientRow?,
    clientLoading: Boolean,
    actions: SessionActions
) {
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
    if (clientLoading) {
        // الملف بيتحمّل: الاسم ما يتكتبش قبل ما الصف يوصل، عشان مايتغيّرش في النص.
        // The file is loading: the name is not written before the row arrives, so it is not changed
        // halfway through.
        val c = LocalMaatColors.current
        Text(
            text = stringResource(R.string.session_client_loading),
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("session_client_name_locked")
        )
    } else if (linked != null) {
        // الجلسة المربوطة بملف موكل اسمها تاريخي: هو اللي اتسجل وقت الجلسة، ومفيش خانة تكتب اسم تاني.
        // ولو اسم الملف في الأرشيف اتغيّر بعد كده، السطر بيقول الاتنين مع بعض: اسم الملف الحالي،
        // والاسم المسجل اللي هيتحفظ. الاسم المسجل هو اللي في العنوان، مش اسمين متضاربين.
        // A session linked to a client file has a historical name: what was recorded when the session
        // was made, with no field to type another. If the archive's name changed since, the line says
        // both: the file's current name and the recorded name that gets saved. The recorded name is
        // the one in the title, never two names fighting over it.
        val c = LocalMaatColors.current
        val line = if (linked.name != form.clientName) {
            stringResource(R.string.session_client_name_hist, linked.name, form.clientName)
        } else {
            stringResource(R.string.session_client_name_locked, form.clientName)
        }
        Text(
            text = line,
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("session_client_name_locked")
        )
    } else {
        LawyerField(
            label = stringResource(R.string.session_field_client),
            value = form.clientName,
            onChange = { actions.onFormChange(form.copy(clientName = it)) },
            tag = "session_client"
        )
    }
    LawyerField(
        label = stringResource(R.string.session_field_note),
        value = form.note,
        onChange = { actions.onFormChange(form.copy(note = it)) },
        tag = "session_note",
        multiline = true
    )
}

/**
 * الموكل: بحث في أرشيف المحامي بالاسم أو الكود، والنتايج بتتختار، والمختار بيتقال باسمه وكوده.
 * ولو الموكل مش في الأرشيف، بيتسجل منه على طول. والاسم المكتوب في خانات الجلسة بيفضل شغال لو
 * المحامي مش عايز يربط الجلسة بملف.
 *
 * The client: a search in the lawyer's archive by name or code, the results are picked, and the pick
 * is read with its name and code. When the client is not in the archive, they are registered from
 * here at once. The name typed in the session's own field keeps working when the lawyer does not
 * want to link the session to a file.
 */
@Composable
private fun SessionClientSection(state: SessionViewModel.UiState, actions: SessionClientActions) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.session_client_h))

    val picked = state.selectedClient
    if (picked != null) {
        Text(
            text = stringResource(R.string.session_client_selected, picked.name, picked.code),
            color = c.text,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("session_client_picked")
        )
        LawyerAction(
            text = stringResource(R.string.session_client_clear),
            primary = false,
            onClick = actions::onClearClient,
            tag = "session_client_clear"
        )
        return
    }

    LawyerField(
        label = stringResource(R.string.session_client_search),
        value = state.clientQuery,
        onChange = actions::onClientQueryChange,
        tag = "session_client_query"
    )
    if (state.clientQuery.isBlank()) {
        // خانة فاضية: الشاشة بتقول المطلوب بدل ما تسرد الأرشيف كله كأنه نتيجة بحث.
        // An empty box: the screen says what it wants instead of listing the whole archive as if it
        // were a search result.
        Text(
            text = stringResource(R.string.session_client_hint),
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("session_client_hint")
        )
    }
    if (state.clientMatches.isEmpty()) {
        if (state.clientQuery.isNotBlank()) {
            Text(
                text = stringResource(R.string.session_client_none),
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("session_client_none")
            )
        }
    }
    // النتايج في قايمة بطول محدود: الشاشة بتفضل زي ما هي، والقايمة بتبني الصفوف اللي بتظهر بس.
    // The results sit in a list of bounded height: the screen stays as it is, and only the rows on
    // screen are built.
    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("session_client_results")) {
        items(state.clientMatches, key = { it.id }) { client ->
            LawyerRow(
                text = client.name + "\n" + stringResource(R.string.session_client_code, client.code),
                description = stringResource(R.string.session_client_pick, client.name, client.code),
                tag = "session_client_pick_" + client.id,
                onClick = { actions.onPickClient(client.id) }
            )
        }
    }
    if (state.clientSearchCapped && state.clientMatches.isNotEmpty()) {
        // النتايج بتقف عند حد: الشاشة بتقول إن دي نتايج بحث مش الأرشيف، والباقي بيتوصل بحرفين زيادة.
        // The results stop at a bound: the screen says these are search results, not the archive, and
        // two more letters reach the rest.
        Text(
            text = stringResource(R.string.session_client_search_cap),
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("session_client_search_cap")
        )
    }
    LawyerAction(
        text = stringResource(R.string.session_client_create),
        primary = false,
        onClick = actions::onCreateClient,
        tag = "session_client_create"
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
            .semantics { liveRegion = LiveRegionMode.Polite }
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
        tag = "session_save",
        enabled = !state.saving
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
    val whenLine = SessionText.dayLine(session.day) + "، " + SessionText.timeLine(session.time)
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
