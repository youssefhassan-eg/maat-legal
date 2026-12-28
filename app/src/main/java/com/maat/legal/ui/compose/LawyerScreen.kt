package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.LawyerViewModel
import com.maat.legal.util.toArabicDigits

/**
 * خانات الموكل الجديد الثلاثة، محفوظة مع بعض عشان الشاشة تعدّيها لبعضها من غير قايمة بارامترات.
 *
 * The three new-client fields, kept together so the screen hands them over without a long parameter
 * list.
 */
private class LawyerFormFields {
    var name by mutableStateOf("")
    var father by mutableStateOf("")
    var phone by mutableStateOf("")
}

/**
 * شاشة الموكلين: بحث فوق، وخانات موكل جديد، وقايمة الموكلين. كل صف بيقول اسم الموكل وكوده وعدد
 * قضاياه، والضغط عليه بيفتح ملفه.
 *
 * The clients screen: search on top, the new-client fields, then the clients list. Every row says the
 * client's name, code and how many cases, and tapping it opens the file.
 */
@Composable
fun LawyerScreen(
    state: LawyerViewModel.UiState,
    onQueryChange: (String) -> Unit,
    onAddClient: (name: String, fatherName: String, phone: String) -> Unit,
    onOpenClient: (String) -> Unit,
    onLoadMore: () -> Unit = {}
) {
    val c = LocalMaatColors.current
    val fields = remember { LawyerFormFields() }

    // الصفحة كلها LazyColumn واحدة: الرؤوس والخانات والصفوف عناصر فيها، فاللي بيتحسب ويتحسب له رسم
    // هو اللي على الشاشة بس، حتى لو الأرشيف فيه ألف موكل.
    // The whole page is one LazyColumn: headings, fields and rows are items, so only what is on screen
    // is composed and drawn, even when the archive holds a thousand clients.
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
            .testTag("lawyer_list")
    ) {
        lawyerFormItems(state, fields, onQueryChange, onAddClient)
        lawyerStatusItems(state, c)
        lawyerArchiveItems(state, c, onOpenClient, onLoadMore)
    }
}

/** البحث وخانات الموكل الجديد وزرار الإضافة. / The search box, the new-client fields and the add button. */
private fun LazyListScope.lawyerFormItems(
    state: LawyerViewModel.UiState,
    fields: LawyerFormFields,
    onQueryChange: (String) -> Unit,
    onAddClient: (name: String, fatherName: String, phone: String) -> Unit
) {
    item {
        LawyerField(
            label = stringResource(R.string.lawyer_search_hint),
            value = state.query,
            onChange = onQueryChange,
            tag = "lawyer_search"
        )
    }
    item { MaatSectionTitle(stringResource(R.string.lawyer_add_h)) }
    item {
        LawyerField(
            label = stringResource(R.string.lawyer_field_name),
            value = fields.name,
            onChange = { fields.name = it },
            tag = "lawyer_new_name"
        )
    }
    item {
        LawyerField(
            label = stringResource(R.string.lawyer_field_father),
            value = fields.father,
            onChange = { fields.father = it },
            tag = "lawyer_new_father"
        )
    }
    item {
        LawyerField(
            label = stringResource(R.string.lawyer_field_phone),
            value = fields.phone,
            onChange = { fields.phone = it },
            tag = "lawyer_new_phone"
        )
    }
    item {
        LawyerAction(
            text = stringResource(R.string.lawyer_add),
            primary = true,
            onClick = { onAddClient(fields.name, fields.father, fields.phone) },
            tag = "lawyer_add"
        )
    }
}

/**
 * سطور الحالة: الكود اللي اتولد، أو الاسم الناقص، أو التكرار (شبكة أمان).
 *
 * The status lines: the code that was generated, the missing name, or the duplicate (safety net).
 */
