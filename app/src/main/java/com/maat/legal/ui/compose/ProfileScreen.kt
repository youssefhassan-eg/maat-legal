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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** زر في صفحة الحساب: اسمه المكتوب، ووسمه اللي الاختبار بيدور عليه. / A button: its label and its test tag. */data class ProfileButton(val label: String, val tag: String)

/**
 * كل اللي صفحة الحساب بتحتاجه جاهز كنصوص، والنشاط هو اللي بيجيبها من الموارد ويحدّ ثها.
 */
class ProfileUiState(
    val signedOut: Boolean,
    val signedOutLine: String,
    nameLine: String,
    emailValue: String,
    details: List<ProfileDetail>,
    val editLabel: String,
    val roleLine: String,
    val verifiedLine: String,
    /** سطر كود الحساب، وفاضي للمعلم. / The account code line, empty for a teacher. */
    val codeLine: String,
    val progressHeading: String,
    val progressLine: String?,
    val nameHeading: String,
    val nameHint: String,
    val nameSaveLabel: String,
    val teacherHeading: String,
    val teacherRequestLabel: String,
    val teacherToolsHeading: String,
    val signOutLabel: String,
    name: String,
    teacherState: String,
    showTeacherRequest: Boolean,
    showResend: Boolean,
    resendLabel: String,
    tools: List<ProfileButton>
) {
    /** الاسم اللي بيتكتب في الخانة. / The name typed into the field. */
    var name by mutableStateOf(name)

    /** الاسم والبريد والخمس قيم بيتحدّثوا لما ييجي مستند الحساب من فايرستور. */
    var nameLine by mutableStateOf(nameLine)
    var emailValue by mutableStateOf(emailValue)
    var details by mutableStateOf(details)

    /** رسالة حفظ الاسم. / The name-save message. */
    var nameStatus by mutableStateOf("")

    /** حالة طلب المعلم، وبيان الزرار. / The teacher-request state and whether its button shows. */
    var teacherState by mutableStateOf(teacherState)
    var teacherRequestVisible by mutableStateOf(showTeacherRequest)

    /** سطر رابط التفعيل وحالته، والزرار بيتقفل وهو بيبعت. / The activation link line, its state, and the busy flag. */
    val showResend: Boolean = showResend
    val resendLabel: String = resendLabel
    var resendStatus by mutableStateOf("")
    var resendEnabled by mutableStateOf(true)

    /** أدوات المعلم. / The teacher's tools. */
    val tools: List<ProfileButton> = tools
}

/** سطر بيانات بعنوانه: العنوان والقيمة في سطر واحد، وبيتقري لوحده. */
data class ProfileDetail(val tag: String, val line: String)

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
interface ProfileActions {
    fun onNameChange(name: String)
    fun onSaveName()
    fun onRequestTeacher()
    fun onResendVerification()
    fun onSignOut()
    fun onOpenTool(tag: String)
    /** يفتح شاشة تعديل الملف الشخصي. / Opens the profile edit screen. */
    fun onEditProfile()
}

