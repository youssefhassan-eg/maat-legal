package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maat.legal.R
import com.maat.legal.data.PreferencesManager
import com.maat.legal.guide.GuideCatalog
import com.maat.legal.ui.compose.GuideTourActions
import com.maat.legal.ui.compose.GuideTourScreen
import com.maat.legal.ui.compose.GuideTourUi
import com.maat.legal.util.toArabicDigits

/**
 * جولة أول التشغيل: خمس شاشات كاملة، بلا فقاعات فوق الشاشة، وبلا شريط علوي، حتى لا ينافس
 * سهم الرجوع زر «تخطي الدليل». تُعرض مرة واحدة بعد أول فتح، وتُعاد من الإعدادات.
 *
 * The first-run tour: five full screens, no bubbles over the screen, and no top bar, so a back arrow
 * never competes with "skip the guide". It is shown once after the first launch and can be replayed
 * from settings.
 */
class GuideTourActivity : BaseActivity() {

    /** الشاشة بلا شريط علوي: عنوانها جوه المحتوى، والتركيز يبدأ عنده. */
    /** No top bar: the title sits inside the content and focus starts there. */
    override val showTopBar: Boolean = false

    private var index by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.guide_tour_title)
        // الجولة تُسجَّل مشهودة عند فتحها، فلا تعود وحدها في كل تشغيل، وتبقى قابلة للإعادة من الإعدادات.
        // The tour is recorded as seen when it opens, so it does not come back by itself on every
        // launch, and it stays replayable from settings.
        PreferencesManager(this).guideSeenVersion = GuideCatalog.VERSION
        setScreenContent {
            val pages = GuideCatalog.tour
            val i = index.coerceIn(0, pages.lastIndex)
            val page = pages[i]
            GuideTourScreen(
                state = GuideTourUi(
                    title = getString(page.title),
                    spokenTitle = getString(
                        R.string.guide_step_announce,
                        (i + 1).toArabicDigits(),
                        pages.size.toArabicDigits(),
                        getString(page.title)
                    ),
                    stepLabel = getString(
                        R.string.guide_step_counter,
                        (i + 1).toArabicDigits(),
                        pages.size.toArabicDigits()
                    ),
                    sentence = getString(page.sentence),
                    points = page.points.map { getString(it) },
                    index = i,
                    total = pages.size
                ),
                actions = GuideTourActions(
                    onPrev = { if (index > 0) index -= 1 },
                    onNext = { if (index < pages.lastIndex) index += 1 },
                    onFinish = { finish() },
                    onSkip = { finish() }
                )
            )
        }
    }
}
