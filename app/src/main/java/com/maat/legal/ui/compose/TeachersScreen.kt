package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * معلم في القايمة: اسمه، وسطر مكانه تحت الاسم، والجملة اللي قارئ الشاشة بيقولها لما يقف عليه.
 * A teacher in the list: the name, the place line under it, and the sentence the screen reader says
 * when it lands on the row.
 */
data class TeacherRowUi(
    val uid: String,
    val name: String,
    val line: String,
    val spoken: String
)

/**
 * كل اللي قايمة المعلمين محتاجاه جاهز كنصوص، زي باقي الشاشات.
 * Everything the teachers list needs, already as text, like the other screens.
 */
class TeachersUiState(
    val heading: String,
    val emptyLine: String,
    val openHint: String
) {
    /** سطر الحالة: عدد المعلمين بعد القراءة، أو سبب فشلها بالكود. / The status: the count, or why the read failed. */
    var status by mutableStateOf("")

    /** المعلمين، بالاسم. / The teachers, by name. */
    var rows by mutableStateOf<List<TeacherRowUi>>(emptyList())
}

/**
 * لون كارت المعلم. في الكحلي هو لون الكارت بتاع السمة. في الفاتح الكارت الأبيض على صفحة بيضا مش
 * كارت خالص — الطالب مش شايف غير الاسم على الخلفية — فالكارت بياخد الكريمي اللي الصفحة الفاتحة نفسها
 * بتتدرّج ليه، وده لون من لوحة الصفحة الفاتح نفسها مش لون جديد.
 *
 * The teacher card's colour. In navy it is the theme's card colour. In the light version a white card
 * on a white page is no card at all — the student sees a bare name on the background — so the card
 * takes the cream the light page itself fades into, a colour from the light page's own palette rather
 * than a new one.
 */
val LightTeacherCard = Color(0xFFF4E8CE)

/** كارت المعلم في السمة الحالية. / The teacher card in the current theme. */
fun teacherCardFill(c: MaatColors): Color = if (c.isDark) c.card else LightTeacherCard

/** اللي الشاشة بتطلبه من صاحبها. / What the screen asks of its owner. */
interface TeachersActions {
    /** فتح محادثة مع المعلم ده. / Open a conversation with this teacher. */
    fun onOpen(uid: String, name: String)
}

/**
 * قايمة المعلمين عند الطالب: كل حساب معلم، بالاسم، وتحته الكلية اللي هو كتبها، والضغط على الاسم
 * بيفتح محادثة معاه. الصف كله زرار واحد، فقارئ الشاشة بيقف عليه مرة واحدة ويسمع الاسم والمكان
 * وإنه بيتفتح بمحادثة. سطر الحالة فوق بيتقري لوحده لما يتغير، عشان يعرف إن القايمة وصلت وكام واحد.
 */
@Composable
fun TeachersScreen(state: TeachersUiState, actions: TeachersActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        MaatScreenHeading(state.heading)
        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("teachers_status")
            )
        }
        if (state.rows.isEmpty()) {
            Text(
                text = state.emptyLine,
                color = c.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = state.emptyLine }
                    .testTag("teachers_empty")
            )
            return@Column
        }
        val cardFill = teacherCardFill(c)
        state.rows.forEachIndexed { i, row ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardFill)
                    .border(BorderStroke(1.dp, cardFill), RoundedCornerShape(16.dp))
                    .semantics { contentDescription = row.spoken }
                    .clickable(onClickLabel = state.openHint, role = Role.Button) { actions.onOpen(row.uid, row.name) }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("teacher_row_$i")
            ) {
                Text(text = row.name, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (row.line.isNotBlank()) {
                    Text(text = row.line, color = c.textSecondary, fontSize = 15.sp, lineHeight = 22.sp)
                }
            }
        }
    }
}