private fun LazyListScope.lawyerStatusItems(state: LawyerViewModel.UiState, c: MaatColors) {
    if (state.addedCode.isNotEmpty()) {
        item {
            Text(
                text = stringResource(R.string.lawyer_added_code, state.addedCode),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_added")
            )
        }
    }
    if (state.needsName) {
        item {
            Text(
                text = stringResource(R.string.lawyer_name_required),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_needs_name")
            )
        }
    }
    if (state.duplicate) {
        item {
            Text(
                text = stringResource(R.string.lawyer_duplicate),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_duplicate")
            )
        }
    }
}

/**
 * الأرشيف: عنوانه، والصفوف، وسطر اللي اتضاف، وزرار التحميل أو سطر آخر الأرشيف، وملاحظة الخصوصية.
 *
 * The archive: its heading, the rows, the line for what was added, the load button or the end line,
 * and the privacy note.
 */
private fun LazyListScope.lawyerArchiveItems(
    state: LawyerViewModel.UiState,
    c: MaatColors,
    onOpenClient: (String) -> Unit,
    onLoadMore: () -> Unit
) {
    item { MaatSectionTitle(stringResource(R.string.lawyer_clients_h)) }

    if (state.clients.isEmpty() && !state.loading) {
        item {
            Text(
                text = stringResource(
                    if (state.query.isBlank()) R.string.lawyer_empty else R.string.lawyer_no_match
                ),
                color = c.textSecondary,
                fontSize = 16.sp,
                lineHeight = 26.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("lawyer_empty")
            )
        }
    }

    items(state.clients, key = { it.id }) { row ->
        val cases = when (row.caseCount) {
            0 -> stringResource(R.string.lawyer_case_none)
            1 -> stringResource(R.string.lawyer_case_one)
            else -> stringResource(R.string.lawyer_case_count, row.caseCount.toArabicDigits())
        }
        LawyerRow(
            text = row.name + "\n" + row.code + " · " + cases,
            description = stringResource(R.string.lawyer_client_row, row.name, row.code, cases),
            tag = "lawyer_client_" + row.id,
            onClick = { onOpenClient(row.id) }
        )
    }

    if (state.addedCount > 0) {
        item {
            // الصفحة الجديدة وصلت: سطر بيتنطق لوحده بيقول كام اتضاف والإجمالي، والزرار بيفضل مكانه،
            // فالتركيز ما بيتقفزش.
            // The new page landed: a line announced on its own says how many were added and the total,
            // and the button stays where it is, so focus is not thrown off.
            Text(
                text = stringResource(
                    R.string.lawyer_more_added,
                    state.addedCount.toArabicDigits(),
                    state.totalCount.toArabicDigits()
                ),
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("lawyer_more_added")
            )
        }
    }

    if (state.hasMore) {
        item {
            // الأرشيف أطول من صفحة: زرار بيحمّل اللي بعده، فكل الموكلين بيوصلهم المحامي.
            // The archive is longer than one page: a button loads the rest, so every client is reachable.
            LawyerAction(
                text = stringResource(
                    if (state.loadingMore) R.string.lawyer_loading_more else R.string.lawyer_load_more
                ),
                primary = false,
                onClick = onLoadMore,
                tag = "lawyer_load_more",
                enabled = !state.loadingMore
            )
        }
    }

    if (state.paged && !state.hasMore) {
        item {
            // آخر الأرشيف: سطر بيقفل القايمة ويقول الإجمالي، عشان محدش يفضل يدوّر على زرار مش موجود.
            // The end of the archive: a line closes the list and says the total, so nobody keeps looking
            // for a button that is not there.
            Text(
                text = stringResource(
                    R.string.lawyer_archive_done,
                    state.clients.size.toArabicDigits()
                ),
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("lawyer_archive_done")
            )
        }
    }

    item {
        Text(
            text = stringResource(R.string.lawyer_local_note),
            color = c.textSecondary,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("lawyer_local_note")
        )
    }
}
