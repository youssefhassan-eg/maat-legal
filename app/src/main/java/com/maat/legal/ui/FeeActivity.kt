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
import com.maat.legal.ui.compose.FeeActions
import com.maat.legal.ui.compose.FeeScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * حاسبة الرسوم والمصاريف: قيمة الدعوى أو نوع الرسم، والناتج، والحد الأدنى والأقصى مطبقين، وسطر
 * «عن الحاسبة» اللي بيقول إن الأرقام محتاجة مقابلة أخيرة على الجريدة الرسمية.
 *
 * The fees and expenses calculator: the claim's value or the fee's type, the result with the floor and
 * the cap applied, and the "about" line saying the numbers still need a last check against the
 * Official Gazette.
 */
@AndroidEntryPoint
class FeeActivity : BaseActivity() {

    private val viewModel: FeeViewModel by viewModels()
    private val ui = mutableStateOf(FeeViewModel.UiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.fees_title)
        setScreenContent(titleTag = "fees_title") {
            FeeScreen(
                state = ui.value,
                actions = object : FeeActions {
                    override fun onSelect(id: String) = viewModel.select(id)
                    override fun onValueChange(text: String) = viewModel.setValue(text)
                    override fun onOpenSource(url: String) {
                        ExternalLink.open(this@FeeActivity, url)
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
        fun intent(context: Context): Intent = Intent(context, FeeActivity::class.java)
    }
}
