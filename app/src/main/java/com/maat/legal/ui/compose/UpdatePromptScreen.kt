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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * شاشة سؤال التحديث عند فتح التطبيق: الجديد والإصلاحات الأول، وبعدها «نعم» أو «لا».
 *
 * الترتيب مقصود: الشخص بيقرأ اللي اتغيّر قبل ما يقرر، فالعنوان ورقم النسخة، وتحتهما «الجديد في النسخة»
 * كفقرات قصيرة في منطقة بتتسكرول لو طالت، وبعدها الزرارين. الفقرات نص عادي من غير ماركداون، فقارئ
 * الشاشة بيقراها كلام عادي بالترتيب.
 *
 * The update question screen on launch: what is new and what was fixed first, then "yes" or "no".
 *
 * The order is deliberate: the person reads what changed before deciding, so the heading and the
 * version name, then "what is new in this version" as short paragraphs in a region that scrolls when
 * it is long, and then the two buttons. The paragraphs are plain text with no Markdown, so the
 * screen reader reads them as ordinary words in order.
 */
data class UpdatePromptUi(
    /** عنوان الشاشة. / The screen's heading. */
    val heading: String,
    /** سطر رقم النسخة، أو فاضي لما الإصدار مش ناشر رقم نسخة. / The version line, empty when the release publishes no version name. */
    val versionText: String,
    /** سؤال التحديث: نسختك الحالية كذا، هل تريد التحديث؟ / The update question: your version is this, update? */
    val question: String,
    /** عنوان منطقة الملاحظات. / The notes region's heading. */
    val notesHeading: String,
    /** الملاحظات فقرات قصيرة جاهزة للعرض. / The notes as short paragraphs ready to show. */
    val notes: List<String>,
    /** بتظهر مكان الملاحظات لما الإصدار مش ناشر تفاصيل. / Shown in the notes' place when the release publishes none. */
    val notesUnavailable: String?
)

/** الأفعال اللي الشاشة بتناديها، والنشاط هو اللي بينفذها. / The actions the screen calls; the activity runs them. */
interface UpdatePromptActions {
    fun onYes()
    fun onNo()
}

/** وسوم الاختبار: الشاشة بتتلاقى من غير الاعتماد على نصها. / Test tags, so a check finds the screen by role, not by words. */
object UpdatePromptTags {
    const val HEADING = "update_prompt_heading"
    const val NOTES_HEADING = "update_notes_heading"
    const val NOTES = "update_notes"
    const val YES = "update_prompt_yes"
    const val NO = "update_prompt_no"
}

@Composable
fun UpdatePromptScreen(ui: UpdatePromptUi, actions: UpdatePromptActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = ui.heading,
            color = c.heading,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(UpdatePromptTags.HEADING)
                .semantics { heading(); contentDescription = ui.heading }
        )
        if (ui.versionText.isNotBlank()) {
            Text(
                text = ui.versionText,
                color = c.text,
                fontSize = 17.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Text(
            text = ui.question,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        )

        // الملاحظات منطقة لوحدها: عنوانها مقروء، وفقراتها بتتسكرول لو طالت، والزرارين بيفضلوا تحت
        // في متناول اليد. والأرقام اللي جوه الملاحظات هي اللي ناشرها صاحب التطبيق، مش رقم بناء.
        // The notes are their own region: their heading is read, their paragraphs scroll when long,
        // and the two buttons stay reachable underneath. The numbers inside the notes are the
        // publisher's own, not a build number.
        Text(
            text = ui.notesHeading,
            color = c.heading,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .testTag(UpdatePromptTags.NOTES_HEADING)
                .semantics { heading(); contentDescription = ui.notesHeading }
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .testTag(UpdatePromptTags.NOTES)
        ) {
            ui.notes.forEach { paragraph ->
                Text(
                    text = paragraph,
                    color = c.text,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
            ui.notesUnavailable?.let { line ->
                Text(
                    text = line,
                    color = c.textSecondary,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        }

        GoldButton(
            label = stringResource(R.string.update_prompt_yes),
            onClick = actions::onYes,
            tag = UpdatePromptTags.YES
        )
        SettingsActionRow(stringResource(R.string.update_prompt_no), UpdatePromptTags.NO, actions::onNo)
    }
}
