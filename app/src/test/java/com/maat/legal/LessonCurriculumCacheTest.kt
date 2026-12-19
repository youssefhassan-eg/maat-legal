package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.util.AppExecutors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * المنهج بيتفك مرة واحدة في عمر العملية، والتسخين بيحصل في الخلفية عند بدء التطبيق.
 *
 * قبل كده كل نداء كان بيقرا `lessons/curriculum.json` من الأصول ويفك الـJSON من جديد، وست شاشات
 * بتنده عليه في كل رسم — يعني قراية ملف على الخيط الرئيسي عند كل تحديث للسطور.
 *
 * The curriculum is parsed once per process, and the warm-up happens in the background at app start.
 *
 * Before this, every call read `lessons/curriculum.json` from the assets and parsed the JSON again,
 * and six screens call it on every redraw - a file read on the main thread on every label refresh.
 */
@RunWith(RobolectricTestRunner::class)
// targetSdk في البيان ٣٦، وأقصى إصدار بيدعمه الروبوليكتريك اللي عندنا ٣٥، فالتست بيثبّت ٣٤ زي باقي
// تستات الريبو. من غير السطر ده Robolectric بيرفض يشتغل أصلًا.
// The manifest targetSdk is 36 and the Robolectric we ship supports up to 35, so the test pins 34 like
// the rest of the repo. Without it Robolectric refuses to configure at all.
@Config(sdk = [34])
class LessonCurriculumCacheTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /**
     * التطبيق بيسخّن المنهج عند البدء، فبنستنى التسخين يخلص وبعدها بنصفّر الكاش عشان كل تست يبدأ
     * من أول قراية زي ما هو متوقع.
     * The app warms the curriculum at start, so the warm-up is drained first and the cache is cleared
     * after it, so every test starts from a first read the way it expects.
     */
    @Before fun freshStart() {
        AppExecutors.drain()
        LessonRepository.clearCache()
    }

    @After fun leaveItClean() {
        LessonRepository.clearCache()
        AppExecutors.drain()
    }

    /** النداء التاني بيرجّع نفس القائمة، مش قراية جديدة. / The second call hands back the same list. */
    @Test fun theCurriculumIsParsedOnceAndTheSameListComesBack() {
        assertFalse("الكاش بيبدأ فاضي / the cache starts empty", LessonRepository.isCached)
        val first = LessonRepository.curriculum(ctx)
        assertTrue("أول قراية بتملأ الكاش / the first read fills the cache", LessonRepository.isCached)
        val second = LessonRepository.curriculum(ctx)
        assertSame("التاني من الكاش مش من الملف / the second one comes from the cache, not the file", first, second)
    }

    /** تصفير الكاش بيرجّع القراية من الأول، والناتج نفسه. / Clearing re-reads, and the result is the same. */
    @Test fun clearingTheCacheParsesAgainAndGivesTheSameCurriculum() {
        val first = LessonRepository.curriculum(ctx)
        LessonRepository.clearCache()
        assertFalse("بعد التصفير الكاش فاضي / the cache is empty after clearing", LessonRepository.isCached)
        val second = LessonRepository.curriculum(ctx)
        assertNotSame("قراية جديدة مش نفس القائمة / a new parse, not the same list", first, second)
        assertEquals(
            "نفس الملف بيدي نفس الوحدات / the same file gives the same units",
            first.map { it.title },
            second.map { it.title }
        )
        assertEquals(
            "ونفس عدد الدروس / and the same lesson count",
            first.sumOf { it.lessons.size },
            second.sumOf { it.lessons.size }
        )
    }

    /** التسخين بيملأ الكاش من الخيط الخلفي قبل أي شاشة. / The warm-up fills it from the background. */
    @Test fun warmingFillsTheCacheFromTheBackground() {
        LessonRepository.warm(ctx)
        assertTrue("شغل الخلفية خلص / the background work finished", AppExecutors.drain())
        assertTrue(
            "المنهج جاهز قبل ما أول شاشة تسأل / the curriculum is ready before the first screen asks",
            LessonRepository.isCached
        )
    }
}
