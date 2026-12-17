package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.util.toArabicDigits

/**
 * شاشات الدليل الثلاث: جولة أول التشغيل، وفهرس المهام، وموضوع واحد.
 *
 * كلها شاشات كاملة بلا صور ولا فقاعات، وفي كل واحدة عنوان واحد موسوم عنوانًا، وترتيب أزرار ثابت.
 * والنصوص كلها موارد، فما فيش جملة مكتوبة هنا.
 *
 * The guide's three screens: the first-run tour, the task index, and one topic. All are full
 * screens with no images and no bubbles, each with one heading and a fixed button order, and every
 * string is a resource, so no sentence is written here.
 */

/** حالة شاشة واحدة من الجولة. / One tour screen's state. */
data class GuideTourUi(
    val title: String,
    /** الجملة المسموعة للعنوان: «الخطوة ٢ من ٥: ابحث عن مادة». / The heading's spoken sentence. */
    val spokenTitle: String,
    val stepLabel: String,
    val sentence: String,
    val points: List<String>,
    val index: Int,
    val total: Int
)

/** ما تطلبه شاشة الجولة من النشاط. / What the tour screen asks the activity to do. */
class GuideTourActions(
    val onPrev: () -> Unit,
    val onNext: () -> Unit,
    val onFinish: () -> Unit,
    val onSkip: () -> Unit
)

/** صف في الفهرس: المهمة، ومن أين تبدأ. / One index row: the task and where it starts. */
data class GuideRowUi(val id: String, val title: String, val start: String)

/** مجموعة في الفهرس، بعنوانها وصفوفها. / One index group. */
data class GuideGroupUi(val id: String, val heading: String, val rows: List<GuideRowUi>)

/** خطأ وحلّه في شاشة الموضوع. / One problem and its fix on a topic screen. */
data class GuideProblemUi(val what: String, val fix: String)

/** موضوع واحد كما يُعرض. / One topic as drawn. */
data class GuideTopicUi(
    val title: String,
    val start: String,
    val steps: List<String>,
    val heard: List<String>,
    val problems: List<GuideProblemUi>,
    val roles: String?
)

/**
 * الجولة: عنوان موسوم، وسطر الخطوة، والجملة، والنقاط، ثم «السابق» و«التالي» أو «إنهاء»،
 * و«تخطي الدليل» فوق. التركيز ينتقل إلى العنوان عند كل شاشة، فلا يبدأ من أول الشاشة في كل مرة.
 *
 * The tour: a heading, the step line, the sentence, the points, then "previous" and "next" or
 * "finish", with "skip the guide" above. Focus moves to the heading on every screen, so it never
 * starts from the top of the page again.
 */
@Composable
fun GuideTourScreen(state: GuideTourUi, actions: GuideTourActions) {
    val c = LocalMaatColors.current
    val focus = remember { FocusRequester() }
    // التركيز على العنوان عند كل شاشة، ومعاه رقم الخطوة في الوصف المسموع، فيتقال مرة واحدة.
    // Focus on the heading on every screen, with the step number in the spoken description, so it is
    // said once.
    LaunchedEffect(state.index) { runCatching { focus.requestFocus() } }
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            GuideButton(stringResource(R.string.guide_common_skip), "guide_skip", primary = false, onClick = actions.onSkip)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp)
        ) {
            Text(
                text = state.title,
                color = c.text,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .focusable()
                    .testTag("guide_step_title")
                    .semantics {
                        heading()
                        contentDescription = state.spokenTitle
                    }
            )
            Text(
                text = state.stepLabel,
                color = c.accent2,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .testTag("guide_step_counter")
                    // الرقم مقروء في وصف العنوان، فلا يتكرر مرتين على قارئ الشاشة.
                    // The number is read in the heading's description, so it is not said twice.
                    .clearAndSetSemantics { }
            )
            Text(
                text = state.sentence,
                color = c.text,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .testTag("guide_step_sentence")
            )
            state.points.forEachIndexed { i, point ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .testTag("guide_step_point_$i")
                ) {
                    Text(text = "•", color = c.accent2, fontSize = 18.sp)
                    Text(
                        text = point,
                        color = c.textSecondary,
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.index > 0) {
                GuideButton(stringResource(R.string.guide_common_prev), "guide_prev", primary = false, onClick = actions.onPrev)
            }
            Spacer(Modifier.weight(1f))
            if (state.index >= state.total - 1) {
                GuideButton(stringResource(R.string.guide_common_finish), "guide_finish", primary = true, onClick = actions.onFinish)
            } else {
                GuideButton(stringResource(R.string.guide_common_next), "guide_next", primary = true, onClick = actions.onNext)
            }
        }
    }
}

