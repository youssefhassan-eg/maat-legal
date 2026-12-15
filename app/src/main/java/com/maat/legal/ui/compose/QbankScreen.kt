package com.maat.legal.ui.compose

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.maat.legal.R
import com.maat.legal.model.LawBadge

/** سؤال من الفهرس: صيغته، والمادة اللي بيشير لها، وعنوان قانونها، وشرحه المبسط. */
data class QbankRow(
    val question: String,
    val lawId: String,
    val number: String,
    val lawTitle: String,
    /** الشرح المبسط؛ فاضي يعني مفيش سطر شرح في الكارت. / The short explanation; empty means no line. */
    val explanation: String = "",
    /**
     * القانون اللي السؤال عليه ساري؟ الصف اللي على قانون لسه ما بدأش بيطلع بعد أسئلة النافذ.
     * Whether the question's law is in force; rows on a law that has not started come after them.
     */
    val lawInForce: Boolean = true,
    /**
     * فيه حاجة تتعلّم على القانون (حالة، أو نص مش مقابَل)؟ اللافتة نفسها بتيجي من [LawBadge].
     * Whether the law carries something worth marking (a state, or an unchecked text). The badge
     * itself comes from [LawBadge].
     */
    val lawWarn: Boolean = false,
    /**
     * سطر «ابحث في المواد» بدل نتيجة: بيتعرض لما مفيش سؤال مطابق، وبيعمل حاجة تانية لما يتفتح.
     * The "search the articles" row instead of a result: shown when no question matches, and it does
     * something else when opened.
     */
    val searchInstead: Boolean = false
)

/** سطر القانون في الكارت: لافتة الحالة لو فيه لافتة، وبعدها الاسم ورقم المادة. */
/** The card's law line: the state badge when there is one, then the name and the number. */
internal fun lawLine(row: QbankRow): String =
    LawBadge.prefix(row.lawInForce, row.lawWarn) + row.lawTitle + " · " + row.number

/** سطر القانون زي ما بيتقري بصوت: اللافتة لو لازمة، وبعدها الاسم ورقم المادة من غير فاصل. */
/** The law line as it is read aloud: the badge when needed, then the name and the number. */
internal fun lawLineSpoken(row: QbankRow): String =
    LawBadge.prefix(row.lawInForce, row.lawWarn) + row.lawTitle + " " + row.number

/**
 * ترتيب النتايج: أسئلة القوانين النافذة الأول، واللي لسه ما بدأش سريانه بعدها، وترتيب الصلة زي ما
 * هو جوه كل مجموعة (الفرز مستقر).
 *
 * Result order: questions on laws in force first, the ones not yet in force after them, with the
 * relevance order kept as it is inside each group (the sort is stable).
 */
internal fun inForceFirst(rows: List<QbankRow>): List<QbankRow> =
    rows.sortedBy { if (it.lawInForce) 0 else 1 }

/**
 * كل اللي شاشة بنك الأسئلة بتعرضه: سطر البحث، والنتايج، وعددها.
 * Everything the question-bank screen shows: the search line, the results, and their count.
 */
class QbankUiState(
    val heading: String,
    val intro: String,
    hint: String,
    /** النص النائب جوه الحقل الظاهر. / The placeholder inside the visible field. */
    val fieldHint: String,
    countLine: String,
    val emptyLine: String,
    /** تسمية سطر الشرح في الكارت. / The label above the explanation in the card. */
    val explanationLabel: String = ""
) {
    var hint by mutableStateOf(hint)
    var query by mutableStateOf("")
    var countLine by mutableStateOf(countLine)
    var rows by mutableStateOf<List<QbankRow>>(emptyList())
}

interface QbankActions {
    fun onQueryChange(text: String)
    fun onOpen(row: QbankRow)
}

/**
 * بنك الأسئلة كواجهة: بحث في صيغ الأسئلة اللي في الفهرس، وكل نتيجة بتوصل للمادة اللي السؤال
 * بيشير لها. مفيش أسئلة جديدة ومفيش اختيارات — دي صيغ موجودة مربوطة بمواد موجودة.
 */
