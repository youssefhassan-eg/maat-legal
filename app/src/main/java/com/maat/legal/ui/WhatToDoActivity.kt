package com.maat.legal.ui

import android.os.Bundle
import com.maat.legal.R
import com.maat.legal.lessons.WhatToDoRepository
import com.maat.legal.ui.compose.WtdCaseScreen
import com.maat.legal.ui.compose.WtdErrorScreen
import com.maat.legal.ui.compose.WtdListScreen

/**
 * «أعمل إيه؟»: the list of cases, and one case read in a fixed order. Works offline from the
 * bundled file. The content is Compose; the top bar stays the shared one.
 */
class WhatToDoActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val section = WhatToDoRepository.load(this)
        title = getString(R.string.wtd_title)
        val id = intent.getStringExtra(EXTRA_CASE_ID)
        val case = section?.cases?.firstOrNull { it.id == id }
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent {
            when {
                                section == null -> WtdErrorScreen(getString(R.string.wtd_load_failed))
                                case == null -> WtdListScreen(section.disclaimer, section.cases) { c ->
                                    startActivity(android.content.Intent(this@WhatToDoActivity, WhatToDoActivity::class.java).putExtra(EXTRA_CASE_ID, c.id))
                                }
                                else -> {
                                    this@WhatToDoActivity.title = case.question
                                    WtdCaseScreen(case, section.disclaimer)
                                }
                            }
        }
    }

    companion object { const val EXTRA_CASE_ID = "wtd_case_id" }
}
