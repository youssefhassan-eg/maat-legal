package com.maat.legal

import android.content.Context
import android.os.LocaleList
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.ui.Row
import com.maat.legal.ui.RowAdapter
import com.maat.legal.ui.RowKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * صف النتيجة والمفضلة بيتقرا بصوت لغة نصه: الصف الإنجليزي بإنجليزي، والعربي بيفضل على لغة الجهاز.
 * A result or favourite row is read in the language of its text: an English row in English, and an
 * Arabic row keeps the device language.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RowLocaleTest {

    private fun boundRow(text: String): TextView {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val parent = FrameLayout(ctx)
        val adapter = RowAdapter()
        adapter.submit(listOf(Row(text = text, kind = RowKind.SECONDARY)))
        val holder = adapter.onCreateViewHolder(parent, 0)
        adapter.onBindViewHolder(holder, 0)
        return holder.itemView.findViewById(R.id.rowText)
    }

    @Test fun anEnglishRowIsReadWithAnEnglishVoice() {
        val tv = boundRow("The state of war between the Parties will be terminated upon the exchange of instruments of ratification.")
        assertEquals("en", tv.textLocale.toLanguageTags())
    }

    @Test fun anArabicRowKeepsTheDeviceLanguage() {
        val tv = boundRow("تنتهي حالة الحرب بين الطرفين ويقام السلام بينهما عند تبادل وثائق التصديق")
        assertEquals(LocaleList.getDefault().toLanguageTags(), tv.textLocale.toLanguageTags())
    }
}
