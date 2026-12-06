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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    val onSmart: () -> Unit = {}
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
            Header(colors, actions.onMenu)
            if (state.rows.isEmpty()) {
                // الصفحة الهادية: التحية والشعار والسؤال والاقتراحات والبطاقتان، والبحث مثبت تحت.
                // The quiet page: the greeting, the logo, the question, the suggestions and the two
                // cards, with the search pinned at the bottom.
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    item { HomeGreetingAndLogo(state, colors) }
                    item { Suggestions(actions, colors) }
                    item { HomeCards(actions, colors) }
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
 * وسط الصفحة: تحية باسم اللي سجل، والشعار، وسؤال «كيف أساعدك؟». الشعار بارتفاع ٠٠١ بكسل
 * وبينه وبين السؤال ٦١ بكسل، وبيتقري «شعار ماعت».
 *
 * The middle of the page: the greeting with the signed-in name, the logo, and the question.The logo
 * is 100dp tall with a 16dp gap before the question, and it is read as "the Maat logo".
 */
@Composable
private fun HomeGreetingAndLogo(state: HomeState, colors: MaatColors) {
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
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.maat_logo_mark),
            contentDescription = stringResource(R.string.home_logo_desc),
            modifier = Modifier
                .height(100.dp)
                .width(32.dp)
                .testTag("home_logo")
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
            Text(
                text = text,
                color = colors.text,
                fontSize = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { actions.onSuggestion(text) }
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 12.dp)
                    .testTag("home_suggestion_${i + 1}")
            )
            if (i < items.lastIndex) MaatDivider(Modifier.padding(start = 24.dp, end = 24.dp))
        }
    }
}

/** بطاقتان أفقيّتان: تعلم موجه، والبحث الذكي. / Two side-by-side cards: guided learning and smart search.*/
@Composable
private fun HomeCards(actions: HomeActions, colors: MaatColors) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
        HomeCard(
            title = stringResource(R.string.home_card_guided),
            desc = stringResource(R.string.home_card_guided_desc),
            icon = R.drawable.ic_lesson,
            colors = colors,
            modifier = Modifier.weight(1f).testTag("home_card_guided"),
            onClick = actions.onGuided
        )
        Spacer(Modifier.width(12.dp))
        HomeCard(
            title = stringResource(R.string.home_card_smart),
            desc = stringResource(R.string.home_card_smart_desc),
            icon = R.drawable.ic_search,
            colors = colors,
            modifier = Modifier.weight(1f).testTag("home_card_smart"),
            onClick = actions.onSmart
        )
    }
}

@Composable
private fun HomeCard(
    title: String, desc: String, icon: Int, colors: MaatColors,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.stroke)
    ) {
        Column(Modifier.padding(16.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = colors.accent2)
            Text(
                text = title,
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = desc,
                color = colors.textSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * أعلى الرئيسية: صورة الحساب وأيقونة القائمة على الشمال، ومن غير شريط عنوان زي ملف التصميم.
 * The top of the home page: the account picture and the menu button on the left, and no title bar,
 * as the design file says.
 */
@Composable
private fun Header(colors: MaatColors, onMenu: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        // في العربي Arrangement.End هو الشمال، فالأيقونتين بيروحوا الشمال زي ملف التصميم.
        // In Arabic Arrangement.End is the left, so both icons sit on the left as the design file says.
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End
    ) {
        IconButton(onClick = onMenu, modifier = Modifier.testTag("home_menu")) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.menu_desc),
                tint = colors.accent2
            )
        }
        IconButton(onClick = onMenu, modifier = Modifier.testTag("home_avatar")) {
            Icon(
                painter = painterResource(R.drawable.ic_person),
                contentDescription = stringResource(R.string.home_avatar_desc),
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
