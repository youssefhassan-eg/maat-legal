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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** طالب في قسم التواصل: اسمه، وسطر تعريفي، ووسمه. / A student in the contact section: name, line, tag.*/
data class PersonRowUi(
    val uid: String,
    val name: String,
    val line: String,
    val tag: String
)

/**
 * كل اللي قسم تواصل الطلاب بيحتاجه جاهز كنصوص. الطلبات والصداقة والمتابعة والبحث في زمايله.
 */
class ContactsUiState(
    val requestsHeading: String,
    val friendsHeading: String,
    val followingHeading: String,
    val directoryHeading: String,
    val emptyLine: String,
    val searchHint: String,
    val acceptLabel: String,
    val rejectLabel: String,
    val addLabel: String,
    val followLabel: String,
    val unfollowLabel: String,
    val listedLabel: String,
    val listedHint: String,
    val listedOnLabel: String,
    /** نص زرار المحادثة. / The conversation button label. */
    val messageLabel: String,
    /** نص زرار المكالمة. / The call button label. */
    val callLabel: String,
    val listedOffLabel: String,
    val emptyNoSearch: String,
    /** الحساب معلم ولا طالب؛ بيغيّر أدوات كل بطاقة في الدليل. */
    val isTeacher: Boolean = false,
    /**
     * سويتش الظهور في الدليل للمعلمين بس: الدليل بقى دليل معلمين، والطالب مالوش كارت فيه.
     * The directory switch is for teachers only: the directory is a teachers' directory now, and a
     * student has no card in it.
     */
    val showListed: Boolean = false,
    /** نص زرار ملف الطالب، للمعلم بس. / The student-file button label, for a teacher only. */
    val fileLabel: String = "",
    /**
     * زرار المكالمة المعلّقة: بيظهر لما آخر محاولة اتصال ترد بـ«فيه مكالمة شغالة بالفعل»، وبيفتح
     * المكالمة اللي لسه مفتوحة عشان تتقفل.
     *
     * The stuck-call button: it shows when the last call attempt was answered with "there is already a
     * call", and opens the call that is still open so it can be ended.
     */
    val openCallLabel: String = "",
    val openCallHint: String = ""
) {
    /** طلبات الصداقة اللي جاتلي. / Friend requests that came to me. */
    var requests by mutableStateOf<List<PersonRowUi>>(emptyList())

    /** أصدقائي. / My friends. */
    var friends by mutableStateOf<List<PersonRowUi>>(emptyList())

    /** اللي بتتابعهم. / The students I follow. */
    var following by mutableStateOf<List<PersonRowUi>>(emptyList())

    /** نتيجة البحث في الزمايل. / The classmates matching the search. */
    var results by mutableStateOf<List<PersonRowUi>>(emptyList())

    /** نص البحث. / The search text. */
    var search by mutableStateOf("")

    /**
     * الطالب ظاهر في الدليل ولا لأ. الافتراضي مقفول، والنشر بيحصل باختياره.
     * Whether the student shows in the directory. Off by default; publishing happens by their choice.
     */
    var listed by mutableStateOf(false)

    /** سطر الحالة، بيتقري لوحده لما يتغير. / The state line, announced when it changes. */
    var status by mutableStateOf("")

    /** فيه مكالمة معلّقة ممكن تتفتح وتتقفل. / There is a stuck call that can be opened and ended. */
    var stuckCall by mutableStateOf(false)
}

/** اللي الشاشة بتطلبه من النشاط. / What the screen asks the activity to do. */
interface ContactsActions {
    fun onSearchChange(text: String)
    fun onAccept(uid: String)
    fun onReject(uid: String)
    fun onAddFriend(uid: String)
    fun onFollow(uid: String)
    fun onUnfollow(uid: String)
    fun onListedChange(listed: Boolean)
    /** فتح محادثة مع زميل. / Open a conversation with a classmate. */
    fun onMessage(uid: String)

    /**
     * مكالمة مع صديق مقبول أو معلم معتمد. الزرار مابيظهرش غير في الكارتين دول، والصلاحية نفسها
     * الـWorker بيتأكد منها قبل ما يبدأ أي مكالمة.
     *
     * A call to an accepted friend or an approved teacher. The button appears in those two cards
     * only, and the Worker checks the permission itself before any call starts.
     */
    fun onCall(uid: String) {}

    /** فتح ملف طالب ونتايجه، للمعلم. / Open a student's file and results, for a teacher. */
    fun onOpenFile(uid: String) {}

    /**
     * فتح المكالمة اللي لسه مفتوحة عشان تتقفل. الزرار بيظهر بس لما الـWorker يرد إن فيه مكالمة
     * شغالة، وفي الحالة دي الرسالة لوحدها مالهاش سكة.
     *
     * Open the call that is still open so it can be ended. The button appears only when the Worker
     * answers that a call is running, and in that case the message alone has no way out.
     */
    fun onOpenCall() {}
}

