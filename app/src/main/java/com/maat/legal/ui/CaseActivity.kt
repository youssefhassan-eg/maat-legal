package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.ui.compose.CaseScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * قضية واحدة: شرح القضية وخانة الملاحظات، ومعاهم العنوان والمحكمة والرقم. الحفظ لوحده مع كل تعديل.
 *
 * One case: the case description and the notes field, with the title, court and number. Saving
 * happens on its own with every edit.
 */
@AndroidEntryPoint
class CaseActivity : BaseActivity() {

    private val viewModel: CaseViewModel by viewModels()
    private val ui = mutableStateOf(CaseViewModel.UiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val caseId = intent.getStringExtra(EXTRA_CASE_ID).orEmpty()
        if (caseId.isEmpty()) {
            finish()
            return
        }
        title = getString(R.string.case_title)
        viewModel.start(caseId)
        setScreenContent(titleTag = "case_title") {
            CaseScreen(
                state = ui.value,
                onTitleChange = { viewModel.onTitleChange(it) },
                onCaseTypeChange = { viewModel.onCaseTypeChange(it) },
                onCourtChange = { viewModel.onCourtChange(it) },
                onNumberChange = { viewModel.onNumberChange(it) },
                onDescriptionChange = { viewModel.onDescriptionChange(it) },
                onNoteChange = { viewModel.onNoteChange(it) }
            )
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { ui.value = it }
            }
        }
    }

    override fun onStop() {
        viewModel.saveNow()
        super.onStop()
    }

    companion object {
        const val EXTRA_CASE_ID = "case_id"

        fun intent(context: Context, caseId: String): Intent =
            Intent(context, CaseActivity::class.java).putExtra(EXTRA_CASE_ID, caseId)
    }
}
