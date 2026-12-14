package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions

/**
 * شاشة تعديل الملف الشخصي على كومبوز: الاسم والنوع وتاريخ الميلاد والإبصار، والمحافظة والجامعة
 * كاختيارين، والكلية نص ثابت.
 *
 * The edit-profile screen in Compose: name, gender, birthdate and sight, the governorate and the
 * university as two choices, and the faculty as a fixed line.
 *
 * الشاشة مالهاش أي شغل في الخلفية: بترسم الحالة اللي جاية من النشاط، وكل تعديل بيرجع للنشاط.
 *
 * The screen runs nothing in the background: it draws the state the activity hands it, and every
 * edit goes back to the activity.
 */
@Suppress("LongParameterList")
class EditProfileUiState(
    val intro: String,
    val nameLabel: String,
    val genderLabel: String,
    val maleLabel: String,
    val femaleLabel: String,
    val birthLabel: String,
    val birthSetFormat: String,
    val sightLabel: String,
    val blindLabel: String,
    val sightedLabel: String,
    val pickGovernorate: String,
    val pickUniversity: String,
    val facultyLine: String,
    val saveLabel: String
) {
    var name by mutableStateOf("")
    var gender by mutableStateOf("")
    var birth by mutableStateOf("")
    var sight by mutableStateOf("")
    var governorate by mutableStateOf("")
    var university by mutableStateOf("")

    /** رسالة الحفظ أو الخطأ. النشاط هو اللي بيعلنها عبر AccessibilityHelper، مش النص نفسه. */
    /** The save or error line. The activity announces it through AccessibilityHelper, not the text itself. */
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
}

interface EditProfileActions {
    fun onNameChange(text: String)
    fun onGender(value: String)
    fun onPickBirth()
    fun onSight(value: String)
    fun onPickGovernorate()
    fun onPickUniversity()
    fun onSave()
}

@Composable
fun EditProfileScreen(state: EditProfileUiState, actions: EditProfileActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(state.intro, style = MaterialTheme.typography.bodyLarge)

        val nameFocus = androidx.compose.runtime.remember { FocusRequester() }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            // التركيز على خانة الاسم أول ما الشاشة تفتح، زي الشاشة القديمة.
            // Focus the name field as the screen opens, the way the old screen did.
            runCatching { nameFocus.requestFocus() }
        }
        OutlinedTextField(
            value = state.name,
            onValueChange = { actions.onNameChange(it) },
            label = { Text(state.nameLabel) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth().testTag("edit_name").focusRequester(nameFocus)
        )

        Text(
            state.genderLabel,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        Choice(state.maleLabel, state.gender == "male", "choice_gender_male") { actions.onGender("male") }
        Choice(state.femaleLabel, state.gender == "female", "choice_gender_female") { actions.onGender("female") }

        OutlinedButton(
            onClick = { actions.onPickBirth() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit_birth")
        ) {
            Text(
                if (state.birth.isBlank()) state.birthLabel
                else state.birthSetFormat.format(state.birth)
            )
        }

        Text(
            state.sightLabel,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        Choice(state.blindLabel, state.sight == "blind", "choice_sight_blind") { actions.onSight("blind") }
        Choice(state.sightedLabel, state.sight == "sighted", "choice_sight_sighted") { actions.onSight("sighted") }

        OutlinedButton(
            onClick = { actions.onPickGovernorate() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit_governorate")
        ) {
            Text(state.governorate.ifBlank { state.pickGovernorate })
        }
        OutlinedButton(
            onClick = { actions.onPickUniversity() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit_university")
        ) {
            Text(state.university.ifBlank { state.pickUniversity })
        }

        Text(
            state.facultyLine,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("edit_faculty")
        )

        Text(state.message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("edit_message"))

        Button(
            onClick = { actions.onSave() },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit_save")
        ) { Text(state.saveLabel) }
    }
}

/** اختيار واحد: بيقرا حالته ولقبه مرة واحدة، ومقفول على الدور الصحيح. / One choice, with its state and role read once. */
@Composable
private fun Choice(label: String, selected: Boolean, tag: String, onPick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onPick)
            .semantics { contentDescription = label }
            .sizeIn(minHeight = 48.dp)
            .testTag(tag)
            .padding(vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
