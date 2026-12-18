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
import com.maat.legal.ui.compose.ClientFileScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * ملف موكل واحد: نوتة المحامي عليه وقضاياه. النوتة بتتحفظ لوحدها، وبرضه بتتحفظ في آخر لحظة قبل
 * الخروج عشان مايفضلش آخر حرف معلّق.
 *
 * One client's file: the lawyer's note on them and their cases. The note saves itself, and it is
 * saved once more on the way out so no last letter stays pending.
 */
@AndroidEntryPoint
class ClientFileActivity : BaseActivity() {

    private val viewModel: ClientFileViewModel by viewModels()
    private val ui = mutableStateOf(ClientFileViewModel.UiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clientId = intent.getStringExtra(EXTRA_CLIENT_ID).orEmpty()
        if (clientId.isEmpty()) {
            finish()
            return
        }
        title = getString(R.string.client_file_title)
        viewModel.start(clientId)
        setScreenContent(titleTag = "client_file_title") {
            ClientFileScreen(
                state = ui.value,
                onNoteChange = { viewModel.onNoteChange(it) },
                onAddCase = { t, kind, court, number ->
                    viewModel.addCase(t, kind, court, number) { id ->
                        startActivity(CaseActivity.intent(this, id))
                    }
                },
                onOpenCase = { startActivity(CaseActivity.intent(this, it)) }
            )
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { ui.value = it }
            }
        }
    }

    override fun onStop() {
        viewModel.saveNoteNow()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        // قضية اتضافت أو اتعدلت في الشاشة اللي بعدها، فالقايمة بتتقرا تاني.
        // A case was added or edited on the screen beyond, so the list is read again.
        viewModel.refresh()
    }

    companion object {
        const val EXTRA_CLIENT_ID = "client_id"

        fun intent(context: Context, clientId: String): Intent =
            Intent(context, ClientFileActivity::class.java).putExtra(EXTRA_CLIENT_ID, clientId)
    }
}