@Composable
fun ContactsScreen(state: ContactsUiState, actions: ContactsActions) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        // البحث الأول: بيدور بالاسم أو الكلية، والقايمة بتتغير وهو بيكتب.
        // Search first: it looks through names and faculties, and the list follows the typing.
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
                    .testTag("contact_search")
                    .semantics { contentDescription = state.searchHint }
            )
            if (state.search.isEmpty()) {
                Text(text = state.searchHint, color = c.textSecondary, fontSize = 17.sp)
            }
        }
        // اختيار الظهور في الدليل: سويتش حقيقي جنب العنوان، عشان قارئ الشاشة يعلن حالته ويقول إنه
        // بيتغيّر. الكارت نفسه مش قابل للدوس، فمافيش هدفين لمس لنفس الحاجة.
        // The directory choice: a real switch beside the title, so the screen reader announces its
        // state and says it can be changed. The card itself is not tappable, so there is only one
        // touch target for one thing.
        if (state.showListed) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.card)
                    .border(
                        BorderStroke(1.dp, if (state.listed) c.accent2 else c.textSecondary),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement =androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.listedLabel,
                        color = if (state.listed) c.accent2 else c.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.Switch(
                        checked = state.listed,
                        onCheckedChange = actions::onListedChange,
                        // ألوان السويتش من الثيم، عشان يبان على الكحلي في الوضعين.
                        // The switch colours come from the theme, so it reads on navy in both states.
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent2,
                            checkedTrackColor = c.accent2,
                            checkedBorderColor = c.accent2,
                            uncheckedThumbColor = c.textSecondary,
                            uncheckedTrackColor = c.card,
                            uncheckedBorderColor = c.textSecondary
                        ),
                        modifier = Modifier
                            .semantics { contentDescription = state.listedLabel }
                            .testTag("contact_listed")
                    )
                }
                Text(
                    text = if (state.listed) state.listedOnLabel else state.listedOffLabel,
                    color = if (state.listed) c.accent2 else c.textSecondary,
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
                Text(
                    text = state.listedHint,
                    color = c.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        if (state.requests.isNotEmpty()) {
            Section(state.requestsHeading)
            state.requests.forEachIndexed { i, p ->
                PersonCard(p, "contact_request_$i")
                Box(Modifier.padding(top = 8.dp)) {
                    ActionRow(
                        left = state.acceptLabel to "contact_accept_$i",
                        right = state.rejectLabel to "contact_reject_$i",
                        onLeft = { actions.onAccept(p.uid) },
                        onRight = { actions.onReject(p.uid) }
                    )
                }
            }
        }

        if (state.friends.isNotEmpty()) {
            Section(state.friendsHeading)
            state.friends.forEachIndexed { i, p ->
                // زرار محادثة جوه كارت الصديق، فالقارئ يعرف هو بيكلم مين.
                // A conversation button inside the friend's own card, so a reader knows who it reaches.
                PersonCard(
                    p,
                    "contact_friend_$i",
                    actionLabel = state.messageLabel,
                    // وسم مختلف عن صفوف النتائج: الوسم الواحد ما يتكررش في الشجرة مرتين.
                    // A tag of its own, apart from the results rows: one tag never appears twice in
                    // the tree.
                    actionTag = "contact_friend_message_$i",
                    onAction = { actions.onMessage(p.uid) },
                    // الصديق المقبول: المكالمة متاحة، والصلاحية دي الـWorker بيعيد التأكد منها.
                    // An accepted friend: the call is open, and the Worker checks that again.
                    callLabel = state.callLabel,
                    callTag = "contact_friend_call_$i",
                    onCall = { actions.onCall(p.uid) }
                )
            }
        }

        if (state.following.isNotEmpty()) {
            Section(state.followingHeading)
            state.following.forEachIndexed { i, p ->
                // الزرار جوه كارت صاحبه، عشان يبقى واضح هو بيلغي متابعة مين.
                // The button sits inside its own person's card, so it is clear whose follow it ends.
                PersonCard(
                    p,
                    "contact_following_$i",
                    actionLabel = state.unfollowLabel,
                    actionTag = "contact_unfollow_$i",
                    onAction = { actions.onUnfollow(p.uid) }
                )
            }
        }

        Section(state.directoryHeading)
        if (state.results.isEmpty()) {
            val emptyText = if (state.search.isBlank()) state.emptyNoSearch else state.emptyLine
            Text(
                text = emptyText,
                color = c.textSecondary,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .semantics { contentDescription = emptyText }
                    .testTag("contact_empty")
            )
        }
        // كل صف هنا معلم، والزرار الوحيد اللي عليه «مراسلة»، جوه كارت المعلم نفسه عشان القارئ
        // يعرف هو بيكلم مين. مفيش طلب صداقة ولا متابعة في دليل المعلمين.
        // Every row here is a teacher, and the only button is "message", inside the teacher's own
        // card so the reader knows who it reaches. No friend request and no follow in a teachers'
        // directory.
        state.results.forEachIndexed { i, p ->
            PersonCard(
                p,
                "contact_result_$i",
                actionLabel = state.messageLabel,
                actionTag = "contact_message_$i",
                onAction = { actions.onMessage(p.uid) },
                // كارت المعلم: المكالمة متاحة لطالب أو لمعلم تاني، والـWorker بيتأكد إنه معلم معتمد.
                // A teacher's card: the call is open to a student or another teacher, and the Worker
                // checks that the account really is an approved teacher.
                callLabel = state.callLabel,
                callTag = "contact_call_$i",
                onCall = { actions.onCall(p.uid) }
            )
        }

        if (state.stuckCall && state.openCallLabel.isNotBlank()) {
            WideButton(
                label = state.openCallLabel,
                hint = state.openCallHint,
                tag = "contact_open_call",
                onClick = actions::onOpenCall
            )
        }

        if (state.status.isNotBlank()) {
            Text(
                text = state.status,
                color = c.textSecondary,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("contact_status")
            )
        }
    }
}
/**
 * زرار صغير جوه كارت شخص: اسمه ووصفه بيقول هو بيعمل إيه ولمين، وطوله ٤٤ نقطة على الأقل.
 * A small button inside a person's card: its name and a description saying what it does and to whom,
 * and at least 44dp tall.
 */
