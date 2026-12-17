package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.ui.compose.ForeignLawActions
import com.maat.legal.ui.compose.ForeignLawScreen
import com.maat.legal.ui.compose.ForeignLawUiState

/**
 * قسم «القانون الأجنبي والمقارن»: بند في القائمة الجانبية، وتحته الولايات المتحدة، وتحتها الدستور
 * الفيدرالي ودساتير الخمسين ولاية. الشاشة دي بتعرض التنبيه والدول، والدولة نفسها ليها شاشتها.
 *
 * The foreign and comparative law section: a row in the side menu, with the United States under it,
 * and the federal Constitution and the fifty state constitutions under that. This screen carries the
 * notice and the countries; a country has a screen of its own.
 */
class ForeignLawActivity : BaseActivity() {

    /** الحالة زي ما الشاشة بترسمها، عشان الاختبار يقرا اللي الشاشة بتقراه. */
    /** The state as the screen draws it, so the test reads what the screen reads. */
    internal lateinit var uiState: ForeignLawUiState

    internal lateinit var actions: ForeignLawActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.foreign_title)
        uiState = ForeignLawUiState(
            intro = getString(R.string.foreign_intro),
            noticeTitle = getString(R.string.foreign_notice_title),
            notice = getString(R.string.foreign_notice),
            countriesTitle = getString(R.string.foreign_countries_title),
            countryName = getString(R.string.foreign_us_name),
            countryDesc = getString(R.string.foreign_us_desc),
            countryOpenDesc = getString(R.string.foreign_us_open)
        )
        actions = object : ForeignLawActions {
            override fun onOpenCountry() {
                startActivity(Intent(this@ForeignLawActivity, UsConstitutionActivity::class.java))
            }
        }
        setScreenContent { ForeignLawScreen(uiState, actions) }
    }
}
