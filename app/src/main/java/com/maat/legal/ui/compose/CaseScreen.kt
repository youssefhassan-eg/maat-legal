package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.CaseViewModel

/**
 * شاشة القضية: العنوان والمحكمة والرقم، وبعدهم شرح القضية وخانة الملاحظات. كلهم بيتحفظوا لوحدهم
 * وانت بتكتب، فالمحامي بيقفل الشاشة في أي لحظة والنص موجود.
 *
 * The case screen: the title, court and number, then the case description and the notes field. They
 * all save themselves as the lawyer types, so the screen can be closed at any moment and the text is
 * there.
 */
@Composable
fun CaseScreen(
    state: CaseViewModel.UiState,
    onTitleChange: (String) -> Unit,
    onCaseTypeChange: (String) -> Unit,
    onCourtChange: (String) -> Unit,
    onNumberChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onNoteChange: (String) -> Unit
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        if (state.missing) {
            Text(
                text = stringResource(R.string.case_missing),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().testTag("case_missing")
            )
            return@Column
        }

        LawyerField(
            label = stringResource(R.string.case_field_title),
            value = state.title,
            onChange = onTitleChange,
            tag = "case_title"
        )
        LawyerField(
            label = stringResource(R.string.case_field_type),
            value = state.caseType,
            onChange = onCaseTypeChange,
            tag = "case_type"
        )
        LawyerField(
            label = stringResource(R.string.case_field_court),
            value = state.court,
            onChange = onCourtChange,
            tag = "case_court"
        )
        LawyerField(
            label = stringResource(R.string.case_field_number),
            value = state.number,
            onChange = onNumberChange,
            tag = "case_number"
        )

        MaatSectionTitle(stringResource(R.string.case_desc_h))
        LawyerField(
            label = stringResource(R.string.case_desc_hint),
            value = state.description,
            onChange = onDescriptionChange,
            tag = "case_description",
            multiline = true
        )

        MaatSectionTitle(stringResource(R.string.case_note_h))
        LawyerField(
            label = stringResource(R.string.case_note_hint),
            value = state.note,
            onChange = onNoteChange,
            tag = "case_note",
            multiline = true
        )

        Text(
            text = stringResource(R.string.lawyer_autosave),
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("case_autosave")
        )
    }
}
