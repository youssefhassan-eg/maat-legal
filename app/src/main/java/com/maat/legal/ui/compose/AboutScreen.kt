package com.maat.legal.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maat.legal.R

/**
 * The About screen in Compose. Same words, same order, same spoken descriptions as the
 * XML version it replaces; headings are real accessibility headings for TalkBack.
 */
@Composable
fun AboutScreen(versionText: String, onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Heading(stringResource(R.string.about_screen_title))
        Text(
            text = stringResource(R.string.about_app_name),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            text = stringResource(R.string.about_app_tagline),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp)
        )
        Section(R.string.about_what_h, R.string.about_what_b)
        Section(R.string.about_idea_h, R.string.about_idea_b)
        Section(R.string.about_who_h, R.string.about_who_b)
        Section(R.string.about_access_h, R.string.about_access_b)
        Section(R.string.about_story_h, R.string.about_story_b)
        Section(R.string.about_credit_h, R.string.about_credit_b)
        Section(R.string.about_content_h, R.string.about_content_b)
        // مصدر الأحكام: السطر الحرفي اللي طلبه الدكتور، وتحته الرابط كعنصر لوحده بيتقري كنص ويفتح بالدوس.
        // The rulings source: the exact line the doctor asked for, with the link under it as its own
        // element that is read as text and opens when pressed.
        Heading(stringResource(R.string.about_rulings_h))
        Text(
            text = stringResource(R.string.rulings_source_line),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 4.dp)
        )
        LinkRow(
            url = stringResource(R.string.rulings_site_url),
            description = stringResource(R.string.rulings_site_desc),
            onOpen = onOpen
        )
        Heading(stringResource(R.string.about_version_h))
        Text(
            text = versionText,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .padding(top = 4.dp)
                .semantics { contentDescription = versionText }
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .semantics { heading(); contentDescription = text }
    )
}

@Composable
private fun Section(headingRes: Int, bodyRes: Int) {
    Heading(stringResource(headingRes))
    Text(
        text = stringResource(bodyRes),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/** سطر رابط: بيتقري كنص، ووصفه بيقول إنه بيفتح في المتصفح، والدوس بيفتحه. */
/** A link row: read as text, described as opening in the browser, and pressing it opens it. */
@Composable
private fun LinkRow(url: String, description: String, onOpen: (String) -> Unit) {
    Text(
        text = url,
        color = LocalMaatColors.current.heading,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable { onOpen(url) }
            .semantics {
                contentDescription = description
                role = Role.Button
            }
    )
}
