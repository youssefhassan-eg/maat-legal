package com.maat.legal

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.AccessCode
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.AccessCodeActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * شاشة كود الحساب: الكود الصالح بيثبت الحساب ويسجّل نوعه، والمستعمل والمش موجود بيترفضوا بكودهم،
 * والكود المولَّد أربعتاشر رقم وبعدهم كلمة نوعه ملزوقة.
 *
 * The account-code screen: a valid code verifies the account and records its type, a used one and a
 * missing one are refused with their codes, and a generated code is fourteen digits with its type
 * word glued on.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class AccessCodeTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val me = SignedInUser("s1", "s@example.com", "منى")
    private val fake = FakeBackend(me)

    init {
        // كل اختبار بيبدأ بحساب لسه مش موثّق، زي حساب جديد.
        // Every test starts with an account that is not verified yet, the way a new one is.
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
        Accounts.store(
            ctx, me,
            AccountState(suspended = false, approvedTeacher = false, requestStatus = null, verified = false)
        )
        SubmissionService.backend = fake
    }

    @get:org.junit.Rule
    val compose = createAndroidComposeRule<AccessCodeActivity>()

    @After
    fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
        ctx.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun type(code: String) {
        compose.onNodeWithTag("code_field").performTextReplacement(code)
        compose.onNodeWithTag("code_submit").performClick()
    }

    @Test
    fun aStudentCodeVerifiesTheAccountAndRecordsItsType() {
        type("MAAT-AAAA-2222")
        assertEquals("the code the screen sent", "MAAT-AAAA-2222", fake.redeemed)
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the screen says it was accepted: " + line, line.contains("اتحقق"))
        assertFalse("the account is no longer waiting for a code", line.contains("مش موثّق"))
    }

    @Test
    fun theStatusLineIsDrawnOnScreenNotOnlyKeptInTheState() {
        type("MAAT-AAAA-2222")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the activity recorded the line: " + line, line.isNotBlank())
        // السطر اللي الحالة بتحمله لازم يكون مرسوم على الشاشة، مش محفوظ في الكائن وبس.
        // The line the state holds has to be drawn on the screen, not only kept in the object.
        compose.waitForIdle()
        compose.onNodeWithText(line).assertExists()
    }

    @Test
    fun aUsedCodeIsRefusedWithItsCode() {
        type("MAAT-CCCC-4444")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("it says the code was used: " + line, line.contains("مستعمل"))
        assertTrue("and it carries the code a developer can search: " + line, line.contains(AccessCode.USED))
        assertNull("nothing was redeemed", fake.redeemed)
    }

    @Test
    fun aCodeThatDoesNotExistIsRefusedWithItsCode() {
        type("MAAT-ZZZZ-9999")
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("it says the code does not exist: " + line, line.contains("مش موجود"))
        assertTrue("and it carries the code a developer can search: " + line, line.contains(AccessCode.NOT_FOUND))
    }

    @Test
    fun anEmptyCodeSaysSoAndAsksNothingFromTheCloud() {
        compose.onNodeWithTag("code_submit").performClick()
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertEquals("no code, no cloud call", "مفيش كود مكتوب.", line)
        assertNull("nothing was redeemed", fake.redeemed)
    }

    @Test
    fun aGeneratedCodeIsFourteenDigitsStartingWithTheUniversityCode() {
        // كود الطالب ١٤ رقم: أول ٣ أرقام كود الجامعة، والباقي عشوائي، وأرقام بس من غير أي رموز.
        // A student code is 14 digits: the first three are the university code, the rest are random,
        // and they are digits only with no symbols at all.
        val backend = FirebaseSubmissionBackend()
        val made = (1..50).map { backend.newCode("جامعة القاهرة") }
        val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        made.forEach { code ->
            // الأربعتاشر رقم، وبعدهم كلمة النوع ملزوقة: student للطالب.
            // Fourteen digits, then the type word glued on: student for a student.
            val digits = AccessCode.digitsOf(code)
            assertEquals("fourteen digits before the word: " + code, 14, digits.length)
            assertTrue("digits only before the word: " + code, digits.all { it in '0'..'9' })
            assertTrue("it ends with the word student: " + code, code.endsWith(AccessCode.TYPE_STUDENT))
            assertEquals("and the word is not part of the digits: " + code, AccessCode.TYPE_STUDENT, AccessCode.suffixOf(code))
            assertTrue("it opens with Cairo's code: " + code, code.startsWith("102"))
            // الأربعة اللي بعدهم سنة الإصدار: رقم سنة صحيح، وهو السنة اللي اتولد فيها الكود.
            // The next four are the issue year: a real year, and the year the code was made in.
            val year = code.substring(3, 7).toInt()
            assertTrue("a real year: " + code, year in 2000..2100)
            assertEquals("the issue year: " + code, thisYear, year)
            assertFalse("no separators and no address: " + code, code.any { it == '-' || it == ' ' || it == '@' })
        }
        assertEquals("fifty codes, fifty different ones", 50, made.toSet().size)
        // الجامعة اللي مش في اللستة، والخريج، بياخدوا ١٠٠.
        // A university that is not in the list, and the graduate, take 100.
        val unknown = backend.newCode("جامعة مش موجودة")
        assertTrue("unknown university: " + unknown, unknown.startsWith("100"))
        val graduate = backend.newCode(com.maat.legal.data.Universities.GRADUATE)
        assertTrue("a graduate: " + graduate, graduate.startsWith("100"))
        // السنة اللي بتتبعت بتتكتب في مكانها بالظبط، مش سنة الساعة.
        // The year that is passed is written in its place, not the clock's year.
        val fixed = backend.newCode("جامعة القاهرة", 2026)
        assertEquals("the year goes right after the university: " + fixed, "2026", fixed.substring(3, 7))
        assertEquals("and the whole shape is fixed: " + fixed, 14, AccessCode.digitsOf(fixed).length)
        assertTrue("with the word student at the end: " + fixed, fixed.endsWith(AccessCode.TYPE_STUDENT))
    }

    @Test
    fun everyUniversityHasItsOwnThreeDigitCode() {
        // كل جامعة في التطبيق ليها ٣ أرقام ثابتة، ومفيش رقمين لنفس الجامعة، والقاهرة ١٠٢.
        // Every university in the app has its own fixed three digits, no two share a number, and
        // Cairo is 102.
        val all = com.maat.legal.data.Universities.ALL.map { it.name }
        val codes = all.map { com.maat.legal.data.Universities.codeOf(it) }
        assertTrue("three digits each: " + codes, codes.all { it.length == 3 && it.all { ch -> ch in '0'..'9' } })
        assertEquals("no two universities share a code", all.size, codes.toSet().size)
        assertFalse("none of them takes the other-code 100", codes.contains(com.maat.legal.data.Universities.CODE_OTHER))
        assertEquals("Cairo is 102", "102", com.maat.legal.data.Universities.codeOf("جامعة القاهرة"))
        assertEquals("anything else is 100", "100", com.maat.legal.data.Universities.codeOf("جامعة مش موجودة"))
        assertEquals("and so is a graduate", "100", com.maat.legal.data.Universities.codeOf(com.maat.legal.data.Universities.GRADUATE))
    }

    @Test
    fun aTeacherCodeIsFourteenDigitsStartingWithSixHundred() {
        // كود المدرّس ١٤ رقم بنفس الشكل، وباديئه ٦٠٠، ومفيش جامعة واخدة البادئة دي، فالرقم مايتقريش
        // كود طالب في أي جامعة.
        // A teacher code is 14 digits in the same shape, opens with 600, and no university takes that
        // prefix, so the number never reads as a student code at some university.
        val backend = FirebaseSubmissionBackend()
        val made = (1..50).map { backend.newTeacherCode() }
        val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        made.forEach { code ->
            // نفس الشكل، وبعد الأربعتاشر رقم كلمة teacher.
            // The same shape, and after the fourteen digits the word teacher.
            val digits = AccessCode.digitsOf(code)
            assertEquals("fourteen digits before the word: " + code, 14, digits.length)
            assertTrue("digits only before the word: " + code, digits.all { it in '0'..'9' })
            assertTrue("it ends with the word teacher: " + code, code.endsWith(AccessCode.TYPE_TEACHER))
            assertEquals("and its type is read from that word: " + code, AccessCode.TYPE_TEACHER, AccessCode.suffixOf(code))
            assertTrue("it opens with the teacher prefix: " + code, code.startsWith(AccessCode.TEACHER_PREFIX))
            assertEquals("the issue year right after the prefix: " + code, thisYear, code.substring(3, 7).toInt())
            assertFalse("no separators: " + code, code.any { it == '-' || it == ' ' || it == '@' })
        }
        assertEquals("fifty codes, fifty different ones", 50, made.toSet().size)
        assertEquals("the prefix is 600", "600", AccessCode.TEACHER_PREFIX)
        val universityCodes = com.maat.legal.data.Universities.ALL.map { com.maat.legal.data.Universities.codeOf(it.name) }
        assertFalse("no university takes the teacher prefix", universityCodes.contains(AccessCode.TEACHER_PREFIX))
        // والسنة اللي بتتبعت بتتكتب في مكانها، زي كود الطالب بالظبط.
        // The year that is passed is written in its place, exactly as in a student code.
        assertEquals("the year goes right after the prefix", "2026", backend.newTeacherCode(2026).substring(3, 7))
    }

    @Test
    fun aStudentCodeEndsWithTheWordStudent() {
        // كود الطالب: أربعتاشر رقم وبعدهم كلمة student ملزوقة، من غير شرطة ولا مسافة.
        // A student code: fourteen digits then the word student glued on, with no dash and no space.
        val backend = FirebaseSubmissionBackend()
        val code = backend.newCode("جامعة القاهرة", 2026)
        assertTrue("أربعتاشر رقم وبعدهم student: " + code, code.endsWith(AccessCode.TYPE_STUDENT))
        assertEquals("والأرقام أربعتاشر: " + code, 14, AccessCode.digitsOf(code).length)
        assertTrue("أرقام بس قبل الكلمة: " + code, AccessCode.digitsOf(code).all { it in '0'..'9' })
        assertEquals("والنوع بيتقري من اللاحقة: " + code, AccessCode.TYPE_STUDENT, AccessCode.suffixOf(code))
        assertFalse("مفيش فاصل بينهم: " + code, code.contains("-") || code.contains(" "))
        assertEquals("والكود كله هو المفتاح زي ما هو: " + code, code, backend.cleanCode(code))
    }

    @Test
    fun aTeacherCodeEndsWithTheWordTeacher() {
        // كود المدرّس: نفس الأربعتاشر رقم ببادئة ٦٠٠، وبعدهم كلمة teacher.
        // A teacher code: the same fourteen digits with the 600 prefix, then the word teacher.
        val backend = FirebaseSubmissionBackend()
        val code = backend.newTeacherCode(2026)
        assertTrue("وبعده teacher: " + code, code.endsWith(AccessCode.TYPE_TEACHER))
        assertTrue("وبادئته ٦٠٠: " + code, code.startsWith(AccessCode.TEACHER_PREFIX))
        assertEquals("والأرقام أربعتاشر: " + code, 14, AccessCode.digitsOf(code).length)
        assertEquals("والنوع من اللاحقة: " + code, AccessCode.TYPE_TEACHER, AccessCode.suffixOf(code))
        assertFalse("مفيش فاصل: " + code, code.contains("-") || code.contains(" "))
    }

    @Test
    fun theCodeTypeIsReadFromTheSuffixFirstAndFromTheFieldSecond() {
        // النوع بيتقري من لاحقة الكود الأول، وحقل codeType هو الاحتياطي للأكواد القديمة اللي أرقام بس.
        // The type is read from the code's suffix first, and the codeType field is the fallback for old
        // codes that are digits only.
        val backend = FirebaseSubmissionBackend()
        val digits = backend.digitsFor("جامعة القاهرة", 2026, java.util.Random(7))
        assertEquals("وكود الخريج بآخر graduate", AccessCode.TYPE_GRADUATE, AccessCode.suffixOf(backend.newGraduateCode("", 2026)))
        Accounts.store(ctx, me, AccountState(
            suspended = false, approvedTeacher = false, requestStatus = null,
            codeType = AccessCode.TYPE_STUDENT, code = digits + AccessCode.TYPE_TEACHER
        ))
        assertEquals("اللاحقة هي اللي بتحكي، مش الحقل", AccessCode.TYPE_TEACHER, Accounts.codeType(ctx, me.uid))
        assertEquals("والحروف الكبيرة زي الصغيرة", AccessCode.TYPE_TEACHER, AccessCode.suffixOf(digits + "TEACHER"))
        Accounts.store(ctx, me, AccountState(
            suspended = false, approvedTeacher = false, requestStatus = null,
            codeType = AccessCode.TYPE_GRADUATE, code = "10020265103666"
        ))
        assertEquals("وكود قديم أرقام بس: النوع من الحقل", AccessCode.TYPE_GRADUATE, Accounts.codeType(ctx, me.uid))
    }

    @Test
    fun anOldFourteenDigitCodeIsStillAccepted() {
        // الكود القديم اللي أرقام بس لسه بيتقبل زي ما هو، ومش محتاج يتعاد.
        // An old code that is digits only is still accepted the way it is, and does not need reissuing.
        assertTrue("كود قديم أربعتاشر رقم", AccessCode.shapeOk("10020265103666"))
        assertEquals("ومفيش لاحقة عليه", "", AccessCode.suffixOf("10020265103666"))
        assertEquals("والأرقام هي الكود كله", "10020265103666", AccessCode.digitsOf("10020265103666"))
        assertFalse("وناقص رقم مش كود", AccessCode.shapeOk("1002026510366"))
        assertFalse("وزيادة رقم مش كود", AccessCode.shapeOk("100202651036661"))
    }

    @Test
    fun aCodeWithAWordThatIsNotOneOfTheThreeIsRefused() {
        // التلاتة بس اللي بيتقبلوا في آخر الكود، وأي كلمة تانية بترجع بكود الشكل بدل ما تدور في السحابة.
        // Only the three are accepted at the end of a code, and any other word comes back with the
        // shape's code instead of searching the cloud.
        val backend = FirebaseSubmissionBackend()
        val digits = backend.digitsFor("جامعة القاهرة", 2026, java.util.Random(7))
        assertTrue("student", AccessCode.shapeOk(digits + AccessCode.TYPE_STUDENT))
        assertTrue("teacher", AccessCode.shapeOk(digits + AccessCode.TYPE_TEACHER))
        assertTrue("graduate", AccessCode.shapeOk(digits + AccessCode.TYPE_GRADUATE))
        assertFalse("كلمة غلط", AccessCode.shapeOk(digits + "teachr"))
        assertFalse("كلمة غريبة", AccessCode.shapeOk(digits + "xyz"))
        assertFalse("كلمة ملزوقة بحاجة", AccessCode.shapeOk(digits + "student1"))
        assertFalse("ومسافة جوه", AccessCode.shapeOk(digits + " student1"))
        assertEquals("والمفتاح بيرجع لشكله القياسي: حروف كبيرة", digits + AccessCode.TYPE_STUDENT, backend.cleanCode(digits + "STUDENT"))
        assertEquals("ومسافة في النص", digits + AccessCode.TYPE_TEACHER, backend.cleanCode(digits + " TEACHER"))
    }

    @Test
    fun aCodeTypedWithTheDigitsAloneStillFindsItsFullShape() {
        // اللي بيسمع الكود أو بيكتبه على موبايل ممكن يفوّت الكلمة: الشكل الكامل بيتجرب الأول، وبعده
        // الأربعتاشر رقم بالتلاتة أشكال، وأول واحد بيلاقي مستنده هو اللي بيمشي.
        // Someone who hears the code or types it on a phone may drop the word: the full shape is tried
        // first, then the fourteen digits in the three forms, and the first one with a document wins.
        val backend = FirebaseSubmissionBackend()
        val digits = backend.digitsFor("جامعة القاهرة", 2026, java.util.Random(7))
        assertEquals(
            "الرقم لوحده: هو الأول، وبعده التلاتة أشكال",
            listOf(digits, digits + "student", digits + "teacher", digits + "graduate"),
            backend.codeCandidates(digits)
        )
        assertEquals(
            "والشكل الكامل بيتجرب الأول لوحده",
            listOf(digits + "teacher"),
            backend.codeCandidates(digits + "teacher")
        )
        assertEquals(
            "والحروف الكبيرة بترجع للصيغة القياسية",
            listOf(digits + "student"),
            backend.codeCandidates(digits + "STUDENT")
        )
        assertNull("والشكل الغلط مالوش أشكال", backend.codeCandidates(digits + "teachr"))
        assertEquals("والفاضي فاضي", emptyList<String>(), backend.codeCandidates("  "))
    }

    @Test
    fun theCodeTypeIsWrittenInEnglishInEveryLanguage() {
        // الدكتور طلب نوع الكود بالإنجليزي دايماً: student وteacher وgraduate، في العربي والإنجليزي.
        // The doctor asked for the code's type in English always: student, teacher and graduate, in
        // Arabic and in English.
        assertEquals("student", ctx.getString(com.maat.legal.util.codeTypeLabelRes(AccessCode.TYPE_STUDENT)))
        assertEquals("teacher", ctx.getString(com.maat.legal.util.codeTypeLabelRes(AccessCode.TYPE_TEACHER)))
        assertEquals("graduate", ctx.getString(com.maat.legal.util.codeTypeLabelRes(AccessCode.TYPE_GRADUATE)))
        assertEquals("نوع مش معروف مالوش نص", 0, com.maat.legal.util.codeTypeLabelRes(""))
        val en = android.content.res.Configuration(ctx.resources.configuration).apply {
            setLocale(java.util.Locale.ENGLISH)
        }
        val enCtx = ctx.createConfigurationContext(en)
        assertEquals("the same word in English", "teacher", enCtx.getString(com.maat.legal.util.codeTypeLabelRes(AccessCode.TYPE_TEACHER)))
        assertEquals("and the same one for a student", "student", enCtx.getString(com.maat.legal.util.codeTypeLabelRes(AccessCode.TYPE_STUDENT)))
    }

    @Test
    fun aTeacherCodeVerifiesTheAccountAsATeacher() {
        // كود نوعه teacher بيتقبل زي كود الطالب، والحساب بيتقال نوعه بالإنجليزي.
        // A code whose type is teacher is accepted like a student's, and the account's type is said in
        // English.
        fake.codes += AccessCode("60020260000001", AccessCode.TYPE_TEACHER, "")
        type("60020260000001")
        assertEquals("the code the screen sent", "60020260000001", fake.redeemed)
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the screen says it was accepted: " + line, line.contains("اتحقق"))
        assertTrue("and it says the type in English: " + line, line.contains("teacher"))
        assertFalse("and never calls a teacher a student: " + line, line.contains("student"))
    }

    @Test
    fun aTeacherWhoHasACodeSeesTheCodeAndItsType() {
        // المدرّس اللي عنده كود بيشوف رقمه ونوعه، والمدرّس اللي مالوش كود بيشوف سطر المعلم.
        // A teacher who has a code sees the number and its type, and a teacher with no code sees the
        // teacher line.
        Accounts.store(
            ctx, me,
            AccountState(
                suspended = false, approvedTeacher = true, requestStatus = "approved",
                verified = true, codeType = AccessCode.TYPE_TEACHER, code = "60020260000001"
            )
        )
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        val line = compose.activity.rendered["code_status"].orEmpty()
        assertTrue("the code is on the line: " + line, line.contains("60020260000001"))
        assertTrue("and the type is English: " + line, line.contains("teacher"))
    }
}
