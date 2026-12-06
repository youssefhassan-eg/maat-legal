package com.maat.legal

import android.content.Context
import com.maat.legal.lessons.Accounts
import com.maat.legal.util.GenderText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider

/**
 * الخطاب بيتغير حسب النوع المسجل: أنثى بتتقري بصيغة المؤنث، وذكر بصيغة المذكر، ومفيش حساب
 * أو مستند قديم بيرجع للمذكر.
 * The address follows the stored gender: a female account reads the feminine form, a male account the
 * masculine, and no account or an old document falls back to the masculine.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GenderedTextTest {
    private val base get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun theStoredGenderPicksTheForm() {
        Accounts.setGenderLast(base, GenderText.FEMALE)
        val female = GenderText.gendered(base)
        assertEquals(base.getString(R.string.essay_hint_female), female.getString(R.string.essay_hint))
        assertTrue(female.getString(R.string.essay_hint) != base.getString(R.string.essay_hint))

        Accounts.setGenderLast(base, GenderText.MALE)
        val male = GenderText.gendered(base)
        assertEquals(base.getString(R.string.essay_hint), male.getString(R.string.essay_hint))
    }

    @Test fun aStringWithoutAFeminineFormStaysTheSame() {
        Accounts.setGenderLast(base, GenderText.FEMALE)
        val female = GenderText.gendered(base)
        // نص مالهوش صيغة مؤنث مسجلة بيرجع زي ما هو، مش فاضي.
        // A string with no registered feminine form comes back as it is, never empty.
        assertEquals(base.getString(R.string.sources_title), female.getString(R.string.sources_title))
        assertTrue(female.getString(R.string.sources_title).isNotBlank())
    }
}
