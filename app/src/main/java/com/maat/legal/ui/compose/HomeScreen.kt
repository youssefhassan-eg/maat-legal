package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/** One line under the search box: a result that opens, a section heading, or a plain sentence. */
data class HomeRow(
    val text: String,
    val description: String = text,
    val header: Boolean = false,
    val secondary: Boolean = false,
    val onClick: (() -> Unit)? = null
)

/** Everything the home screen shows. The activity owns it; the screen only draws it. */
data class HomeState(
    /** تحية الصفحة: «مرحبا» واسم اللي سجّل. فاضية لما مفيش حساب مسجل. */
    /** The page greeting: "hello" and the signed-in name. Empty when nobody is signed in. */
    val greeting: String = "",
    val query: String = "",
    val searching: Boolean = false,
    val status: String? = null,
    val rows: List<HomeRow> = emptyList(),
    val padTop: Int = 0,
    val padBottom: Int = 0,
    /** عدّ اد طلب البحث الذكي: كل زيادة بتنقل المؤشر لخانة البحث. / A smart-search request counter: each rise moves the cursor to the box. */
    val searchFocus: Int = 0,
    /** هل صاحب الحساب أنثى: بيغيّر صيغة الكلام في خانة البحث. / Whether the account holder is female:changes the wording of the search box. */
    val female: Boolean = false
)

/** What the home screen can ask the activity to do. */
class HomeActions(
    val onQueryChange: (String) -> Unit,
    val onSearch: () -> Unit,
    val onMic: () -> Unit,
    val onMenu: () -> Unit,
    /** اقتراح بيتكتب في الخانة ويتدور عليه. / A suggestion that fills the box and is searched. */
    val onSuggestion: (String) -> Unit = {},
    val onGuided: () -> Unit = {},
    val onSmart: () -> Unit = {},
    /** المحفوظات: الكرة التانية فوق حقل البحث. / Saved: the second chip above the search box. */
    val onSaved: () -> Unit = {},
    /** الصورة الرمزية بتفتح الملف الشخصي وحده. / The avatar opens the profile and nothing else. */
    val onProfile: () -> Unit = {}
)
/**
 * The home screen in Compose: the name and the menu on one bar, the question in light type, and
 * the one search box of the app — the mic on the left, the search mark on the right, and the mark
 * gone while there is something written. Results sit right under the box, and the article-number
 * matches are put first by the activity before they arrive here.
 */
@Composable
fun HomeScreen(state: HomeState, actions: HomeActions) {
    val colors = LocalMaatColors.current
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        // تدرّج الصفحة بنفس درجات الملف، مرسوم في Compose مباشرة.
        // The page gradient at the file's stops, drawn directly in Compose.
        Box(Modifier.fillMaxSize().background(maatPageBrush(colors.isDark)))
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    top = with(density) { state.padTop.toDp() },
                    bottom = with(density) { state.padBottom.toDp() }
                )
        ) {
            Header(colors, actions.onMenu, actions.onProfile)
            if (state.rows.isEmpty()) {
                // الصفحة الهادية: التحية والشعار والسؤال والاقتراحات والبطاقتان، والبحث مثبت تحت.
                // The quiet page: the greeting, the logo, the question, the suggestions and the two
                // cards, with the search pinned at the bottom.
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    item { HomeGreeting(state, colors) }
                    item { Suggestions(actions, colors) }
                }
            } else {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 8.dp)
                ) {
                    items(state.rows) { row -> ResultRow(row, colors) }
                }
            }
            // الكرتان فوق حقل البحث مباشرة، وبينهم وبينه 12.
            // The two chips sit directly above the search box, 12dp clear of it.
            HomeChips(actions, colors)
            // خط فاصل رفيع فوق خانة البحث، عشان تبان منفصلة عن الكروت اللي بتتقص عند حدها.
            // A thin line above the search box, so it reads as separate from the cards that clip
            // at its edge.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider)
            )
            state.status?.let { s ->
                Text(
                    text = s,
                    color = colors.textSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            SearchBox(state, actions, colors)
        }
    }
}

