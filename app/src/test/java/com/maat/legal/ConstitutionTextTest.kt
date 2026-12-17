package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.ForeignConstitutionIndex
import com.maat.legal.util.ConstitutionText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * البحث في نصوص الدساتير: برقم المادة (بالرقم العادي أو الروماني) أو بالاسم الإنجليزي، والاستعلام
 * العربي بيترجّع فاضي والشاشة هي اللي بتقول ليه.
 *
 * Searching the constitution texts: by article number (plain or Roman) or by English name; an Arabic
 * query returns nothing and the screen is what says why.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConstitutionTextTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val federal: String by lazy {
        ctx.assets.open(ForeignConstitutionIndex.FEDERAL_ASSET).bufferedReader().use { it.readText() }
    }
    private val units: List<String> by lazy { ConstitutionText.paragraphs(federal) }

    @Test fun theFederalTextIsSplitIntoUnitsThatCanBeRead() {
        assertTrue("وحدات قليلة: " + units.size, units.size > 20)
        assertTrue("النص ما اتقسمش للوحاته", units.any { it.contains("We the People") })
    }

    @Test fun aNumberFindsItsArticleHeadingIncludingTheRomanForm() {
        val hits = ConstitutionText.find(units, "1")
        assertTrue("مفيش نتيجة للرقم ١", hits.isNotEmpty())
        val first = units[hits.first()]
        assertTrue("أول نتيجة مش عنوان مادة: " + first.take(60), first.contains("Article") || first.contains("Section"))
        assertTrue(ConstitutionText.find(units, "4").isNotEmpty())
    }

    @Test fun anEnglishNameFindsItsUnit() {
        val hits = ConstitutionText.find(units, "We the People")
        assertTrue(hits.isNotEmpty())
        assertTrue(units[hits.first()].contains("We the People"))
    }

    @Test fun anArabicQueryFindsNothingAndIsFlagged() {
        assertTrue(ConstitutionText.hasArabicLetters("الدستور"))
        assertTrue(ConstitutionText.find(units, "الدستور").isEmpty())
        assertFalse(ConstitutionText.hasArabicLetters("Article 5"))
    }

    @Test fun arabicIndicDigitsAreSearchedAsNumbers() {
        assertEquals("5", ConstitutionText.toAsciiDigits("٥"))
        assertTrue(ConstitutionText.find(units, "٥").isNotEmpty())
    }

    @Test fun theRomanFormIsWrittenTheWayTheTextsWriteIt() {
        assertEquals("IV", ConstitutionText.romanOf(4))
        assertEquals("I", ConstitutionText.romanOf(1))
        assertEquals("", ConstitutionText.romanOf(0))
    }
}
