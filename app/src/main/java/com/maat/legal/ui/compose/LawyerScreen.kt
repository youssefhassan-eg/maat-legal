package com.maat.legal.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R
import com.maat.legal.ui.LawyerViewModel
import com.maat.legal.util.toArabicDigits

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
    var name by remember { mutableStateOf("") }
    var father by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        LawyerField(
            label = stringResource(R.string.lawyer_search_hint),
            value = state.query,
            onChange = onQueryChange,
            tag = "lawyer_search"
        )

        MaatSectionTitle(stringResource(R.string.lawyer_add_h))
        LawyerField(
            label = stringResource(R.string.lawyer_field_name),
            value = name,
            onChange = { name = it },
            tag = "lawyer_new_name"
        )
        LawyerField(
            label = stringResource(R.string.lawyer_field_father),
            value = father,
            onChange = { father = it },
            tag = "lawyer_new_father"
        )
        LawyerField(
            label = stringResource(R.string.lawyer_field_phone),
            value = phone,
            onChange = { phone = it },
            tag = "lawyer_new_phone"
        )
        LawyerAction(
            text = stringResource(R.string.lawyer_add),
            primary = true,
            onClick = { onAddClient(name, father, phone) },
            tag = "lawyer_add"
        )

        // سطور الحالة: الكود اللي اتولد، أو الاسم الناقص، أو التكرار (شبكة أمان).
        // The status lines: the code that was generated, the missing name, or the duplicate (safety net).
        if (state.addedCode.isNotEmpty()) {
            Text(
                text = stringResource(R.string.lawyer_added_code, state.addedCode),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_added")
            )
        }
        if (state.needsName) {
            Text(
                text = stringResource(R.string.lawyer_name_required),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_needs_name")
            )
        }
        if (state.duplicate) {
            Text(
                text = stringResource(R.string.lawyer_duplicate),
                color = c.accent2,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("lawyer_duplicate")
            )
        }

        LawyerClients(state, onOpenClient, onLoadMore)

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

/**
 * قايمة الأرشيف: صفوف الموكلين، وزرار «حمّل باقي الموكلين» وهو لسه فيه، وسطر الحد الآمن لما نوصل له.
 *
 * The archive list: the client rows, the "load the rest" button while there is more, and the safe
 * bound line once it is reached.
 */
@Composable
private fun LawyerClients(
    state: LawyerViewModel.UiState,
    onOpenClient: (String) -> Unit,
    onLoadMore: () -> Unit
) {
    val c = LocalMaatColors.current
    MaatSectionTitle(stringResource(R.string.lawyer_clients_h))

    val empty = stringResource(
        if (state.query.isBlank()) R.string.lawyer_empty else R.string.lawyer_no_match
    )
    if (state.clients.isEmpty() && !state.loading) {
        Text(
            text = empty,
            color = c.textSecondary,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("lawyer_empty")
        )
    }

    for (row in state.clients) {
        val cases = when (row.caseCount) {
            0 -> stringResource(R.string.lawyer_case_none)
            1 -> stringResource(R.string.lawyer_case_one)
            else -> stringResource(R.string.lawyer_case_count, row.caseCount.toArabicDigits())
        }
        val line = stringResource(R.string.lawyer_client_row, row.name, row.code, cases)
        LawyerRow(
            text = row.name + "\n" + row.code + " · " + cases,
            description = line,
            tag = "lawyer_client_" + row.id,
            onClick = { onOpenClient(row.id) }
        )
    }

    if (state.addedCount > 0) {
        // الصفحة الجديدة وصلت: سطر بيتنطق لوحده بيقول كام اتضاف والإجمالي، والزرار بيفضل زي ما هو
        // تحت الإيد، فالتركيز ما بيتقفزش من مكانه.
        // The new page landed: a line announced on its own says how many were added and the total,
        // and the button stays where the hand is, so focus is not thrown off.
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

    if (state.hasMore) {
        // الأرشيف أطول من صفحة: زرار بيحمّل اللي بعده، فكل الموكلين بيوصلهم المحامي.
        // The archive is longer than one page: a button loads the rest, so every client is
        // reachable.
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

    if (state.capReached) {
        // الحد الآمن: الشاشة بتقول إن الباقي بالبحث، عشان ما يبقاش فيه موكل مش بيتوصل. والسطر
        // بيتنطق لوحده لما يظهر، لأن الزرار اللي كان جنبه بيختفي ومفيش حاجة تلفت النظر ليه.
        // The safe bound: the screen says the rest is a search, so no client stays out of reach. The
        // line is announced when it appears, because the button beside it disappears and nothing else
        // draws attention to it.
        Text(
            text = stringResource(R.string.lawyer_archive_cap),
            color = c.textSecondary,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("lawyer_archive_cap")
        )
    }
}