/**
 * وسط الصفحة: تحية باسم اللي سجل، وسؤال «كيف أساعدك؟». مفيش شعار، ومفيش فراغ مكانه،
 * والكتلة كلها لسه متمركزة رأسيًا زي ما هي.
 *
 * The middle of the page: the greeting with the signed-in name and the question. No logo and no
 * gap where it was; the whole block stays vertically centred as it is.
 */
@Composable
private fun HomeGreeting(state: HomeState, colors: MaatColors) {
    if (state.greeting.isNotBlank()) {
        Text(
            text = state.greeting,
            color = colors.textSecondary,
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 18.dp)
        )
    }
    val headline = stringResource(R.string.home_headline)
    Text(
        text = headline,
        color = colors.text,
        fontSize = 38.sp,
        fontWeight = FontWeight.Light,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 10.dp)
            // The page's one heading: a screen reader can jump straight to it.
            .semantics { heading(); contentDescription = headline }
    )
}

/** ثلاثة اقتراحات بحث كأسطر، بينها خط رفيع. / Three search suggestions as lines, a hairline between them. */
@Composable
private fun Suggestions(actions: HomeActions, colors: MaatColors) {
    val items = listOf(
        stringResource(R.string.home_suggestion_1),
        stringResource(R.string.home_suggestion_2),
        stringResource(R.string.home_suggestion_3)
    )
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            text = stringResource(R.string.home_suggestions_heading),
            color = colors.heading,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp)
        )
        items.forEachIndexed { i, text ->
            // سطر الاقتراح: أيقونة 15 ذهبية، ونص 13.5، وحشوة رأسية 6، وبداية 30 من الحافتين.
            // A suggestion line: a 15dp gold icon, 13.5 text, 6dp vertical padding, 30dp from both edges.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { actions.onSuggestion(text) }
                    .padding(start = 30.dp, end = 30.dp, top = 6.dp, bottom = 6.dp)
                    .testTag("home_suggestion_${i + 1}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = colors.accent2,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = text,
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            if (i < items.lastIndex) MaatDivider(Modifier.padding(start = 30.dp, end = 30.dp))
        }
    }
}

/** الكرتان فوق حقل البحث: «تعلّم موجّه» و«المحفوظات»، بفجوة 12 بينهم. */
/** The two chips above the search box: guided learning and saved, 12dp apart. */
@Composable
private fun HomeChips(actions: HomeActions, colors: MaatColors) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        HomeChip(
            title = stringResource(R.string.home_card_guided),
            icon = R.drawable.ic_lesson,
            colors = colors,
            modifier = Modifier.weight(1f).testTag("home_card_guided"),
            onClick = actions.onGuided
        )
        HomeChip(
            title = stringResource(R.string.home_card_smart),
            icon = R.drawable.ic_bookmark,
            colors = colors,
            modifier = Modifier.weight(1f).testTag("home_card_smart"),
            onClick = actions.onSaved
        )
    }
}

/** كرة واحدة: دائرة 38 فيها أيقونة 20، وحشوة 10 رأسيًا و14 أفقيًا، والعنوان 13.5 بوزن 600. */
/** One chip: a 38dp circle holding a 20dp icon, 10dp vertical and 14dp horizontal padding, 13.5/600 title. */
@Composable
private fun HomeChip(
    title: String, icon: Int, colors: MaatColors,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    // الدائرة كريمية في الفاتح وكارت في الكحلي، والأيقونة ذهبية في الوضعين.
    // The circle is cream in the light theme and a card tone in the navy one; the icon is gold in both.
    val disc = if (colors.isDark) colors.card else Color(0xFFFBF3DE)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(disc), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = colors.accent2,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            color = colors.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}
/**
 * أعلى الرئيسية: صورة الحساب على اليمين 18 وأيقونة القائمة على الشمال، ومن غير شريط عنوان.
 * الصورة شكلها 34 جوه مساحة لمس 48، والقائمة بتتفتح من زرارها هي بس.
 *
 * The top of the home page: the account picture 18dp from the right and the menu button on the
 * left, and no title bar. The picture looks 34dp inside a 48dp touch area, and the drawer opens
 * from its own button only.
 */
