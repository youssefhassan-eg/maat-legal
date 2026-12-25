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
import com.maat.legal.lawyer.sessions.SessionReminders
import com.maat.legal.lawyer.sessions.SessionTimes
import com.maat.legal.ui.compose.SessionActions
import com.maat.legal.ui.compose.SessionScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * جدول الجلسات: الجلسات القادمة واللي فاتت، وإضافة وتعديل وحذف، وتنبيه قبل الجلسة بوقت يختاره
 * المحامي. كله على الجهاز، وشغال من غير إنترنت.
 *
 * The session table: coming and past sessions, adding, editing and deleting, and a reminder before a
 * session by the lead the lawyer chooses. All of it on the device, working with no internet.
 */
@AndroidEntryPoint
class SessionActivity : BaseActivity() {

    private val viewModel: SessionViewModel by viewModels()
    private val ui = mutableStateOf(SessionViewModel.UiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.session_title)
        setScreenContent(titleTag = "session_title") {
            SessionScreen(
                state = ui.value,
                actions = object : SessionActions {
                    override fun onFormChange(form: com.maat.legal.lawyer.sessions.SessionDraft) =
                        viewModel.onFormChange(form)

                    override fun onSave() = viewModel.save()
                    override fun onCancelEdit() = viewModel.cancelEdit()
                    override fun onOpen(id: String) {
                        ui.value.rows.firstOrNull { it.session.id == id }?.let { viewModel.startEdit(it.session) }
                    }

                    override fun onAskDelete(id: String) {
                        ui.value.rows.firstOrNull { it.session.id == id }?.let { viewModel.askDelete(it.session) }
                    }

                    override fun onConfirmDelete() = viewModel.confirmDelete()
                    override fun onCancelDelete() = viewModel.cancelDelete()
                },
                clientActions = object : com.maat.legal.ui.compose.SessionClientActions {
                    override fun onClientQueryChange(text: String) = viewModel.onClientQueryChange(text)
                    override fun onPickClient(id: String) = viewModel.pickClient(id)
                    override fun onClearClient() = viewModel.clearClient()
                    override fun onCreateClient() = viewModel.createClient()
                }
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
        viewModel.refresh()
        // المنبهات بتضيع مع إعادة التشغيل، فبنعيد ظبطها كل مرة الشاشة تبان.
        // Alarms are lost on a restart, so they are set again every time this screen appears.
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                SessionReminders.ensureChannel(this@SessionActivity)
                SessionReminders.rescheduleAll(this@SessionActivity)
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, SessionActivity::class.java)
    }
}
