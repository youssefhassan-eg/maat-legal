package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.Row
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role

/**
 * شاشة المنهج (اللغة القانونية): سطر الطالب في الأول، ثم تنبيه المعلم لو حسابه مش متأكد، ثم
 * )سطر الأعداد، وبعدهم الوحدات والدروس. كل درس بلاطة واحدة بتقول حالته (متاح / مقفول / قريبًا.
 *
 * The curriculum screen: the student's own line first, then the teacher's verification note when
 * it applies, then the counts line, then the units and their lessons. Every lesson is one tile that
 * says its own state (open, locked or coming soon).
 */
@Composable
fun CurriculumScreen(
    paragraph: String,
    passedLine: String,
    passed: Int,
    lessonTotal: Int,
    profileLine: String,
    teacherNote: String?,
    teacherNoteLine: String,
    hint: String,
    rows: List<Row>,
    onVerifySend: () -> Unit,
    onVerifyCheck: () -> Unit,
    teacherLine: String? = null
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
    ) {
        // الفقرة التوضيحية اللي فوق: الكورس ماشي بالترتيب وكل درس بيفتح اللي بعده.
        // The paragraph on top: the course runs in order and every lesson opens the next.
        run {
            Text(
                text = paragraph,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .semantics { contentDescription = paragraph }
                    .testTag("curriculum_paragraph")
            )
        }
        // المدرّس مالوش شريط تقدّم: مش طالب، فمفيش تقدّم يتقاس. سطره هو بيقف في نفس المكان.
        // A teacher has no progress bar: not a student, so there is no progress to measure. Their own
        // line stands in the same place, and the bar is not drawn for them at all.
        if (teacherLine != null) {
            Text(
                text = teacherLine,
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .semantics { contentDescription = teacherLine }
                    .testTag("curriculum_teacher")
            )
        }
        // شريط تقدم رفيع، وجنبه «دروس ناجحة: ٠ من ٨». النسبة بتتحسب من عدد الدروس الناجحة.
        // A thin progress bar with "passed lessons: 0 of 8" beside it, counted from the passed lessons.
        if (teacherLine == null) run {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        // المسار أفتح من الفواصل العادية، عشان الشريط يبان حتى وهو على صفر.
                        // The track is lighter than an ordinary divider so the bar shows even at zero.
                        .background(c.stroke)
                        .testTag("curriculum_progress")
                ) {
                    val fraction = if (lessonTotal <= 0) 0f else (passed.toFloat() /lessonTotal).coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(c.heading)
                        )
                    }
                }
                Text(
                    text = passedLine,
                    color = c.textSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .semantics { contentDescription = passedLine }
                        .testTag("curriculum_passed")
                )
            }
        }
        run {
            Text(
                text = profileLine,
                color = c.text,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .semantics { contentDescription = profileLine }
                    .testTag("curriculum_profile")
            )
        }
        if (teacherNote != null) {
            run {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.card)
                        .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = teacherNoteLine,
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("teacher_note")
                    )
                    OutlinedAction(
                        label = stringResource(R.string.verify_send),
                        tag = "verify_send",
                        onClick = onVerifySend
                    )
                    OutlinedAction(
                        label = stringResource(R.string.verify_check),
                        tag = "verify_check",
                        onClick = onVerifyCheck
                    )
                }
            }
        }
        run {
            Text(
                text = hint,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .semantics { contentDescription = hint }
                    .testTag("curriculum_hint")
            )
        }
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                // عنوان الوحدة بخط ذهبي زي الملف، مش عنوان أبيض عادي.
                // A unit title in the file's gold, not an ordinary white heading.
                if (row.isHeader) UnitTitle(row.text) else BrowseRow(row, index)
            }
        }
    }
}

@Composable
private fun OutlinedAction(label: String, tag: String, onClick: () -> Unit) {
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
            .testTag(tag)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.accent2, fontSize = 16.sp, fontWeight =FontWeight.Medium)
    }
}

/** عنوان وحدة: ذهبي وكبير، وبيتقري عنوان عند قارئ الشاشة. / A unit title: gold and large, read as a heading. */
@Composable
private fun UnitTitle(text: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.heading,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp)
            .semantics { heading(); contentDescription = text }
    )
}