@Composable
fun ProfileScreen(state: ProfileUiState, actions: ProfileActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        if (state.signedOut) {
            Line(state.signedOutLine, "profile_signed_out")
            return@Column
        }
        Line(state.nameLine, "profile_name", bold = true)
        // البريد في سطر عنوانه زي باقي السطور، والقيمة بتبدأ من اليمين معاه.
        // The address shares its label's line like the other lines, and the value starts from the
        // right with it.
        Line(state.emailValue, "profile_email")
        // الخمس قيم بعناوينها: النوع وتاريخ الميلاد وكفيف أو مبصر تحت الاسم والبريد، كل واحدة سطر
        // لوحده بيتقري عند قارئ الشاشة بعنوانه.
        // The five values with their labels: gender, birthdate and blind or sighted under the name
        // and the address, each on its own line that the screen reader reads with its label.
        for (d in state.details) Line(d.line, d.tag)
        // زرار التعديل: بيفتح شاشة تعديل كاملة، واسمه المسموع هو نفسه المكتوب عليه.
        // The edit button: it opens a full edit screen, and its spoken name is its own label.
        ActionButton(state.editLabel, "profile_edit", onClick = actions::onEditProfile)
        Line(state.roleLine, "profile_role")
        Line(state.verifiedLine, "profile_verified")

        if (state.showResend) {
            ActionButton(state.resendLabel, "profile_resend_verify", enabled =state.resendEnabled) {
                actions.onResendVerification()
            }
            if (state.resendStatus.isNotBlank()) {
                StatusLine(state.resendStatus, "profile_resend_status")
            }
        }

        if (state.progressLine != null) {
            SectionTitle(state.progressHeading)
            Line(state.progressLine, "profile_progress")
        }

        SectionTitle(state.nameHeading)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (state.name.isEmpty()) {
                Text(text = state.nameHint, color = c.textSecondary, fontSize = 16.sp)
            }
            BasicTextField(
                value = state.name,
                onValueChange = {
                    state.name = it
                    actions.onNameChange(it)
                },
                textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                cursorBrush = SolidColor(c.heading),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_field")
                    .semantics { contentDescription = state.nameHint }
            )
        }
        ActionButton(state.nameSaveLabel, "profile_name_save", onClick = actions::onSaveName)
        if (state.nameStatus.isNotBlank()) {
            StatusLine(state.nameStatus, "profile_name_status")
        }
        // كود الحساب: سطر لوحده تحت قسم الاسم، ومعاه إنه هو اللي الدخول بيحصل بيه، فالقارئ الصوتي
        // يفهمه لوحده. مكانه هنا مش فوق، عشان خانة الاسم وزرار حفظه يفضلوا على الشاشة من غير سكرول
        // على ٣٦٠×٨٠٠.
        // The account code: a line of its own below the name section that says it is what the person
        // signs in with, so the screen reader understands it alone. It sits here and not above so the
        // name field and its save button stay on screen without scrolling at 360x800.
        if (state.codeLine.isNotBlank()) Line(state.codeLine, "profile_code")

        if (!state.tools.isEmpty() || state.teacherState.isNotEmpty() || state.teacherRequestVisible) {
            SectionTitle(state.teacherHeading)
            if (state.teacherState.isNotBlank()) {
                StatusLine(state.teacherState, "profile_teacher_state")
            }
            if (state.teacherRequestVisible) {
                ActionButton(state.teacherRequestLabel, "profile_teacher_request", onClick =actions::onRequestTeacher)
            }
        }

        if (state.tools.isNotEmpty()) {
            SectionTitle(state.teacherToolsHeading)
            for (tool in state.tools) {
                ActionButton(tool.label, tool.tag) { actions.onOpenTool(tool.tag) }
            }
        }

        ActionButton(state.signOutLabel, "profile_signout", onClick = actions::onSignOut)
        Box(Modifier.padding(bottom = 24.dp))
    }
}
/** سطر نص عادي، بيتقري لوحده عند قارئ الشاشة. / An ordinary line, read as its own item. */
@Composable
private fun Line(text: String, tag: String, bold: Boolean = false) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.text,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp)
            .semantics { contentDescription = text }
            .testTag(tag)
    )
}

/** سطر حالة بيتعلن لوحده لما يتغير. / A state line that announces itself when it changes. */@Composable
private fun StatusLine(text: String, tag: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.textSecondary,
        fontSize = 15.sp,
        lineHeight = 23.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(tag)
    )
}

/** عنوان قسم ذهبي صغير. / A small gold section title. */
@Composable
private fun SectionTitle(text: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.heading,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 4.dp)
            .semantics { heading(); contentDescription = text }
    )
}

/** زر بإطار، واسمه المسموع هو نفسه المكتوب عليه، ومساحته ٦٥ نقطة على الأقل. */
/** An outlined button whose spoken name is its label, with a target of at least 56dp. */@Composable
private fun ActionButton(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.accent2, fontSize = 17.sp, fontWeight =FontWeight.Medium)
    }
}
