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
import com.maat.legal.ui.compose.LawyerScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * مساحة المحامي: الموكلين وقضاياهم، على الجهاز بس. الشاشة دي هي الباب اللي بيفتح ملف كل موكل.
 *
 * The lawyer's space: clients and their cases, on the device only. This screen is the door that opens
 * each client's file.
 */
@AndroidEntryPoint
class LawyerActivity : BaseActivity() {

    private val viewModel: LawyerViewModel by viewModels()
    private val ui = mutableStateOf(LawyerViewModel.UiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.lawyer_title)
        setScreenContent(titleTag = "lawyer_title") {
            LawyerScreen(
                state = ui.value,
                onQueryChange = { viewModel.onQueryChange(it) },
                onAddClient = { name, father, phone -> viewModel.addClient(name, father, phone) { } },
                onOpenClient = { startActivity(ClientFileActivity.intent(this, it)) },
                onLoadMore = { viewModel.loadMore() }
            )
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { ui.value = it }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // الرجوع من ملف موكل لازم يبان فيه: الموكل الجديد وقضاياه اللي اتضافت هناك.
        // Coming back from a client's file has to show: the new client and the cases added there.
        viewModel.refresh()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, LawyerActivity::class.java)
    }
}
