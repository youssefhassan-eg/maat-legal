package com.maat.legal.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * الصفوف والعناوين والأزرار المشتركة في شاشة الإعدادات. مكانهم اتغيّر من SettingsScreen وبس.
 * The shared rows, headings and buttons of the settings screen. Only their home changed.
 */

/** عنوان قسم: ذهبي صغير زي الملف، وبيتقري عنوان عند قارئ الشاشة. */
@Composable
internal fun SettingsHeading(text: String) {
    val c = LocalMaatColors.current
    Text(
        text = text,
        color = c.heading,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 2.dp)
            .semantics { heading(); contentDescription = text }
    )
}

/** صف عادي: الاسم في الأول، وسهم في الآخر، والصف كله بيتضغط. */
@Composable
internal fun SettingsActionRow(label: String, onClick: () -> Unit) = SettingsActionRow(label, "", onClick)

/** صف بزرار وسم اختبار، عشان الفحوص تلاقيه من غير ما تعتمد على نصه. */
@Composable
internal fun SettingsActionRow(label: String, tag: String, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(BorderStroke(1.dp, c.stroke), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (tag.isBlank()) Modifier else Modifier.testTag(tag))
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = label,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier.weight(1f)
        )
        // السهم بيفضل في آخر السطر، وبيتقلب مع اتجاه العربية.
        // The arrow stays at the end of the row and follows the Arabic direction.
        Icon(
            painter = painterResource(com.maat.legal.util.Rtl.chevron(LocalContext.current)),
            contentDescription = null,
            tint = c.accent2,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** الزر الذهبي المتدرّج: للتدقيق على التحديث والحفظ بس. */
@Composable
internal fun GoldButton(label: String, onClick: () -> Unit, tag: String = "") {
    val c = LocalMaatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            // في الكحلي الزر ذهبي صافي، مش تدرّج من الأبيض للذهب (سميرة، الجولة التانية، البند ١٣)؛
            // والتدرّج في الفاتح زي ما هو.
            // In navy the button is solid gold, not a white-to-gold gradient (Samira, round two,
            // item 13); the light theme keeps its gradient.
            .background(
                if (c.isDark) androidx.compose.ui.graphics.SolidColor(c.accent)
                else Brush.verticalGradient(listOf(c.heading, c.accent))
            )
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (tag.isBlank()) Modifier else Modifier.testTag(tag)),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color(0xFF0A1830), fontSize = 17.sp, fontWeight =FontWeight.Bold)
    }
}

/** صف اختيار واحد: الراديو بيعلن المختار، والسطر كله بيتضغط. */
@Composable
internal fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMaatColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = c.heading, unselectedColor =c.accent2)
        )
        Text(
            text = label,
            color = c.text,
            fontSize = 17.sp,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        )
    }
}
