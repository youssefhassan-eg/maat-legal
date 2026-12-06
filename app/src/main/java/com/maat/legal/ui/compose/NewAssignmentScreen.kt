package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * كل اللي شاشة الواجب الجديد بتحتاجه جاهز كنصوص، والنشاط هو اللي بيجيبها من الموارد ويحدّ ثها.
 *
 * Everything the new-assignment screen shows, ready as text; the activity fills it from resources
 * and keeps it up to date.
 */
class NewAssignmentUiState(
    val teacherOnlyLine: String,
    val titleHint: String,
    val saveLabel: String
) {
    /** الحساب مش معلم: الشاشة بتقول كده وبس. / Not a teacher: the screen says so and stops there. */
    var teacherOnly by mutableStateOf(false)

    /** العنوان اللي بيتكتب. / The title being typed. */
    var title by mutableStateOf("")

    /** سطور الأزرار الأربعة. / The four picker lines. */
    var kindLabel by mutableStateOf("")
    var targetLabel by mutableStateOf("")
    var dueLabel by mutableStateOf("")
    var studentsLabel by mutableStateOf("")

    /** سطر الحالة، بيتقري لوحده لما يتغير. / The state line, announced when it changes. */
    var status by mutableStateOf("")
}

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
interface NewAssignmentActions {
    fun onTitleChange(title: String)
    fun onPickKind()
    fun onPickTarget()
    fun onPickDue()
    fun onPickStudents()
    fun onSave()
}

@Composable
fun NewAssignmentScreen(state: NewAssignmentUiState, actions: NewAssignmentActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        // «تكليف جديد» مكتوب في الشريط فوق، فمش بيتكرر هنا تاني.
        // The bar above already says "new assignment", so it is not repeated here.
        if (state.teacherOnly) {
            Text(
                text = state.teacherOnlyLine,
                color = c.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = state.teacherOnlyLine }
                    .testTag("new_teacher_only")
            )
            return@Column
        }

        // خانة العنوان: نفس شكل خانة الاسم في صفحة الحساب.
        // The title field: the same shape as the name field on the account page.
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = state.title,
                onValueChange = actions::onTitleChange,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                cursorBrush = SolidColor(c.accent2),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_title")
                    .semantics { contentDescription = state.titleHint }
            )
            if (state.title.isEmpty()) {
                Text(text = state.titleHint, color = c.textSecondary, fontSize = 17.sp)
            }
        }

        PickerButton(state.kindLabel, "new_kind", actions::onPickKind)
        PickerButton(state.targetLabel, "new_target", actions::onPickTarget)
        PickerButton(state.dueLabel, "new_due", actions::onPickDue)
        PickerButton(state.studentsLabel, "new_students", actions::onPickStudents)
        PrimaryButton(state.saveLabel, "new_save", actions::onSave)

        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("new_status")
            )
        }
    }
}

/** زر اختيار بإطار دهبي، واسمه المسموع هو نفسه المكتوب. / An outlined picker whose spoken name is its label.*/
@Composable
private fun PickerButton(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.accent2, fontSize = 17.sp, fontWeight =FontWeight.Medium)
    }
}

/** زر الحفظ: دهبي مملّي. / The save button: filled gold. */
@Composable
private fun PrimaryButton(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.onAccent, fontSize = 17.sp, fontWeight =FontWeight.Medium)
    }
}
