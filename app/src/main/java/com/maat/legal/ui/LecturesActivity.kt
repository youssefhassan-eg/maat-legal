package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.maat.legal.ui.compose.LectureItem
import com.maat.legal.ui.compose.LecturesScreen
import com.maat.legal.R
import com.maat.legal.lessons.Lecture
import com.maat.legal.lessons.LectureStore
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.util.toArabicDigitsOf

/**
 * The published lectures. Newest first. Each one says its length and its size
 * before anything is downloaded, and the download resumes where it stopped.
 */
class LecturesActivity : BaseActivity() {

    private val store by lazy { LectureStore(this) }
    /** الحالة اللي الشاشة بترسمها: سطر الحالة وقائمة التسجيلات. */
    /** What the screen draws: the status line and the list of recordings. */
    private val screen = mutableStateOf<Triple<String, String?, List<LectureItem>>>(Triple("", null, emptyList()))
    private var lectures: List<Lecture> = emptyList()

    private val backend get() = SubmissionService.backend

    /** للاختبارات: اللي الشاشة بترسمه بالاسم، عشان الاختبار يقرا اللي بيتعرض مش الـviews. */
    /** For tests: what the screen draws, by name, so a test reads what is shown rather than views. */
    val renderedLines = java.util.concurrent.ConcurrentHashMap<String, String>()
    val renderedActions = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** ترتيب الصفوف زي ما بترسم. */
    /** Row order as drawn. */
    val renderedOrder = java.util.Collections.synchronizedList(ArrayList<String>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent {
            val (line, empty, rows) = screen.value
                                LecturesScreen(
                                    heading = getString(R.string.lec_title),
                                    status = line,
                                    emptyText = empty,
                                    items = rows,
                                    onAction = { item -> lectures.firstOrNull { it.id == item.id }?.let { act(it) } },
                                    onDelete = { item -> lectures.firstOrNull { it.id == item.id }?.let { confirmDelete(it) } }
                                )
        }
        title = getString(R.string.lec_title)
        say(getString(R.string.loading))
        load()
    }

    /** الزرار الواحد في الكارت: تشغيل لو متحمّل، وإلا تنزيل أو متابعة. */
    /** The card's one action: play when downloaded, otherwise download or resume. */
    private fun act(l: Lecture) {
        if (store.isDownloaded(l)) openPlayer(l) else download(l)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** السطر اللي بيتقال لوحده: بيتغير في الشاشة وفي سطر الحالة اللي قارئ الشاشة بيعلنه. */
    /** The spoken status line: it changes on screen and in the live line the reader announces. */
    private fun say(s: String, empty: String? = screen.value.second) {
        screen.value = Triple(s, empty, screen.value.third)
    }

    private fun durationWords(seconds: Int): String = com.maat.legal.util.TimeText.words(this, seconds)

    private fun sizeWords(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        val rounded = Math.round(mb * 10.0) / 10.0
        val shown = if (rounded >= 10 || rounded == Math.floor(rounded)) {
            toArabicDigitsOf(rounded.toInt())
        } else {
            toArabicDigitsOf(rounded.toInt()) + "٫" + toArabicDigitsOf(Math.round((rounded -Math.floor(rounded)) * 10).toInt())
        }
        return getString(R.string.lec_size_mb, shown)
    }

    private fun load() {
        say(getString(R.string.loading))
        backend.listLectures { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.getOrNull()?.let { list ->
                    lectures = list
                    say(
                        if (list.isEmpty()) getString(R.string.lec_empty)
                        else getString(R.string.lec_loaded, toArabicDigitsOf(list.size)),
                        empty = if (list.isEmpty()) getString(R.string.lec_empty) else null
                    )
                    render()
                } ?: run {
                    say(getString(R.string.lec_load_failed), empty = null)
                    render()
                }
            }
        }
    }

    private fun render() {
        val rows = lectures.map { l ->
            val line = getString(R.string.lec_row, l.title, durationWords(l.durationSeconds), sizeWords(l.sizeBytes))
            val detail = if (store.isDownloaded(l)) {
                getString(R.string.lec_downloaded_line)
            } else {
                val done = store.doneChunks(l)
                if (done > 0) getString(R.string.lec_resume_line, toArabicDigitsOf(done), toArabicDigitsOf(l.chunkCount))
                else sizeWords(l.sizeBytes)
            }
            val action = when {
                store.isDownloaded(l) -> getString(R.string.lec_play_short)
                store.doneChunks(l) > 0 -> getString(R.string.lec_resume_short)
                else -> getString(R.string.lec_download_short)
            }
            LectureItem(
                id = l.id,
                title = l.title,
                line = line,
                detail = detail,
                actionLabel = action,
                canDelete = com.maat.legal.lessons.Accounts.isTeacher(this, backend.currentUser()?.email)
            )
        }
        screen.value = Triple(screen.value.first, screen.value.second, rows)
        renderedLines.clear(); renderedActions.clear(); renderedOrder.clear()
        renderedLines["lec_status"] = screen.value.first
        screen.value.second?.let { renderedLines["lec_empty"] = it }
        rows.forEach { item ->
            renderedLines["lec_row_${item.id}"] = item.line
            renderedLines["lec_detail_${item.id}"] = item.detail
            renderedActions["lec_action_${item.id}"] = item.actionLabel
            if (item.canDelete) renderedActions["lec_delete_${item.id}"] = "حذف"
            renderedOrder.add(item.id)
        }
    }

    private fun download(l: Lecture) {
        say(getString(R.string.lec_downloading, l.title, toArabicDigitsOf(store.doneChunks(l)), toArabicDigitsOf(l.chunkCount)))
        store.download(
            backend, l,
            onProgress = { done, total ->
                runOnUiThread { if (!isFinishing && !isDestroyed) say(getString(R.string.lec_downloading, l.title, toArabicDigitsOf(done), toArabicDigitsOf(total))) }
            },
            done = { r ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (r.isSuccess) say(getString(R.string.lec_download_done, l.title))
                    else {
                        val code = r.exceptionOrNull()?.let { failureCode(it) }.orEmpty()
                        if (code == "RESOURCE_EXHAUSTED") say(getString(R.string.lec_quota))
                        else say(getString(R.string.lec_download_failed, toArabicDigitsOf(store.doneChunks(l)), toArabicDigitsOf(l.chunkCount)))
                    }
                    render()
                }
            }
        )
    }

    private fun openPlayer(l: Lecture) {
        startActivity(
            Intent(this, LecturePlayerActivity::class.java)
                .putExtra(LecturePlayerActivity.EXTRA_FILE, store.file(l).absolutePath)
                .putExtra(LecturePlayerActivity.EXTRA_TITLE, l.title)
                .putExtra(LecturePlayerActivity.EXTRA_DURATION, l.durationSeconds)
        )
    }
    private fun confirmDelete(l: Lecture) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.lec_delete_ask, l.title))
            .setPositiveButton(R.string.lec_delete_yes) { _, _ ->
                backend.deleteLecture(l.id) { r ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (r.isSuccess) {
                            store.delete(l)

com.maat.legal.lessons.RecordingPublishLog.clearByLectureId(applicationContext, l.id)
                            say(getString(R.string.lec_deleted))
                            load()
                        } else say(getString(R.string.lec_delete_failed))
                    }
                }
            }
            .setNegativeButton(R.string.lec_delete_no, null)
            .show()
    }

}
