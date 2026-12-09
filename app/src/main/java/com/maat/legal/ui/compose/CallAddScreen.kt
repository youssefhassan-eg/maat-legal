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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** واحد ممكن يتضاف للمكالمة: معرّفه واسمه. / Somebody who can be added to the call: id and name. */
data class AddPersonUi(val uid: String, val name: String)

/**
 * اللي شاشة «إضافة شخص» بتعرضه: خانة بحث، وسطر بيقول اللي حصل، والقايمة. الأسماء بس، زي قسم
 * التواصل، من غير بريد ولا أي بيانات تانية.
 *
 * What the "add a person" screen shows: a search field, a line saying what happened, and the list.
 * Names only, like the contact section, with no addresses or any other data.
 */
class CallAddUiState(
    /** اللي بيتقال في خانة البحث وهي فاضية. / What the empty search field says. */
    val searchHint: String,
    /** اللي بيتقال لما مفيش حد يتضاف. / What is said when there is nobody to add. */
    val emptyLine: String
) {
    var search by mutableStateOf("")

    /** اللي حصل آخر مرة: اتبعتت، أو فشلت، أو المكالمة كاملة. / What happened last: sent, failed, or full. */
    var status by mutableStateOf("")

    /** اللي ممكن يتضاف دلوقتي، بعد البحث. / Who can be added now, after the search. */
    var people by mutableStateOf<List<AddPersonUi>>(emptyList())
}

/** اللي الشاشة بتطلبه من صاحبها. / What the screen asks its owner for. */
interface CallAddActions {
    fun onSearchChange(text: String)
    fun onPick(uid: String)
}

@Composable
fun CallAddScreen(state: CallAddUiState, actions: CallAddActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        // البحث الأول، والقايمة بتتغيّر وهو بيكتب.
        // Search first, and the list follows the typing.
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.card)
                .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = state.search,
                onValueChange = actions::onSearchChange,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                cursorBrush = SolidColor(c.accent2),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("call_add_search")
                    .semantics { contentDescription = state.searchHint }
            )
            if (state.search.isEmpty()) {
                Text(text = state.searchHint, color = c.textSecondary, fontSize = 17.sp)
            }
        }
        // اللي حصل: بيتعلن لوحده لما يتغيّر، فاللي بيسمع يعرف إن الطلب مشي أو ليه لأ.
        // What happened: announced on its own when it changes, so somebody who only hears knows
        // whether the request went or why it did not.
        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.text,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Assertive }
                    .testTag("call_add_status")
            )
        }
        if (state.people.isEmpty()) {
            Text(
                text = state.emptyLine,
                color = c.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .testTag("call_add_empty")
            )
        }
        // كل واحد سطر واحد: الاسم، ودوسة واحدة، والاسم هو اللي بيتقري.
        // Each person is one line: the name, one tap, and the name is what is read.
        state.people.forEachIndexed { index, person ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.card)
                    .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { actions.onPick(person.uid) }
                    .semantics { contentDescription = person.name }
                    .testTag("call_add_row_" + index)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = androidx.compose.ui.Alignment.CenterStart
            ) {
                Text(text = person.name, color = c.text, fontSize = 18.sp)
            }
        }
    }
}
