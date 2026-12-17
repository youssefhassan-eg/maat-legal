package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * كل اللي شاشة القانون الأجنبي بتعرضه: التنبيه، وقايمة الدول.
 * Everything the foreign-law screen shows: the notice and the list of countries.
 */
class ForeignLawUiState(
    val intro: String,
    val noticeTitle: String,
    val notice: String,
    val countriesTitle: String,
    val countryName: String,
    val countryDesc: String,
    val countryOpenDesc: String
)

interface ForeignLawActions {
    /** فتح دولة من القايمة. / Opens a country from the list. */
    fun onOpenCountry()
}

/**
 * قسم «القانون الأجنبي والمقارن»: تحته الولايات المتحدة، وتحتها الدستور الفيدرالي ودساتير الخمسين
 * ولاية. التنبيه فوق القايمة مش تحتها: النصوص إنجليزي، والبحث برقم المادة أو بالاسم الإنجليزي، فلازم
 * يتقال قبل ما القارئ يدخل ويبحث بالعربي ويفتكر إن القسم فاضي.
 *
 * The foreign and comparative law section: the United States sits under it, and the federal
 * Constitution and the fifty state constitutions under that. The notice sits above the list, not
 * below it: the texts are English and search works by article number or English name, so it has to
 * be said before the reader goes in, searches in Arabic and decides the section is empty.
 */
@Composable
fun ForeignLawScreen(state: ForeignLawUiState, actions: ForeignLawActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = state.intro,
            color = c.textSecondary,
            fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
        )
        ForeignNotice(state.noticeTitle, state.notice)
        MaatSectionTitle(state.countriesTitle)
        MaatCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .testTag("foreign_country_us")
                .clickable { actions.onOpenCountry() }
                // الاسم والوصف واللي هيحصل في وقفة واحدة، زي كل كارت بيتضغط في التطبيق.
                // The name, the description and what happens, in one stop, like every pressable card here.
                .semantics {
                    contentDescription = state.countryOpenDesc
                    role = Role.Button
                }
        ) {
            Text(state.countryName, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                text = state.countryDesc,
                color = c.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * تنبيه النصوص الإنجليزية والبحث: عنوان بيتقري عنوان، وتحته النص كامل. بيتعاد على شاشة الدولة
 * كمان، لأن القارئ ممكن يوصل لها من مكان تاني في يوم تاني.
 *
 * The English-text and search notice: a title read as a heading, with the whole line under it. It is
 * repeated on the country screen too, because the reader can land there another day from elsewhere.
 */
@Composable
internal fun ForeignNotice(title: String, notice: String) {
    val c = LocalMaatColors.current
    MaatCard(modifier = Modifier.fillMaxWidth().testTag("foreign_notice")) {
        Text(
            text = title,
            color = c.heading,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().semantics { heading() }
        )
        Text(
            text = notice,
            color = c.text,
            fontSize = 15.sp,
            lineHeight = 23.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
    }
}