@Composable
private fun Header(colors: MaatColors, onMenu: () -> Unit, onProfile: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 11.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
    ) {
        // الصورة الرمزية: الدائرة 34 على 22 من فوق و18 من اليمين، واللمس 48 حوالين الشكل.
        // The avatar: the 34dp circle sits 22dp from the top and 18dp from the right, with a 48dp
        // touch area around the visual.
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable { onProfile() }
                .testTag("home_avatar"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(colors.card),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = stringResource(R.string.home_avatar_desc),
                    tint = colors.accent2,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        IconButton(onClick = onMenu, modifier = Modifier.testTag("home_menu")) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.menu_desc),
                tint = colors.accent2
            )
        }
    }
}

/**
 * The one search box of the app. In Arabic the row starts on the right, so the search mark is the
 * first child and the mic the last: the mark sits on the right, the mic on the left. The mark is
 * drawn only while the box is empty. A TalkBack user keeps a search action on the field itself, so
 * the box can be searched with the mark hidden.
 */
@Composable
private fun SearchBox(state: HomeState, actions: HomeActions, colors: MaatColors) {
    // الكلام بيتغيّر حسب النوع من طبقة النصوص الواحدة: «ابحث» و«ابحثي».
    // The wording follows the person's gender from the one text layer: "ابحث" and "ابحثي".
    val hint = stringResource(if (state.female) R.string.search_bar_hint_female else R.string.search_bar_hint)
    val searchLabel = stringResource(if (state.female) R.string.smart_search_button_female else R.string.smart_search_button)
    // لما حد يطلب البحث الذكي، المؤشر بيروح لخانة البحث وTalkBack بيقراها على طول.
    // When smart search is asked for, the cursor moves to the search box and TalkBack reads it at once.
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.searchFocus) {
        if (state.searchFocus > 0) runCatching { focus.requestFocus() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.card)
            .border(BorderStroke(1.dp, colors.stroke), RoundedCornerShape(22.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.query.isBlank()) {
            IconButton(onClick = actions.onSearch, modifier =Modifier.testTag("home_search_icon")) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = searchLabel,
                    tint = colors.accent2
                )
            }
        }
        Box(
            Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 4.dp)
        ) {
            if (state.query.isEmpty()) {
                // The field itself carries the hint as its name, so the drawn placeholder is
                // decorative and must not be announced a second time.
                Text(
                    text = hint,
                    color = colors.textSecondary,
                    fontSize = 17.sp,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
            BasicTextField(
                value = state.query,
                onValueChange = actions.onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.text, fontSize = 17.sp),
                cursorBrush = SolidColor(colors.accent2),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { actions.onSearch() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .testTag("home_search_field")
                    .semantics {
                        contentDescription = hint
                        customActions = listOf(
                            CustomAccessibilityAction(searchLabel) { actions.onSearch(); true }
                        )
                    }
            )
        }
        IconButton(onClick = actions.onMic, modifier = Modifier.testTag("home_mic")) {
            Icon(
                painter = painterResource(R.drawable.ic_mic),
                contentDescription = stringResource(R.string.smart_voice_button),
                tint = colors.accent2
            )
        }
    }
}

@Composable
private fun ResultRow(row: HomeRow, colors: MaatColors) {
    val base = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp)
    when {
        row.header -> Text(
            text = row.text,
            color = colors.accent2,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = base.padding(top = 10.dp, bottom = 4.dp)
        )
        row.secondary || row.onClick == null -> Text(
            text = row.text,
            color = colors.textSecondary,
            fontSize = 15.sp,
            modifier = base.padding(vertical = 6.dp)
        )
        else -> Surface(
            onClick = { row.onClick.invoke() },
            color = colors.card,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.stroke),
            modifier = base
        ) {
            Text(
                text = row.text,
                color = colors.text,
                fontSize = 16.sp,
                modifier = Modifier
                    .padding(14.dp)
                    .semantics { contentDescription = row.description }
            )
        }
    }
}
