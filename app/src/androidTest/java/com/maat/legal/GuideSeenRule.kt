package com.maat.legal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.PreferencesManager
import com.maat.legal.guide.GuideCatalog
import org.junit.rules.ExternalResource

/**
 * الجولة بتفتح مرة واحدة بعد أول فتح، وبتفتح فوق الرئيسية، فأول frame في التست بيبقى شاشة الجولة مش
 * الرئيسية. القاعدة دي بتسجّل إن الجولة اتشافت قبل ما الشاشة تفتح، فالتست بيقيس الرئيسية نفسها.
 *
 * القاعدة بتتحط بره قاعدة الشاشة في `RuleChain`، لأن ترتيب القواعد هو اللي بيضمن إن التسجيل حصل قبل
 * `onCreate` بتاع الشاشة.
 *
 * The tour opens once after the first launch and comes up over the home screen, so the first frame in
 * a test is the tour, not home. This rule records that the tour has been seen before the screen
 * opens, so the test measures home itself.
 *
 * It goes outside the screen's rule in a `RuleChain`, because the rule order is what guarantees the
 * record happens before the screen's `onCreate`.
 */
class GuideSeenRule(private val seen: Boolean = true) : ExternalResource() {

    override fun before() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // نفس القيمة اللي GuideTourActivity بيكتبها لما الجولة تقفل، فالشرط في MainActivity بيبقى
        // false والشاشة بتفتح على الرئيسية.
        // The same value GuideTourActivity writes when the tour closes, so the condition in
        // MainActivity is false and the screen opens on home.
        // seen = false معناها «تثبيت جديد»: الجولة لسه ما اتشافتش، والمفروض تفتح لوحدها.
        // seen = false means "a fresh install": the tour has not been seen yet and must open by itself.
        PreferencesManager(ctx).guideSeenVersion = if (seen) GuideCatalog.VERSION else 0
    }
}
