package com.maat.legal

import com.maat.legal.lawyer.ClientCodes
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * كود الموكل: ستة أرقام وحرفين، والحرف التاني من اسم الأب أو آخر الاسم، والكود بيتطبع قبل ما
 * يتقارن، فالكود اللي اتكتب بهمزة تانية أو بأرقام عربية-هندية بيلاقي نفسه.
 *
 * A client's code: six digits and two letters, the second letter from the father's name or the end
 * of the name, and the code is normalised before it is compared, so a code typed with a different
 * hamza or in Arabic-Indic digits still finds itself.
 */
class LawyerCodesTest {

    @Test fun theLettersComeFromTheNameAndTheFather() {
        assertEquals("ام", ClientCodes.lettersFor("أحمد", "محمود"))
    }

    @Test fun withoutAFatherTheSecondLetterIsTheLastOneInTheName() {
        assertEquals("اد", ClientCodes.lettersFor("أحمد", ""))
    }

    @Test fun aCodeIsSixDigitsAndTwoLetters() {
        val code = ClientCodes.generate("سارة", "علي", emptySet(), Random(7))
        assertEquals(8, code.length)
        assertTrue("أول ستة لازم أرقام / the first six must be digits: $code", code.take(6).all { it in '0'..'9' })
        assertEquals("سع", code.drop(6))
    }

    @Test fun theGeneratedCodeIsNeverOneThatIsAlreadyTaken() {
        val taken = HashSet<String>()
        var seed = 1
        repeat(50) {
            val code = ClientCodes.generate("منى", "حسن", taken, Random(seed++))
            assertFalse("كود متكرر / a repeated code: $code", ClientCodes.normalise(code) in taken)
            taken += ClientCodes.normalise(code)
        }
        assertEquals(50, taken.size)
    }

    @Test fun theCodeIsNormalisedBeforeItIsCompared() {
        // الهمزة والتاء المربوطة والأرقام العربية-الهندية كلهم بيرجعوا لنفس الشكل.
        // Hamza, ta marbuta and Arabic-Indic digits all come back to the same shape.
        assertEquals(ClientCodes.normalise("٤٨٢٩١٣أم"), ClientCodes.normalise("482913ام"))
        assertEquals(ClientCodes.normalise("482913 أم"), ClientCodes.normalise("482913أم"))
    }

    @Test fun aNameWithNoLettersStillGivesAFullCode() {
        // الاسم من أرقام بس: الحروف بتبقى البديل، والكود بيفضل ٦ أرقام وحرفين.
        // The name is digits only: the letters become the stand-in, and the code stays six digits and
        // two letters.
        val code = ClientCodes.generate("١٢٣", "", emptySet(), Random(3))
        assertEquals(8, code.length)
        assertEquals("اا", code.drop(6))
        assertTrue(code.take(6).all { it in '0'..'9' })
    }
}
