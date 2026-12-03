package com.maat.legal.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.maat.legal.ui.BaseActivity
import com.maat.legal.R
import com.maat.legal.databinding.ActivityLessonBinding
import com.maat.legal.lessons.*
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.toArabicDigitsOf
import org.json.JSONObject

/**
 * One lesson. Opening it needs a signed-in account (the rest of the app does not).
 * Teaching sections, then a seeded exam whose answers lock on first tap and whose result
 * appears only after the last question, then the essay. Every part is its own focusable view.
 */
class LessonActivity : BaseActivity() {

    private lateinit var binding: ActivityLessonBinding
    private lateinit var lesson: Lesson
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("maat_lessons", Context.MODE_PRIVATE) }

    private var essayInput: EditText? = null
    private lateinit var modelBox: LinearLayout
    private lateinit var sendStatus: TextView
    private lateinit var feedbackBox: LinearLayout
    private var sending = false
    private var examSending = false

    private lateinit var user: SignedInUser
    private lateinit var exam: List<ExamQuestion>
    private lateinit var store: ExamStore
    private val optionButtons = HashMap<Int, List<Button>>()
    private var examStatus: TextView? = null
    private var syncStatus: TextView? = null

    private val backend get() = SubmissionService.backend

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLessonBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val id = intent.getStringExtra(EXTRA_LESSON_ID).orEmpty()
        val l = LessonRepository.lesson(this, id)
        if (l == null) {
            title = getString(R.string.tab_lessons)
            addText(getString(R.string.lesson_load_failed), TextStyle.BODY)
            return
        }
        lesson = l
        title = l.title
        render()
        fetchFeedback()
    }

    // ------------------------------------------------------------- building

    private enum class TextStyle { HEADING, SUB_HEADING, BODY, SECONDARY }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun addText(text: String, style: TextStyle, live: Boolean = false): TextView {
        val tv = TextView(this)
        val res = when (style) {
            TextStyle.HEADING, TextStyle.SUB_HEADING -> R.style.Maat_Heading
            TextStyle.BODY -> R.style.Maat_Body
            TextStyle.SECONDARY -> R.style.Maat_Secondary
        }
        tv.setTextAppearance(res)
        tv.text = text
        tv.isFocusable = true
        tv.minHeight = dp(56)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(0, dp(8), 0, dp(8))
        if (style == TextStyle.SUB_HEADING) tv.textSize = 19f
        if (style == TextStyle.HEADING || style == TextStyle.SUB_HEADING) AccessibilityHelper.markHeading(tv)
        if (live) tv.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        binding.content.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return tv
    }

    private fun addTo(parent: LinearLayout, text: String, style: TextStyle): TextView {
        val tv = addText(text, style)
        binding.content.removeView(tv)
        parent.addView(tv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return tv
    }

    private fun optionButton(label: String, description: String, onClick: () -> Unit): Button {
        val b = Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.text = label
        b.contentDescription = description
        b.minHeight = dp(56)
        b.isAllCaps = false
        b.textSize = 17f
        b.setOnClickListener { onClick() }
        binding.content.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        return b
    }

    private fun render() {
        saveDraft()
        binding.content.removeAllViews()
        optionButtons.clear()
        essayInput = null
        val u = backend.currentUser()
        if (u == null) { buildGate(); return }
        user = u
        store = ExamStore(this, u.uid, lesson.lessonId)
        exam = ExamBuilder.build(lesson.bank, u.uid, lesson.lessonId)
        buildLesson()
        showCachedFeedback()
    }

    private fun buildGate() {
        addText(getString(R.string.gate_heading), TextStyle.HEADING).tag = "gate_heading"
        addText(getString(R.string.gate_text), TextStyle.BODY).tag = "gate_text"
        optionButton(getString(R.string.account_sign_in), getString(R.string.account_sign_in)) { showAuthDialog() }.tag = "gate_button"
    }

    private fun buildLesson() {
        addText(lesson.title, TextStyle.HEADING).tag = "lesson_title"
        addText(getString(R.string.lesson_sections_heading), TextStyle.SUB_HEADING)
        for ((i, s) in lesson.sections.withIndex()) {
            addText("القسم ${toArabicDigitsOf(i + 1)}: ${s.heading}", TextStyle.SUB_HEADING).tag = "section_$i"
            for (p in s.paragraphs) addText(p, TextStyle.BODY)
        }
        addText(getString(R.string.lesson_exercises_heading), TextStyle.HEADING)
        if (store.finished) buildSummary() else buildExam()
        buildEssay()
    }

    // ------------------------------------------------------------- exam

    private val letters = listOf("أ", "ب", "ج", "د", "هـ")

    private fun buildExam() {
        val n = exam.size
        addText(getString(R.string.exam_heading), TextStyle.SUB_HEADING).tag = "exam_heading"
        addText(getString(R.string.exam_rules, toArabicDigitsOf(n)), TextStyle.BODY).tag = "exam_rules"
        val status = addText("", TextStyle.BODY, live = true)
        status.tag = "exam_status"
        examStatus = status
        val answers = store.answers()
        status.text = getString(R.string.exam_progress, toArabicDigitsOf(answers.size), toArabicDigitsOf(n))
        for ((qi, e) in exam.withIndex()) {
            val kind = getString(if (e.q.isTrueFalse) R.string.exam_kind_tf else R.string.exam_kind_mcq)
            addText("السؤال ${toArabicDigitsOf(qi + 1)} من ${toArabicDigitsOf(n)} ($kind): ${e.q.text}", TextStyle.BODY).tag = "exam_q_$qi"
            val buttons = ArrayList<Button>()
            for ((pos, orig) in e.order.withIndex()) {
                val text = e.q.options[orig]
                val label = if (e.q.isTrueFalse) text else "${letters.getOrElse(pos) { "" }}) $text"
                val desc = if (e.q.isTrueFalse) "الإجابة: $text" else "الخيار ${letters.getOrElse(pos) { "" }}: $text"
                val b = optionButton(label, desc) { choose(qi, orig) }
                b.tag = "exam_o_${qi}_$pos"
                buttons.add(b)
            }
            optionButtons[qi] = buttons
            answers[e.q.id]?.let { applyLock(qi, it) }
        }
        optionButton(getString(R.string.exam_finish), getString(R.string.exam_finish)) { finishExam() }.tag = "exam_finish"
    }

    private fun choose(qi: Int, orig: Int) {
        val e = exam[qi]
        if (!store.lock(e.q.id, orig)) {
            examStatus?.text = getString(R.string.exam_already_locked)
            return
        }
        applyLock(qi, orig)
        val n = exam.size
        val done = store.answers().size
        examStatus?.text = getString(R.string.exam_locked, toArabicDigitsOf(qi + 1)) + " " +
            if (done >= n) getString(R.string.exam_all_answered) else getString(R.string.exam_progress, toArabicDigitsOf(done), toArabicDigitsOf(n))
    }

    /** Marks the chosen option, makes every option of the question unavailable, and says why. Never reveals correctness. */
    private fun applyLock(qi: Int, chosenOriginal: Int) {
        val e = exam[qi]
        val buttons = optionButtons[qi] ?: return
        for ((pos, b) in buttons.withIndex()) {
            val orig = e.order[pos]
            val text = e.q.options[orig]
            val name = if (e.q.isTrueFalse) text else "الخيار ${letters.getOrElse(pos) { "" }}: $text"
            val chosen = orig == chosenOriginal
            b.isEnabled = false
            b.isSelected = chosen
            if (chosen) {
                b.text = getString(R.string.exam_chosen_mark, if (e.q.isTrueFalse) text else "${letters.getOrElse(pos) { "" }}) $text")
                b.contentDescription = getString(R.string.exam_chosen_desc, name)
                b.setBackgroundResource(R.drawable.bg_selected)
            } else {
                b.contentDescription = getString(R.string.exam_unavailable_desc, name)
            }
        }
    }

    private fun finishExam() {
        val answers = store.answers()
        if (answers.size < exam.size) {
            examStatus?.text = getString(R.string.exam_not_done, toArabicDigitsOf(exam.size - answers.size))
            return
        }
        store.finished = true
        store.synced = false
        render()
        binding.content.findViewWithTag<View>("summary_heading")?.let { AccessibilityHelper.focusFor(it) }
        syncExam()
    }

    private fun records(): List<AnswerRecord> {
        val a = store.answers()
        return exam.mapNotNull { e -> a[e.q.id]?.let { ExamBuilder.record(e, it) } }
    }

    private fun buildSummary() {
        val recs = records()
        val score = recs.count { it.correct }
        addText(getString(R.string.summary_heading), TextStyle.SUB_HEADING).tag = "summary_heading"
        addText(getString(R.string.summary_score, toArabicDigitsOf(score), toArabicDigitsOf(recs.size)), TextStyle.HEADING).tag = "summary_score"
        for ((i, r) in recs.withIndex()) {
            val verdict = getString(if (r.correct) R.string.summary_right else R.string.summary_wrong)
            addText("السؤال ${toArabicDigitsOf(i + 1)}: $verdict", TextStyle.SUB_HEADING).tag = "sum_h_$i"
            addText(r.question, TextStyle.BODY).tag = "sum_q_$i"
            addText(getString(R.string.summary_yours, r.chosen), TextStyle.BODY).tag = "sum_a_$i"
            addText(getString(R.string.summary_correct, r.correctAnswer), TextStyle.BODY).tag = "sum_c_$i"
            val expl = exam.first { it.q.id == r.questionId }.q.explanation
            addText(getString(R.string.summary_explanation, expl), TextStyle.BODY).tag = "sum_e_$i"
        }
        val sync = addText("", TextStyle.BODY, live = true)
        sync.tag = "exam_sync"
        syncStatus = sync
        sync.text = if (store.synced) getString(R.string.exam_sync_done) else getString(R.string.exam_sync_pending)
        optionButton(getString(R.string.exam_resend), getString(R.string.exam_resend)) { syncExam() }.tag = "exam_resend"
    }

    private fun syncExam() {
        if (store.synced || examSending) return
        val sync = syncStatus ?: return
        if (!SubmissionService.isOnline(this)) { sync.text = getString(R.string.exam_sync_offline); return }
        examSending = true
        sync.text = getString(R.string.send_sending)
        val fields = SubmissionPayload.exam(user.uid, lesson.lessonId, user.email, records())
        backend.upsert(user, lesson.lessonId, fields) { r ->
            main.post {
                examSending = false
                if (isFinishing || isDestroyed) return@post
                r.fold({ store.synced = true; sync.text = getString(R.string.exam_sync_done) }, { sync.text = getString(R.string.exam_sync_failed) + " (" + failureCode(it) + ")" })
            }
        }
    }

    // ------------------------------------------------------------- essay and account

    private fun buildEssay() {
        val e = lesson.essay
        addText(getString(R.string.lesson_essay_heading), TextStyle.SUB_HEADING)
        addText(e.prompt, TextStyle.BODY).tag = "essay_prompt"

        val input = EditText(this).apply {
            tag = "essay_input"
            hint = getString(R.string.essay_hint)
            contentDescription = getString(R.string.essay_label)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 6
            gravity = Gravity.TOP or Gravity.START
            textSize = 18f
            minHeight = dp(56)
            setText(prefs.getString("essay_" + lesson.lessonId, ""))
        }
        essayInput = input
        binding.content.addView(input, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        modelBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; tag = "model_box" }
        optionButton(getString(R.string.essay_show_model), getString(R.string.essay_show_model)) { onShowModel() }.tag = "essay_show_model"
        binding.content.addView(modelBox, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        optionButton(getString(R.string.essay_send), getString(R.string.essay_send)) { onSend() }.tag = "essay_send"
        sendStatus = addText("", TextStyle.BODY, live = true)
        sendStatus.visibility = View.GONE
        sendStatus.tag = "send_status"

        feedbackBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; tag = "feedback_box" }
        binding.content.addView(feedbackBox, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        addText(getString(R.string.account_heading), TextStyle.SUB_HEADING)
        addText(getString(R.string.account_signed_in, user.email), TextStyle.BODY).tag = "account_status"
        optionButton(getString(R.string.account_sign_out), getString(R.string.account_sign_out)) {
            backend.signOut()
            render()
        }.tag = "account_button"
    }

    private fun onShowModel() {
        val input = essayInput ?: return
        if (input.text.toString().isBlank()) { say(getString(R.string.essay_need_text)); return }
        saveDraft()
        if (modelBox.childCount == 0) {
            val e = lesson.essay
            addTo(modelBox, getString(R.string.essay_model_heading), TextStyle.SUB_HEADING)
            addTo(modelBox, e.modelAnswer, TextStyle.BODY).tag = "model_answer"
            addTo(modelBox, getString(R.string.essay_rubric_heading), TextStyle.SUB_HEADING)
            for ((i, r) in e.rubric.withIndex()) addTo(modelBox, "${toArabicDigitsOf(i + 1)}. $r", TextStyle.BODY).tag = "rubric_$i"
        }
        modelBox.visibility = View.VISIBLE
        (modelBox.getChildAt(0) as? TextView)?.let { AccessibilityHelper.focusFor(it) }
    }

    private fun say(text: String) {
        sendStatus.visibility = View.VISIBLE
        sendStatus.text = text
    }

    private fun showAuthDialog() {
        val pad = dp(20)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, dp(8), pad, 0) }
        val email = EditText(this).apply {
            tag = "auth_email"; hint = getString(R.string.auth_email); contentDescription = getString(R.string.auth_email)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        val pass = EditText(this).apply {
            tag = "auth_password"; hint = getString(R.string.auth_password); contentDescription = getString(R.string.auth_password)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            minHeight = dp(56); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START
        }
        val msg = TextView(this).apply { tag = "auth_message"; setTextAppearance(R.style.Maat_Body); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; isFocusable = true }
        col.addView(email); col.addView(pass); col.addView(msg)
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.auth_title)
            .setView(col)
            .setPositiveButton(R.string.auth_login, null)
            .setNeutralButton(R.string.auth_register, null)
            .setNegativeButton(R.string.auth_cancel, null)
            .create()
        dlg.show()
        fun go(register: Boolean) {
            val e = email.text.toString().trim(); val p = pass.text.toString()
            if (e.isEmpty() || p.isEmpty()) { msg.text = getString(R.string.auth_need_fields); return }
            if (!SubmissionService.isOnline(this)) { msg.text = getString(R.string.auth_need_network); return }
            val cb: (Result<SignedInUser>) -> Unit = { r ->
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    r.fold({
                        dlg.dismiss(); render(); fetchFeedback()
                    }, { msg.text = authMessage(it) })
                }
            }
            if (register) backend.signUp(e, p, cb) else backend.signIn(e, p, cb)
        }
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { go(false) }
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { go(true) }
    }

    private fun authMessage(t: Throwable): String {
        val n = t.javaClass.simpleName
        val res = when {
            n.contains("Network") -> R.string.auth_need_network
            n.contains("WeakPassword") -> R.string.auth_weak_password
            n.contains("UserCollision") -> R.string.auth_email_taken
            n.contains("InvalidCredentials") || n.contains("InvalidUser") -> R.string.auth_bad_credentials
            t.message?.contains("badly formatted") == true -> R.string.auth_bad_email
            else -> R.string.auth_failed
        }
        return if (res == R.string.auth_failed) getString(res) + " (" + failureCode(t) + ")" else getString(res)
    }

    // ------------------------------------------------------------- sending the essay

    private fun saveDraft() {
        val input = essayInput ?: return
        if (::lesson.isInitialized) prefs.edit().putString("essay_" + lesson.lessonId, input.text.toString()).apply()
    }

    private fun onSend() {
        val text = essayInput?.text?.toString().orEmpty()
        if (text.isBlank()) { say(getString(R.string.send_need_text)); return }
        saveDraft()
        if (!SubmissionService.isOnline(this)) { say(getString(R.string.send_need_network)); return }
        if (sending) return
        sending = true
        say(getString(R.string.send_sending))
        var finished = false
        val pending = Runnable { if (!finished) say(getString(R.string.send_pending)) }
        main.postDelayed(pending, PENDING_MS)
        backend.upsert(user, lesson.lessonId, SubmissionPayload.essay(user.uid, lesson.lessonId, user.email, text)) { r ->
            main.post {
                finished = true; sending = false
                main.removeCallbacks(pending)
                if (isFinishing || isDestroyed) return@post
                r.fold({ say(getString(R.string.send_done)); fetchFeedback() }, { say(getString(R.string.send_failed) + " (" + failureCode(it) + ")") })
            }
        }
    }

    // ------------------------------------------------------------- teacher feedback

    private fun cacheKey(uid: String) = "fb_${uid}_${lesson.lessonId}"

    private fun showCachedFeedback() {
        val raw = prefs.getString(cacheKey(user.uid), null) ?: return
        try {
            val o = JSONObject(raw)
            renderFeedback(o.optString("essay", ""), if (o.isNull("feedback")) null else o.getString("feedback"))
        } catch (e: Exception) { }
    }

    private fun fetchFeedback() {
        val u = backend.currentUser() ?: return
        if (!SubmissionService.isOnline(this)) return
        backend.fetch(u, lesson.lessonId) { r ->
            main.post {
                if (isFinishing || isDestroyed || backend.currentUser()?.uid != u.uid) return@post
                r.onSuccess { s ->
                    if (s != null && (!s.essay.isNullOrBlank() || s.feedback != null)) {
                        prefs.edit().putString(cacheKey(u.uid), JSONObject().put("essay", s.essay ?: "").put("feedback", s.feedback ?: JSONObject.NULL).toString()).apply()
                        renderFeedback(s.essay.orEmpty(), s.feedback)
                    }
                }
            }
        }
    }

    private fun renderFeedback(essay: String, feedback: String?) {
        if (!::feedbackBox.isInitialized || binding.content.findViewWithTag<View>("feedback_box") == null) return
        feedbackBox.removeAllViews()
        addTo(feedbackBox, getString(R.string.feedback_heading), TextStyle.SUB_HEADING)
        if (essay.isNotBlank()) addTo(feedbackBox, getString(R.string.feedback_your_answer, essay), TextStyle.BODY).tag = "feedback_essay"
        addTo(feedbackBox, if (feedback != null) getString(R.string.feedback_teacher, feedback) else getString(R.string.feedback_none_yet), TextStyle.BODY).tag = "feedback_note"
        feedbackBox.visibility = View.VISIBLE
    }

    override fun onPause() {
        saveDraft()
        super.onPause()
    }

    companion object {
        const val EXTRA_LESSON_ID = "lesson_id"
        var PENDING_MS = 20000L
    }
}
