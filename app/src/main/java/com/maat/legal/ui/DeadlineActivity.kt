package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.lawyer.deadlines.Residence
import com.maat.legal.ui.compose.DeadlineActions
import com.maat.legal.ui.compose.DeadlineScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * حاسبة المواعيد القانونية: آخر يوم للطعن على الجدول المتحقق، مع نص المادة ومصدرها وأسباب المراجعة،
 * وقائمة العطلات اللي المحامي بيستوردها بنفسه.
 *
 * The legal deadline calculator: the last day to appeal on the verified table, with the article text
 * and its source and the review reasons, and the holiday list the lawyer imports themselves.
 */
@AndroidEntryPoint
class DeadlineActivity : BaseActivity() {

    private val viewModel: DeadlineViewModel by viewModels()
    private val ui = mutableStateOf(DeadlineViewModel.UiState())

    // الملف اللي المحامي بيختاره بيتمسك هنا بس، والقريه في الـViewModel على خيط تاني.
    // The file the lawyer picks is taken here only, and it is read in the ViewModel on another thread.
    private val openHolidays = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importHolidays(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.deadline_title)
        setScreenContent(titleTag = "deadline_title") {
            DeadlineScreen(
                state = ui.value,
                actions = object : DeadlineActions {
                    override fun onSelect(id: String) = viewModel.select(id)
                    override fun onStartChange(text: String) = viewModel.setStart(text)
                    override fun onDistanceChange(text: String) = viewModel.setDistance(text)
                    override fun onResidenceChange(residence: Residence) = viewModel.setResidence(residence)
                    override fun onImportBundledHolidays() = viewModel.importBundledHolidays()
                    override fun onImportHolidays() { openHolidays.launch(arrayOf("text/plain")) }
                    override fun onClearHolidays() = viewModel.clearHolidays()
                    override fun onOpenSource(url: String) {
                        ExternalLink.open(this@DeadlineActivity, url)
                    }
                }
            )
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { ui.value = it }
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, DeadlineActivity::class.java)
    }
}