/**
 * فهرس الدليل: مقدمة، ثم مجموعات المهام تحت عناوينها، ثم «أعد الجولة».
 * The guide's index: an introduction, the task groups under their headings, then "replay the tour".
 */
@Composable
fun GuideIndexScreen(
    intro: String,
    groups: List<GuideGroupUi>,
    onOpen: (String) -> Unit,
    onReplayTour: () -> Unit
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = intro,
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("guide_index_intro")
        )
        groups.forEach { group ->
            MaatSectionTitle(group.heading, Modifier.testTag("guide_group_" + group.id))
            group.rows.forEach { row -> GuideIndexRow(row, onOpen) }
        }
        GoldButton(stringResource(R.string.guide_replay), onReplayTour)
    }
}

/** صف واحد في الفهرس: المهمة، وتحتها من أين تبدأ، والسطر كله يُلمس. */
@Composable
private fun GuideIndexRow(row: GuideRowUi, onOpen: (String) -> Unit) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .then(
                Modifier
                    .background(c.card, RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { onOpen(row.id) }
                    .testTag("guide_row_" + row.id)
                    .semantics(mergeDescendants = true) { contentDescription = row.title + ". " + row.start }
                    .padding(16.dp)
            )
    ) {
        Text(text = row.title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Text(
            text = row.start,
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/**
 * موضوع واحد: من أين تبدأ، ثم الخطوات مرقمة، ثم ما تسمعه، ثم الأخطاء وحلولها، ثم فروق الأدوار،
 * ثم «أعد الجولة».
 * One topic: where to start, the numbered steps, what is heard, the problems and their fixes, the
 * role differences, then "replay the tour".
 */
@Composable
fun GuideTopicScreen(topic: GuideTopicUi, onReplayTour: () -> Unit) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        MaatSectionTitle(stringResource(R.string.guide_section_start), Modifier.testTag("guide_topic_start"))
        Text(
            text = topic.start,
            color = c.text,
            fontSize = 17.sp,
            lineHeight = 27.sp,
            modifier = Modifier.fillMaxWidth().testTag("guide_topic_start_text")
        )
        MaatSectionTitle(stringResource(R.string.guide_section_steps), Modifier.testTag("guide_topic_steps"))
        topic.steps.forEachIndexed { i, step ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("guide_topic_step_$i")
            ) {
                Text(
                    text = (i + 1).toArabicDigits() + ".",
                    color = c.accent2,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = step,
                    color = c.text,
                    fontSize = 17.sp,
                    lineHeight = 27.sp,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        if (topic.heard.isNotEmpty()) {
            MaatSectionTitle(stringResource(R.string.guide_section_heard), Modifier.testTag("guide_topic_heard"))
            topic.heard.forEachIndexed { i, line ->
                Text(
                    text = "• " + line,
                    color = c.textSecondary,
                    fontSize = 16.sp,
                    lineHeight = 26.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("guide_topic_heard_$i")
                )
            }
        }
        if (topic.problems.isNotEmpty()) {
            MaatSectionTitle(stringResource(R.string.guide_section_problems), Modifier.testTag("guide_topic_problems"))
            topic.problems.forEachIndexed { i, problem ->
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("guide_topic_problem_$i")) {
                    Text(text = problem.what, color = c.text, fontSize = 16.sp, lineHeight = 26.sp)
                    Text(
                        text = stringResource(R.string.guide_problem_fix, problem.fix),
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        lineHeight = 25.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        topic.roles?.let { roles ->
            MaatSectionTitle(stringResource(R.string.guide_section_roles), Modifier.testTag("guide_topic_roles"))
            Text(
                text = roles,
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().testTag("guide_topic_roles_text")
            )
        }
        GoldButton(stringResource(R.string.guide_replay), onReplayTour)
    }
}

/** زر الدليل: ذهبي للأساسي، وبإطار للثانوي، وارتفاعه ٥٦ على الأقل. */
@Composable
private fun GuideButton(label: String, tag: String, primary: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .heightIn(min = 56.dp)
            .background(if (primary) c.accent else c.card, RoundedCornerShape(16.dp))
            .border(
                BorderStroke(1.dp, if (primary) c.accent else c.accent2),
                RoundedCornerShape(16.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary) Color(0xFF0A1830) else c.accent2,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
