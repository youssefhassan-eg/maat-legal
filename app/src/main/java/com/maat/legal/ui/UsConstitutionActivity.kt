package com.maat.legal.ui

import android.content.Context
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.data.ConstitutionDoc
import com.maat.legal.data.ForeignConstitutionIndex
import com.maat.legal.data.UsConstitutionStore
import com.maat.legal.ui.compose.ConstitutionRow
import com.maat.legal.ui.compose.ConstitutionRowStatus
import com.maat.legal.ui.compose.UsConstitutionActions
import com.maat.legal.ui.compose.UsConstitutionScreen
import com.maat.legal.ui.compose.UsConstitutionUiState
import com.maat.legal.util.AppExecutors
import kotlinx.coroutines.launch

/**
 * شاشة الدولة: الدستور الفيدرالي (مضمّن في التطبيق) ودساتير الخمسين ولاية (بتتنزّل عند الطلب
 * وتتحفظ على الجهاز). الفهرس بيتقرا بره الخيط الرئيسي، وكل صف بيقول حالته: محتاج تحميل، بيتنزّل،
 * محفوظ على الجهاز.
 *
 * The country screen: the federal Constitution (bundled) and the fifty state constitutions
 * (downloaded on demand and kept on the device). The index is read off the main thread, and every row
 * says its state: needs a download, downloading, saved on the device.
 */
class UsConstitutionActivity : BaseActivity() {

    private var index: ForeignConstitutionIndex? = null

    internal lateinit var uiState: UsConstitutionUiState

    internal lateinit var actions: UsConstitutionActions

    /** الصفوف اللي الشاشة بترسمها الآن، عشان الاختبار يشوفها. / The rows the screen draws now, for the test. */
    internal var rows: List<ConstitutionRow> = emptyList()
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.foreign_us_name)
        uiState = UsConstitutionUiState(
            intro = getString(R.string.foreign_us_intro),
            noticeTitle = getString(R.string.foreign_notice_title),
            notice = getString(R.string.foreign_notice),
            federalTitle = getString(R.string.foreign_federal_title),
            statesTitle = getString(R.string.foreign_states_title)
        )
        actions = Actions()
        setScreenContent { UsConstitutionScreen(uiState, actions) }
        // الفهرس من أصول التطبيق بره الخيط الرئيسي، والشاشة بتترسم فاضية وبعدين تتملى.
        // The index comes from the app's assets off the main thread; the screen draws empty and fills in.
        AppExecutors.diskIO.execute {
            val loaded = ForeignConstitutionIndex.load(this)
            AppExecutors.main {
                index = loaded
                render(UsConstitutionStore.states.value)
            }
        }
        watchDownloads()
    }

    /**
     * بيسمع لحالة التنزيلات طول ما الشاشة ظاهرة: أول قراءة بترجّع الشاشة لحالتها بعد إعادة البناء،
     * والجمع بيقف وهي غايبة.
     *
     * Listens to the downloads for as long as the screen is visible: the first read puts a rebuilt
     * screen back where it was, and collection stops while it is away.
     */
    private fun watchDownloads() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                UsConstitutionStore.states.collect { render(it) }
            }
        }
    }

    private fun render(states: Map<String, UsConstitutionStore.DownloadState>) {
        val idx = index ?: return
        rows = buildRows(this, idx, states)
        uiState.rows = rows
    }

    private inner class Actions : UsConstitutionActions {
        override fun onRow(row: ConstitutionRow) {
            val idx = index ?: return
            val doc = idx.all.firstOrNull { it.code == row.code } ?: return
            // محفوظ على الجهاز (أو مضمّن): بيفتح على طول من غير نت.
            // Saved on the device (or bundled): it opens at once, with no network.
            if (UsConstitutionStore.isReady(this@UsConstitutionActivity, doc)) {
                open(doc)
                return
            }
            if (row.status == ConstitutionRowStatus.DOWNLOADING) return
            // التنزيل الأول، وبعده الفتح: الضغطة الواحدة بتوصل للنص بدل ما تسيب المستخدم يدوس تاني.
            // The download first, then the open: one tap reaches the text instead of leaving a second tap.
            UsConstitutionStore.ensure(this@UsConstitutionActivity, idx, doc) { ok ->
                AppExecutors.main {
                    if (ok && !isFinishing && !isDestroyed) open(doc)
                }
            }
        }
    }

    private fun open(doc: ConstitutionDoc) {
        startActivity(ConstitutionActivity.intent(this, doc))
    }

    companion object {
        /**
         * صفوف الشاشة من الفهرس والحالة: الفيدرالي أول، وبعده الولايات بترتيب الفهرس، وكل صف بياخد
         * حالته من الجهاز نفسه مش من ذاكرة الشاشة.
         *
         * The screen's rows from the index and the states: the federal text first, then the states in
         * index order, each taking its state from the device itself, not from the screen's memory.
         */
        fun buildRows(
            context: Context,
            index: ForeignConstitutionIndex,
            states: Map<String, UsConstitutionStore.DownloadState>
        ): List<ConstitutionRow> {
            val federal = ConstitutionRow(
                code = index.federal.code,
                title = index.federal.name,
                amended = index.federal.amended,
                bytes = index.federal.bytes,
                status = ConstitutionRowStatus.BUNDLED
            )
            val rest = index.states.map { doc ->
                val state = states[doc.code] ?: UsConstitutionStore.DownloadState()
                val status = when {
                    UsConstitutionStore.isReady(context, doc) -> ConstitutionRowStatus.READY
                    state.running -> ConstitutionRowStatus.DOWNLOADING
                    state.failed -> ConstitutionRowStatus.FAILED
                    else -> ConstitutionRowStatus.NOT_DOWNLOADED
                }
                ConstitutionRow(
                    code = doc.code,
                    title = doc.name + " (" + doc.code + ")",
                    amended = doc.amended,
                    bytes = doc.bytes,
                    status = status,
                    percent = state.percent
                )
            }
            return listOf(federal) + rest
        }
    }
}
