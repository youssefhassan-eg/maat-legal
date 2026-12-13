package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.data.Db
import com.maat.legal.model.LawBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * لافتة حالة القانون: «لم يبدأ سريانه» للقانون اللي لسه ما بدأش، و«نص غير مقابَل» للساري اللي نصه
 * ما اتقابلش، ومفيش لافتة للقانون الساري المتحقق. والحالتين دول جايين من ملفات القوانين نفسها بعد
 * الزرع، مش من تخمين في الواجهة.
 *
 * The law-state badge: "not yet in force" for a law that has not started, "text not compared" for an
 * in-force law whose text was never checked, and nothing for an in-force law whose text was tracked.
 * Both states come from the bundled law files after seeding, not from a guess in the UI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LawBadgeTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        AssetJsonLoader(ctx).seedIfNeeded()
    }

    @Test fun theBadgeFollowsTheLawsOwnState() {
        assertEquals("[لم يبدأ سريانه] ", LawBadge.prefix(inForce = false, warn = true))
        assertEquals("[نص غير مقابَل] ", LawBadge.prefix(inForce = true, warn = true))
        assertEquals("", LawBadge.prefix(inForce = true, warn = false))
    }

    @Test fun onlyTheLawThatHasNotStartedIsOutOfForce() {
        val laws = Db.content(ctx).getAllLaws()
        assertEquals(
            "القانون الوحيد اللي لسه ما بدأش",
            listOf("eg_crimproc_174_2025"),
            laws.filter { !it.inForce }.map { it.lawId }
        )
    }

    @Test fun theAdmissionGuideIsInForceWithAnUnverifiedText() {
        val guide = Db.content(ctx).getAllLaws().single { it.lawId == "eg_admission_disabled_guide_2026" }
        assertTrue("دليل القبول ساري", guide.inForce)
        assertTrue("وعليه تنبيه", guide.statusWarn)
        // اللافتة الصح للدليل: نص مش مقابَل، مش «لم يبدأ سريانه».
        // The right badge for the guide: unchecked text, not "not yet in force".
        assertEquals("[نص غير مقابَل] ", LawBadge.prefix(guide.inForce, guide.statusWarn))
    }
}