@Composable
fun QbankScreen(state: QbankUiState, actions: QbankActions) {
    val c = LocalMaatColors.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // حقل البحث أول عنصر تحت الشريط العلوي، ظاهر بصندوق: ارتفاع ٤٨ على الأقل (مساحة اللمس الدنيا)، نصف قطر 30، حد 1.3 ذهبي شفاف،
        // والنص النائب جواه، وأيقونة بحث 23 على اليمين.
        // The search field is the first thing under the top bar, a visible box: at least 48 tall (the minimum touch area), 30 radius,
        // a 1.3 translucent gold edge, the placeholder inside it, and a 23 search mark on the right.
        QbankSearchField(state, actions)
        Text(
            text = state.intro,
            color = c.textSecondary,
            fontSize = 15.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        Text(
            text = if (state.query.isBlank()) "" else state.countLine,
            color = c.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 6.dp).testTag("qbank_count")
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.rows.isEmpty() && state.query.isNotBlank()) {
                item {
                    Text(
                        text = state.emptyLine,
                        color = c.textSecondary,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(top = 8.dp).testTag("qbank_empty")
                    )
                }
            }
            itemsIndexed(state.rows) { i, row ->
                // الشرح جزء من نفس الوصف، فالكارت بيتقري كوحدة واحدة: السؤال، وبعده الشرح كامل،
                // وبعده اسم القانون. مفيش `take` ولا سطر مقصوص: اللي في الفهرس بيتقري لآخره.
                // The explanation is part of the same description, so the card reads as one unit: the
                // question, then the whole explanation, then the law's name. Nothing is cut with
                // `take`: what the index holds is read to the end.
                val parts = ArrayList<String>()
                parts.add(row.question)
                if (row.explanation.isNotBlank()) {
                    parts.add(state.explanationLabel)
                    parts.add(row.explanation)
                }
                if (row.lawTitle.isNotBlank()) parts.add(lawLineSpoken(row))
                parts.add(state.heading)
                val spoken = parts.filter { it.isNotBlank() }.joinToString(". ")
                MaatCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { actions.onOpen(row) }
                        .semantics {
                            contentDescription = spoken
                            role = Role.Button
                        }
                        .testTag("qbank_row_" + i)
                ) {
                    Text(row.question, color = c.text, fontSize = 17.sp)
                    // سطر الشرح تحت السؤال، وفوقه تسميته. لو المدخل ملوش شرح، مفيش تسمية ولا سطر،
                    // والكارت بيفضل زي ما كان.
                    // The explanation sits under the question, with its label above it. A row with no
                    // explanation gets neither, and the card stays as it was.
                    if (row.explanation.isNotBlank()) {
                        Text(
                            text = state.explanationLabel,
                            color = c.heading,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        Text(
                            text = row.explanation,
                            color = c.text,
                            fontSize = 15.sp,
                            lineHeight = 23.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    // سطر القانون ورقم المادة بيتكتب لما يكون فيه قانون؛ سطر «ابحث في المواد» مالوش.
                    // The law and article line is written when there is a law; the "search the
                    // articles" row has none.
                    if (row.lawTitle.isNotBlank()) {
                        Text(
                            text = lawLine(row),
                            color = c.heading,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}


/**
 * خانة البحث في بنك الأسئلة: الصندوق والأيقونة والحقل. اتشالت من QbankScreen عشان الدالة
 * تفضل جوّه حد الطول.
 * The question bank search box: the field, the mark and the box around them. Split out of
 * QbankScreen so the function stays inside the length limit.
 */
@Composable
private fun QbankSearchField(state: QbankUiState, actions: QbankActions) {
    val c = LocalMaatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .testTag("qbank_search")
            .clip(RoundedCornerShape(30.dp))
            .border(1.3.dp, Color(0x61B08A2E), RoundedCornerShape(30.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // الأيقونة قبل الحقل، فهي أول عنصر في الصف — يعني على اليمين في العربي (سميرة، الجولة
        // التانية، البند ١٦). كانت بعد الحقل فطلعت على الشمال.
        // The mark comes before the field, so it is the first item of the row — the right in
        // Arabic (Samira, round two, item 16). It used to come after the field, which put it on
        // the left.
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = Color(0xFF8E6E1E),
            modifier = Modifier.size(23.dp)
        )
        BasicTextField(
            value = state.query,
            onValueChange = actions::onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .semantics { contentDescription = state.fieldHint },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.query.isBlank()) {
                        // سطر واحد: على ٣٢٠dp بخط ٢٠٠٪ كان بيلف جوه الصندوق الـ٤٨ ويطلع بره.
                        // One line: at 320dp with 200% font it wrapped inside the 48 box and spilled out.
                        Text(
                            state.fieldHint,
                            color = c.textSecondary,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    inner()
                }
            }
        )
    }
}