@Composable
private fun CardButton(label: String, tag: String, person: String, filled: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) c.accent2 else c.card)
            .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label + ": " + person }
            .testTag(tag)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) c.onAccent2 else c.accent2,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * زرار بعرض الشاشة تحت سطر الحالة: اسمه ووصفه بيتقروا، وطوله ٤٨ نقطة على الأقل.
 * A full-width button under the state line: its name and description are read, and it is at least
 * 48dp tall.
 */
@Composable
private fun WideButton(label: String, hint: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.accent2)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label + ". " + hint }
            .testTag(tag)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = c.onAccent2,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** عنوان قسم دهبي صغير. / A small gold section title. */
@Composable
private fun Section(title: String) {
    Text(
        text = title,
        color = LocalMaatColors.current.accent2,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/** A student card: name and one identifying line, with a small button beside it when it is a follow. */
@Composable
private fun PersonCard(
    p: PersonRowUi,
    tag: String,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null,
    callLabel: String? = null,
    callTag: String? = null,
    onCall: (() -> Unit)? = null
) {
    val c = LocalMaatColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.card), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = p.name + ". " + p.line }
            .testTag(tag)
    ) {
        if (actionLabel != null && actionTag != null && onAction != null) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = p.name, color = c.text, fontSize = 17.sp, fontWeight =FontWeight.Medium)
                    if (p.line.isNotBlank()) Text(text = p.line, color = c.textSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                }
                // المكالمة الأول وبعدها المحادثة، والاتنين جوه كارت صاحبه: القارئ بيعرف هو بيكلم مين.
                // The call first and the conversation after it, both inside their own person's card,
                // so a reader knows who each one reaches.
                if (callLabel != null && callTag != null && onCall != null) {
                    CardButton(callLabel, callTag, p.name, filled = true, onClick = onCall)
                }
                CardButton(actionLabel, actionTag, p.name, filled = false, onClick = onAction)
            }
        } else {
            Text(text = p.name, color = c.text, fontSize = 17.sp, fontWeight =FontWeight.Medium)
            if (p.line.isNotBlank()) Text(text = p.line, color = c.textSecondary, fontSize =14.sp, lineHeight = 21.sp)
        }
    }
}

/** زرارين جنب بعض بنفس العرض. / Two buttons side by side, equal width. */
@Composable
private fun ActionRow(left: Pair<String, String>, right: Pair<String, String>, onLeft: () -> Unit, onRight: () -> Unit) {
    val c = LocalMaatColors.current
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.weight(1f)) { Outlined(left.first, left.second, onLeft) }
        Box(Modifier.weight(1f)) {
            val cc = c
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cc.card)
                    .border(BorderStroke(1.dp, cc.textSecondary), RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onRight)
                    .semantics { contentDescription = right.first }
                    .testTag(right.second)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = right.first, color = cc.textSecondary, fontSize = 16.sp)
            }
        }
    }
}

/** زر بإطار دهبي. / An outlined gold button. */
@Composable
private fun Outlined(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.accent2), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = c.accent2, fontSize = 16.sp, fontWeight =FontWeight.Medium)
    }
}
