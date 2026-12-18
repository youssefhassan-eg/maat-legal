package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.ClientFileViewModel

/**
 * ملف الموكل: اسمه وكوده فوق، وبعده نوتة المحامي عليه (بتتحفظ لوحدها)، وبعدها قضاياه، وتحتها
 * خانات قضية جديدة.
 *
 * A client's file: the name and code on top, then the lawyer's note on the client (which saves
 * itself), then their cases, and under them the fields for a new case.
 */
@Composable
fun ClientFileScreen(
    state: ClientFileViewModel.UiState,
    onNoteChange: (String) -> Unit,
    onAddCase: (title: String, caseType: String, court: String, number: String) -> Unit,
    onOpenCase: (String) -> Unit
) {
    val c = LocalMaatColors.current
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("") }
    var court by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        if (state.missing) {
            Text(
                text = stringResource(R.string.client_missing),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().testTag("client_missing")
            )
            return@Column
        }

        val client = state.client
        if (client != null) {
            Text(
                text = client.name,
                color = c.accent2,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 30.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .semantics { heading() }
            )
            Text(
                text = stringResource(R.string.client_code_line, client.code),
                color = c.textSecondary,
                fontSize = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("client_code")
            )
        }

        MaatSectionTitle(stringResource(R.string.client_note_h))
        LawyerField(
            label = stringResource(R.string.client_note_hint),
            value = state.note,
            onChange = onNoteChange,
            tag = "client_note",
            multiline = true
        )
        Text(
            text = stringResource(R.string.lawyer_autosave),
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("client_autosave")
        )

        MaatSectionTitle(stringResource(R.string.client_cases_h))
        if (state.cases.isEmpty()) {
            Text(
                text = stringResource(R.string.client_no_cases),
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("client_no_cases")
            )
        }
        for (row in state.cases) {
            val line = stringResource(R.string.client_case_row, row.title, row.court)
            LawyerRow(
                text = row.title + if (row.court.isBlank()) "" else "\n" + row.court,
                description = line,
                tag = "client_case_" + row.id,
                onClick = { onOpenCase(row.id) }
            )
        }

        MaatSectionTitle(stringResource(R.string.client_add_case_h))
        LawyerField(
            label = stringResource(R.string.case_field_title),
            value = title,
            onChange = { title = it },
            tag = "client_new_case_title"
        )
        LawyerField(
            label = stringResource(R.string.case_field_type),
            value = kind,
            onChange = { kind = it },
            tag = "client_new_case_type"
        )
        LawyerField(
            label = stringResource(R.string.case_field_court),
            value = court,
            onChange = { court = it },
            tag = "client_new_case_court"
        )
        LawyerField(
            label = stringResource(R.string.case_field_number),
            value = number,
            onChange = { number = it },
            tag = "client_new_case_number"
        )
        if (state.needsCaseTitle) {
            Text(
                text = stringResource(R.string.client_case_title_required),
                color = c.accent2,
                fontSize = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("client_needs_case_title")
            )
        }
        LawyerAction(
            text = stringResource(R.string.client_add_case),
            primary = true,
            onClick = { onAddCase(title, kind, court, number) },
            tag = "client_add_case"
        )
    }
}
