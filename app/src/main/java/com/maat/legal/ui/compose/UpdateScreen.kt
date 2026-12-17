package com.maat.legal.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * شاشة تنزيل التحديث جوه التطبيق.
 *
 * الشاشة مابتقراش ولا بتحسب حاجة: بتستقبل [UpdateUi] جاهزة من النشاط وترسمها. الحالة كلها في مكان
 * واحد، فالتنزيل بيكمل لو الشاشة اتعادت (تغيير خط أو ثيم) والنسبة اللي وصللها بتفضل معروضة.
 *
 * The in-app update download screen.
 *
 * The screen reads and computes nothing: it takes a ready [UpdateUi] from the activity and draws it.
 * All the state lives in one place, so a rebuilt screen (a font or theme change) keeps the download
 * running and keeps the percentage it reached on screen.
 */
data class UpdateUi(
    /** عنوان الشاشة فوق. / The screen's heading. */
    val heading: String,
    /** سطر رقم النسخة، أو فاضي لما الإصدار مش ناشر رقم نسخة. / The version line, empty when there is no version name. */
    val versionText: String,
    /**
     * الحالة اللي بتتعلن: «جارٍ التنزيل، ٤٠ بالمئة». بتتغير على خطوات بس، والمنطقة الحية بتخلي قارئ
     * الشاشة ينطقها لما تتغير.
     *
     * The state that is announced: "downloading, 40 percent". It changes on steps only, and the live
     * region makes the screen reader say it when it changes.
     */
    val statusText: String,
    /** النسبة الحالية للعدّاد الظاهر وشريط التقدم، أو null لما مفيش تنزيل شغال. */
    val percent: Int?,
    /** العدّاد الظاهر: «٤٧٪». / The visible counter: "47%". */
    val percentText: String,
    /** وصف شريط التقدم لقارئ الشاشة. / The progress bar's description for the screen reader. */
    val progressDescription: String,
    /** سؤال التثبيت، بيظهر بعد اكتمال التنزيل بس. / The install question, shown only once the download is complete. */
    val installQuestion: String?,
    /** شرح إذن التثبيت قبل فتح إعداد النظام. / The permission explanation before the system setting opens. */
    val explainer: String?,
    /** زرار شرح الإذن («فتح إذن التثبيت»). / The explainer's button ("open the install permission"). */
    val explainerAction: String?,
    /** سبب الفشل، أو null. / The failure's reason, or null. */
    val error: String?,
    /** زرار إعادة المحاولة بعد الفشل. / The retry button after a failure. */
    val retryLabel: String?
)

/** الأفعال اللي الشاشة بتناديها، والنشاط هو اللي بينفذها. / The actions the screen calls; the activity runs them. */
interface UpdateActions {
    fun onRetry()
    fun onOpenPermission()
    fun onInstallYes()
    fun onInstallNo()
}

/** وسوم الاختبار: الشاشة بتتلاقى من غير الاعتماد على نصها. / Test tags, so a check finds the screen by role, not by words. */
object UpdateTags {
    const val STATUS = "update_status"
    const val PROGRESS = "update_progress"
    const val COUNTER = "update_counter"
    const val INSTALL_YES = "update_install_yes"
    const val INSTALL_NO = "update_install_no"
    const val EXPLAINER_ACTION = "update_explainer_action"
    const val RETRY = "update_retry"
}

@Composable
fun UpdateScreen(ui: UpdateUi, actions: UpdateActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            text = ui.heading,
            color = c.heading,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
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

        // الحالة منطقة حية: قارئ الشاشة بينطقها لما تتغير، والتغيير بيحصل على خطوات مش مع كل نسبة.
        // The status is a live region: the screen reader says it when it changes, and it changes on
        // steps rather than with every percentage.
        Text(
            text = ui.statusText,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .testTag(UpdateTags.STATUS)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = ui.statusText
                }
        )

        ui.percent?.let { p ->
            val fraction = p.coerceIn(0, 100) / 100f
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(c.stroke)
                        .testTag(UpdateTags.PROGRESS)
                        .semantics {
                            contentDescription = ui.progressDescription
                            stateDescription = ui.progressDescription
                            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                        }
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(c.accent)
                    )
                }
                // العدّاد الظاهر بيتحرك مع كل نسبة، والقيمة نفسها مقروءة من شريط التقدم، فالسطر ده
                // نص عادي: قارئ الشاشة بيقراه لما يقف عليه، ومابينطقوش لوحده مع كل نسبة — النطق
                // على الخطوات من الحالة اللي فوق.
                // The visible counter moves with every percentage, and the value itself is read from
                // the progress bar, so this line is plain text: the screen reader reads it when it
                // lands on it and does not speak it by itself on every percentage — the speaking on
                // steps comes from the status above.
                Text(
                    text = ui.percentText,
                    color = c.textSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .testTag(UpdateTags.COUNTER)
                )
            }
        }

        ui.error?.let { e ->
            Text(
                text = e,
                color = c.text,
                fontSize = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            )
        }

        ui.explainer?.let { explain ->
            Text(
                text = explain,
                color = c.text,
                fontSize = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            )
            ui.explainerAction?.let { label ->
                SettingsActionRow(label, UpdateTags.EXPLAINER_ACTION, actions::onOpenPermission)
            }
        }

        ui.installQuestion?.let { question ->
            Text(
                text = question,
                color = c.heading,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp)
                    .semantics { contentDescription = question }
            )
            GoldButton(
                label = stringResource(R.string.update_install_yes),
                onClick = actions::onInstallYes,
                tag = UpdateTags.INSTALL_YES
            )
            SettingsActionRow(stringResource(R.string.update_install_no), UpdateTags.INSTALL_NO, actions::onInstallNo)
        }

        ui.retryLabel?.let { label ->
            GoldButton(label = label, onClick = actions::onRetry, tag = UpdateTags.RETRY)
        }
    }
}
