package com.maat.legal.ui

import android.content.Context
import android.content.Intent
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
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.maat.legal.ui.BaseActivity
import com.maat.legal.R
import com.maat.legal.databinding.ActivityLessonBinding
import com.maat.legal.lessons.*
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.dp
import com.maat.legal.util.toArabicDigits
import org.json.JSONObject

/**
 * One lesson. Opening it needs a signed-in account (the rest of the app does not).
 * Teaching sections, then a seeded exam whose answers can be changed until the exam is finished and
 * whose result appears only after the last question, then the essay. Every part is its own focusable view.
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
    private val examMode by lazy { intent.getBooleanExtra(EXTRA_EXAM, false) }

    private lateinit var user: SignedInUser
    private lateinit var exam: List<ExamQuestion>
    private lateinit var store: ExamStore
    private val optionButtons = HashMap<Int, List<ChoiceCard>>()
    /**
     * مؤشر تقدّم التمارين: شرطة قصيرة لكل سؤال. / The exam's progress: one short dash per question.
     */
    private var examDashes: LinearLayout? = null
    private val examDashViews = ArrayList<View>()
    private var examStatus: TextView? = null
    private var syncStatus: TextView? = null
    /** The "still sending" message, so it can be dropped if the screen closes first. */
    private var pendingSend: Runnable? = null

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
        title = if (intent.getBooleanExtra(EXTRA_EXAM, false)) getString(R.string.lesson_exercises_heading) else l.title
        val signedIn = backend.currentUser()
        if (signedIn != null && com.maat.legal.lessons.Accounts.isSuspended(this, signedIn.uid)) {
            addText(getString(R.string.account_suspended_msg), TextStyle.BODY, live =true).tag = "account_suspended"
            optionButton(getString(R.string.teacher_back_to_lessons), getString(R.string.teacher_back_to_lessons)) { finish() }.tag = "suspended_back"
            return
        }
        if (signedIn != null) {
            val blocked = com.maat.legal.lessons.LessonGate.blocker(this, signedIn.uid, l.lessonId)
            if (blocked != null) {
                addText(getString(R.string.lesson_locked), TextStyle.BODY, live = true).tag ="lesson_locked"
                addText(
                    if (blocked.achieved < 0) getString(R.string.lesson_locked_no_exam, blocked.previous.label, blocked.previous.title, blocked.needed.toArabicDigits())
                    else getString(R.string.lesson_locked_low, blocked.previous.label, blocked.previous.title, blocked.needed.toArabicDigits(), blocked.achieved.toArabicDigits()),
                    TextStyle.BODY
                ).tag = "lesson_locked_detail"
                optionButton(getString(R.string.teacher_back_to_lessons), getString(R.string.teacher_back_to_lessons)) { finish() }.tag = "lesson_locked_back"
                return
            }
        }
        render()
        fetchFeedback()
    }

    // ------------------------------------------------------------- building

    private enum class TextStyle { HEADING, SUB_HEADING, BODY, SECONDARY }

    private fun makeText(text: String, style: TextStyle, live: Boolean = false): TextView {
        // Every kind of text has its own tile: a big title with a line under it, a gold sub-title,
        // a boxed paragraph, or a quiet secondary line.
        val tv = when (style) {
            TextStyle.HEADING -> Tiles.heading(this, text, 26f)
            TextStyle.SUB_HEADING -> Tiles.heading(this, text, 21f).also { it.setTextColor(Tiles.color(this, R.attr.maatAccent2)) }
            TextStyle.BODY -> Tiles.tile(this, text, Tiles.Tone.PLAIN, 18f)
            TextStyle.SECONDARY -> TextView(this).also {
                it.setTextAppearance(R.style.Maat_Secondary); it.text = text; it.isFocusable =true
                it.minHeight = dp(56); it.gravity = Gravity.CENTER_VERTICAL; it.setPadding(0, dp(8), 0, dp(8))
            }
        }
        if (live) tv.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        return tv
    }

    /** بيضيف النص للصفحة بمسافته. / Adds the text to the page with its own spacing. */
    private fun addText(text: String, style: TextStyle, live: Boolean = false): TextView {
        val tv = makeText(text, style, live)
        binding.content.addView(tv, Tiles.lp(this, if (style == TextStyle.HEADING || style ==TextStyle.SUB_HEADING) 16 else 8))
        return tv
    }

    private fun addTo(parent: LinearLayout, text: String, style: TextStyle): TextView {
        val tv = addText(text, style)
        binding.content.removeView(tv)
        if (style == TextStyle.BODY) tv.background =androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_tile_gold)
        parent.addView(tv, Tiles.lp(this, 8))
        return tv
    }

    /** عنوان قسم جوه بطاقة الدرس: ذهبي، وبيرتفع عند قارئ الشاشة كعنوان. / A gold section title inside the lesson card. */
    private fun sectionTitle(t: String): TextView {
        val tv = TextView(this)
        tv.setTextAppearance(R.style.Maat_Title)
        tv.textSize = 19f
        tv.setTypeface(tv.typeface, Typeface.BOLD)
        tv.setTextColor(Tiles.color(this, R.attr.maatHeading))
        tv.text = t
        tv.isFocusable = true
        tv.minHeight = dp(48)
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(dp(2), dp(10), dp(2), dp(6))
        AccessibilityHelper.markHeading(tv)
        return tv
    }

    /** فقرة من نص الدرس: من غير صندوق، وبتباعد سطور مريح للقراءة. / A lesson paragraph: no box, generous line height. */
    private fun paragraph(t: String): TextView {
        val tv = TextView(this)
        tv.setTextAppearance(R.style.Maat_Body)
        tv.textSize = 18f
        tv.setTextColor(Tiles.color(this, R.attr.maatText))
        tv.text = t
        tv.isFocusable = true
        tv.setLineSpacing(dp(6).toFloat(), 1f)
        tv.setPadding(dp(2), dp(6), dp(2), dp(6))
        return tv
    }

    private fun optionButton(label: String, description: String, onClick: () -> Unit): Button {
        val b = Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.text = label
        b.contentDescription = description
        b.minHeight = dp(56)
        b.isAllCaps = false
        b.textSize = 18f
        b.setBackgroundResource(R.drawable.bg_tile_ripple)
        b.setTextColor(Tiles.color(this, R.attr.maatText))
        b.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        b.setPadding(dp(18), dp(14), dp(18), dp(14))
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
        // الحظر وقفل المنهج بيتفحصوا هنا كمان، مش في onCreate بس، عشان أي دخول من الشاشة نفسها يعدي عليهم.
        // Suspension and the lesson gate are checked here too, not only in onCreate, so any sign-in
        // from this screen goes through them.
        if (com.maat.legal.lessons.Accounts.isSuspended(this, u.uid)) {
            addText(getString(R.string.account_suspended_msg), TextStyle.BODY, live =true).tag = "account_suspended"
            optionButton(getString(R.string.teacher_back_to_lessons), getString(R.string.teacher_back_to_lessons)) { finish() }.tag = "suspended_back"
            return
        }
        // الاختبارات للطلاب بس: حساب المدرّس بيدخل الدروس يقراها، والامتحان مابيتفتحش له خالص.
        // Exams are for students only: a teacher's account comes in to read the lessons, and the exam
        // never opens for it.
        if (examMode && com.maat.legal.lessons.Accounts.isTeacher(this, u.email)) {
            addText(getString(R.string.exam_teacher_only), TextStyle.BODY, live = true).tag = "exam_teacher_only"
            optionButton(
                getString(R.string.teacher_back_to_lessons),
                getString(R.string.teacher_back_to_lessons)
            ) { finish() }.tag = "exam_teacher_back"
            return
        }
        // الامتحان بيتفتح بكود الطالب: اللي مش موثّق بيقرا دروسه عادي، لكن الامتحان بيقوله محتاج
        // الكود الأول. الحساب اللي مالوش حقل بيتقري موثّق، فمفيش حساب قديم بيتقفل عليه.
        // An exam opens with the student code: an account that is not verified still reads its
        // lessons, but the exam says the code comes first. An account without the field reads as
        // verified, so no old account is locked out.
        if (examMode
            && !com.maat.legal.lessons.StudentProfile.isGraduate(this, u.uid, u.email)
            && !com.maat.legal.lessons.Accounts.verified(this, u.uid)) {
            addText(getString(R.string.exam_needs_code), TextStyle.BODY, live = true).tag = "exam_needs_code"
            optionButton(
                getString(R.string.exam_needs_code_button),
                getString(R.string.exam_needs_code_button)
            ) {
                startActivity(
                    android.content.Intent(this, com.maat.legal.ui.AccessCodeActivity::class.java)
                )
            }.tag = "exam_needs_code_open"
            return
        }
        com.maat.legal.lessons.LessonGate.blocker(this, u.uid, lesson.lessonId)?.let { blocked ->
            addText(getString(R.string.lesson_locked), TextStyle.BODY, live = true).tag ="lesson_locked"
            addText(
                if (blocked.achieved < 0) getString(R.string.lesson_locked_no_exam, blocked.previous.label, blocked.previous.title, blocked.needed.toArabicDigits())
                else getString(R.string.lesson_locked_low, blocked.previous.label, blocked.previous.title, blocked.needed.toArabicDigits(), blocked.achieved.toArabicDigits()),
                TextStyle.BODY
            ).tag = "lesson_locked_detail"
            optionButton(getString(R.string.teacher_back_to_lessons), getString(R.string.teacher_back_to_lessons)) { finish() }.tag = "lesson_locked_back"
            return
        }
        // الخريج مالوش دروس ولا تسليمات: ملفه بيبان فيه إنه خريج بس، فالشاشة بتقول كده وبتقف.
        // A graduate has no lessons and no submissions: the file reads as a graduate only, so the
        // screen says so and stops here.
        if (com.maat.legal.lessons.StudentProfile.isGraduate(this, u.uid, u.email)) {
            addText(getString(R.string.lesson_graduate_none), TextStyle.BODY, live = true).tag = "lesson_graduate_none"
            optionButton(getString(R.string.teacher_back_to_lessons), getString(R.string.teacher_back_to_lessons)) { finish() }.tag = "graduate_back"
            return
        }
        user = u
        store = ExamStore(this, u.uid, lesson.lessonId)
        exam = ExamBuilder.build(lesson.bank, u.uid, lesson.lessonId)
        buildLesson()
        showCachedFeedback()
    }

    private fun buildGate() {
        addText(getString(R.string.gate_heading), TextStyle.HEADING).tag = "gate_heading"
        addText(getString(R.string.gate_text), TextStyle.BODY).tag = "gate_text"
        // شاشة الدخول المشتركة، نفس اللي بيفتحها التطبيق كله — مفيش نافذة دخول خاصة بشاشة الدرس.
        // The shared sign-in screen, the one the whole app opens — no sign-in window of its own here.
        optionButton(getString(R.string.account_sign_in), getString(R.string.account_sign_in)) {
            AuthPrompt.require(this) { render(); fetchFeedback() }
        }.tag = "gate_button"
    }

    private fun buildLesson() {
        if (examMode) {
            // التمارين بتتفتح على السؤال: مسافة أقل فوق، وعنوان الدرس أصغر درجة.
            // The exercises open on the question itself: less space above and a slightly smaller
            // lesson title, so the question is on the first screen.
            binding.content.setPadding(dp(20), dp(2), dp(20), dp(20))
            val examTitle = Tiles.heading(this, lesson.title, 20f, "lesson_title")
            examTitle.setPadding(dp(4), dp(2), dp(4), dp(4))
            binding.content.addView(examTitle, Tiles.lp(this, 2))
            // The exercises are a screen of their own: the exam, then the essay.
            // «التمارين» مكتوبة في الشريط فوق، فمش بتتكرر هنا تاني.
            // The bar above already says "exercises", so the page does not repeat it.
            if (store.finished) buildSummary() else buildExam()
            buildEssay()
            return
        }
        // اسم الدرس بيتقال مرة واحدة، في الشريط فوق، مش تاني في أول الصفحة.
        // The lesson name is said once, in the bar above, not again at the top of the page.
        findViewById<TextView?>(R.id.topTitle)?.tag = "lesson_title"
        // كل جملة في نص الدرس في بلاطة لوحدها، والقسم بعنوانه الذهبي فوق جملاته — قرار الدكتور
        // في ٢٩، وهو اللي في ملف التصميم كمان: القارئ يقف على جملة واحدة في المرة.
        // Every sentence of the lesson text is its own tile, with the section's gold title above its
        // sentences: the doctor's decision for v29, which the design file also carries, so a reader
        // stops on one sentence at a time.
        val text = LinearLayout(this)
        text.orientation = LinearLayout.VERTICAL
        text.addView(sectionTitle(getString(R.string.lesson_sections_heading)), Tiles.lp(this, 6))
        // جمل «احفظ الفكرة» بتتجمّع في بطاقة الخلاصة تحت، عشان القارئ يقفز لها من غير ما يدور في النص.
        // The "remember this" sentences are gathered into the summary card below, so a reader can
        // jump to them instead of hunting through the text.
        val summary = ArrayList<String>()
        for ((i, sec) in lesson.sections.withIndex()) {
            val head = sectionTitle("القسم ${(i + 1).toArabicDigits()}: ${sec.heading}")
            head.tag = "section_$i"
            text.addView(head, Tiles.lp(this, 14))
            for ((j, p) in sec.paragraphs.withIndex()) {
                if (p.startsWith("احفظ")) { summary.add(p); continue }
                // بلاطة لكل جملة، وبصمة باسم القسم ورقم الجملة عشان الاختبارات تقراها.
                // One tile per sentence, tagged with the section and sentence number so tests read them.
                val tile = Tiles.tile(this, p, Tiles.Tone.PLAIN, 17f, tag = "sentence_${i}_$j")
                tile.textSize = 17f
                text.addView(tile, Tiles.lp(this, 8))
            }
        }
        binding.content.addView(text, Tiles.lp(this, 12))
        // الملخص: جمل «احفظ» اللي في الدرس، وفوقهم ملخص الطالب اللي بيكتبه بنفسه، وزرار تعديل.
        // The summary: the lesson's own "remember this" sentences, with the student's own summary
        // above them and a button to edit it.
        // الصندوق بيتضاف على طول والملخص المحفوظ بيتقرا بره الخيط الرئيسي وبيتحط في مكانه لما يوصل:
        // استنّى القراءة قبل ما الصندوق يتضاف كان بيخلي الزرار يتأخر أو ما يظهرش خالص.
        // The box is added straight away and the saved summary is read off the main thread and placed
        // in it when it arrives: waiting for the read before adding the box delayed the button or left
        // it off the screen entirely.
        addSummaryBox(summary)
        // The exercise sits at the very bottom, in a strong tile; pressing it opens the exam on its own screen.
        // المدرّس مابيشوفش زرار التمارين: بيقرا الدرس، والاختبارات للطلاب، والسطر بيقول كده.
        // A teacher gets no exercises tile: the lesson is for reading, the exams are for students, and
        // the line says so.
        if (com.maat.legal.lessons.Accounts.isTeacher(this, user.email)) {
            addText(getString(R.string.exam_teacher_only), TextStyle.BODY, live = true).tag = "exam_teacher_only"
        } else {
            val ex = Tiles.tile(this, getString(R.string.lesson_exercises_open), Tiles.Tone.STRONG, 22f, bold = true, tag = "open_exercises")
            ex.isClickable = true
            ex.setOnClickListener {
                startActivity(Intent(this, LessonActivity::class.java)
                    .putExtra(EXTRA_LESSON_ID, lesson.lessonId).putExtra(EXTRA_EXAM, true))
            }
            binding.content.addView(ex, Tiles.lp(this, 28))
        }
    }

    // ------------------------------------------------------------- exam

    private val letters = listOf("أ", "ب", "ج", "د", "هـ")

    /** صندوق الملخص: جمل الدرس المحفوظة، وفوقهم ملخص الطالب، وزرار تعديل بيحفظ بره الخيط الرئيسي. */
    private fun addSummaryBox(summary: List<String>) {
        // الملخص المحفوظ بيتحط هنا لما القراءة ترجع، ومربع التعديل بيقرا القيمة دي وقت الضغط.
        // The saved summary lands here when the read returns, and the edit box reads this value when
        // it is pressed.
        var savedSummary = ""
        // اتحفظ ملخص جديد قبل ما القراءة ترجع؟ ساعتها القراءة ما بتغطّيش على اللي الطالب كتبه.
        // Has a new summary been saved before the read returned? Then the read must not overwrite what
        // the student wrote.
        var savedByUser = false
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_tile)
        box.setPadding(dp(16), dp(6), dp(16), dp(16))
        box.addView(sectionTitle(getString(R.string.lesson_summary_heading)), Tiles.lp(this, 6))
        // الصندوق والزرار بيظهروا دايمًا، حتى لو الطالب ما كتبش ملخص قبل كده، عشان يقدر يكتبه.
        // The box and the button always show, even with no summary written yet, so the student can
        // write one.
        val mine = paragraph(savedSummary)
        mine.tag = "summary_mine"
        // وهو فاضي ما بيتوقفش عليه قارئ الشاشة: العنصر الفاضي مش حاجة تتقري، ولما الملخص يوصل
        // بيتوقف عليه.
        // While it is empty the screen reader does not stop on it: an empty element is nothing to read,
        // and it becomes focusable once the summary arrives.
        mine.isFocusable = false
        box.addView(mine, Tiles.lp(this, 8))
        for ((i, p) in summary.withIndex()) {
            val tv = paragraph(p)
            tv.tag = "summary_$i"
            box.addView(tv, Tiles.lp(this, 8))
        }
        // تعديل الملخص: نافذة فيها مربع كتابة، والحفظ بيخزنه للدرس ده على الجهاز.
        // Edit the summary: a window with a text box; saving stores it for this lesson on the device.
        val edit = Tiles.tile(this, getString(R.string.lesson_summary_edit), Tiles.Tone.SOFT, 18f, gold = true, bold = true, tag = "edit_summary")
        edit.isClickable = true
        edit.setOnClickListener {
            // ورقة تنزلق من تحت، بنفس نمط ورقة السوابق: زوايا عليا مستديرة، مقبض، زر إغلاق،
            // وتعتيم ٤٥٪. مش صفحة كاملة.
            // A sheet rising from the bottom, in the same style as the case sheet: rounded top
            // corners, a handle, a close button, and a 45% dim. Not a full page.
            val dialog = BottomSheetDialog(this)
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(this@LessonActivity, R.drawable.bg_sheet)
            }
            val handle = View(this).apply {
                background = ContextCompat.getDrawable(this@LessonActivity, R.drawable.bg_nav_line)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            root.addView(handle, LinearLayout.LayoutParams(dp(44), dp(4)).also {
                it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(10)
            })
            // زر الإغلاق على يمين الشاشة، ووصفه مقروء بصوت.
            // The close button on the physical right, with a spoken description.
            val top = FrameLayout(this)
            val close = ImageButton(this).apply {
                id = R.id.sheetClose
                setImageResource(R.drawable.ic_close)
                imageTintList = android.content.res.ColorStateList.valueOf(Tiles.color(this@LessonActivity, R.attr.maatAccent2))
                background = ContextCompat.getDrawable(this@LessonActivity, R.drawable.bg_person_circle)
                contentDescription = getString(R.string.sheet_close_desc)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener { dialog.dismiss() }
            }
            top.addView(close, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.RIGHT or Gravity.CENTER_VERTICAL))
            root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).also {
                it.setMargins(dp(12), dp(4), dp(12), 0)
            })
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), 0, dp(20), dp(24))
            }
            body.addView(Tiles.heading(this, getString(R.string.lesson_summary_heading), 20f, "summary_sheet_heading"), Tiles.lp(this, 0))
            val input = EditText(this).apply {
                setText(savedSummary.ifEmpty { summary.joinToString("\n") })
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                minLines = 4
                hint = getString(R.string.lesson_summary_hint)
                contentDescription = getString(R.string.lesson_summary_edit)
                tag = "summary_editor"
            }
            body.addView(input, Tiles.lp(this, 12))
            val save = Tiles.tile(this, getString(R.string.note_save), Tiles.Tone.SOFT, 18f, gold = true, bold = true, tag = "summary_save")
            save.isClickable = true
            save.isFocusable = true
            save.setOnClickListener {
                val text = input.text.toString()
                dialog.dismiss()
                // الحفظ بره الخيط الرئيسي، والرسالة والتحديث بعد ما يرجع.
                // The save runs off the main thread; the toast and the update follow when it returns.
                com.maat.legal.util.AppExecutors.diskIO.execute {
                    runCatching {
                        com.maat.legal.data.Db.user(this).setLessonSummary(lesson.lessonId, text)
                    }
                    com.maat.legal.util.AppExecutors.main {
                        if (isFinishing || isDestroyed) return@main
                        savedByUser = true
                        savedSummary = text.trim()
                        mine.text = text.trim()
                        mine.isFocusable = text.trim().isNotEmpty()
                        Toast.makeText(this, R.string.lesson_summary_saved, Toast.LENGTH_SHORT).show()
                        AccessibilityHelper.announce(this, getString(R.string.lesson_summary_saved))
                    }
                }
            }
            body.addView(save, Tiles.lp(this, 16))
            val scroll = NestedScrollView(this)
            scroll.addView(body)
            root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            dialog.setContentView(root)
            dialog.setOnShowListener {
                val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                sheet?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                AccessibilityHelper.focusFor(input)
            }
            dialog.show()
            // تعتيم الخلفية ٤٥٪ زي قائمة سميرة (بند الورقة)، وبيتظبط بعد العرض على طول: onShow بيتنفذ
            // في الطابور، فالتعتيم الافتراضي للورقة (٦٠٪) كان بيفضل ظاهر لحد ما الطابور يتحرك.
            // The backdrop dim at 45%, as Samira's list says for the sheet, applied right after showing:
            // onShow runs through the queue, so the sheet's default dim (60%) stayed on screen until the
            // queue moved.
            dialog.window?.setDimAmount(0.45f)
        }
        box.addView(edit, Tiles.lp(this, 12))
        binding.content.addView(box, Tiles.lp(this, 16))
        // القراءة بره الخيط الرئيسي، والملخص بيتحط في الصندوق اللي على الشاشة.
        // The read runs off the main thread, and the summary is placed in the box already on screen.
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val saved = runCatching {
                com.maat.legal.data.Db.user(this).getLessonSummary(lesson.lessonId)
            }.getOrDefault("")
            com.maat.legal.util.AppExecutors.main {
                if (isFinishing || isDestroyed) return@main
                if (savedByUser) return@main
                savedSummary = saved
                mine.text = saved
                mine.isFocusable = saved.isNotEmpty()
            }
        }
    }

    private fun buildExam() {
        val n = exam.size
        // شرح الاختبار مرة واحدة فوق، وبعده كارت واحد فيه العداد والشرطات والأسئلة.
        // The exam's explanation once at the top, then one card holding the counter, the dashes and
        // the questions.
        addText(getString(R.string.exam_rules, n.toArabicDigits()), TextStyle.SECONDARY).tag = "exam_rules"
        // شرطة قصيرة لكل سؤال بدل شريط متصل: العرض للشرطة 17.2 والفجوة بينها 5، فالمجموع 216.5
        // على الحاوية الصح — نفس امتداد الشريط اللي كان جنب سطر العداد. الأوزان بالنسبة دي بالظبط،
        // فالامتداد بيتوزع على أي عدد أسئلة.
        // One short dash per question instead of a continuous bar: the dash is 17.2 wide with a 5 gap,
        // so the total is 216.5 on the right container — the span the bar beside the counter used to
        // take. The weights carry that ratio exactly, so any number of questions spreads over it.
        val dashes = LinearLayout(this)
        dashes.orientation = LinearLayout.HORIZONTAL
        dashes.tag = "exam_dashes"
        // المؤشر مقروء بالـTalkBack: «السؤال ٣ من ١٠»، فالتقدم مش معتمد على اللون لوحده.
        // The indicator is readable by TalkBack: "question 3 of 10", so progress never rests on colour alone.
        dashes.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        dashes.isFocusable = true
        val thick = Math.round(1.6f * resources.displayMetrics.density).coerceAtLeast(1)
        examDashViews.clear()
        for (i in 0 until n) {
            if (i > 0) {
                val gap = View(this)
                gap.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                dashes.addView(gap, LinearLayout.LayoutParams(0, 1, DASH_GAP_WEIGHT))
            }
            val dash = View(this)
            dash.setBackgroundColor(dashEmptyColor)
            dash.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            dashes.addView(dash, LinearLayout.LayoutParams(0, thick, DASH_WEIGHT))
            examDashViews.add(dash)
        }
        examDashes = dashes
        // كارت واحد شايل العداد والشرطات والأسئلة، زي الصورة المعتمدة: صندوق بحدود مدوّرة.
        // One card holds the counter, the dashes and the questions, as the approved image shows: a
        // box with rounded edges.
        val examCard = LinearLayout(this)
        examCard.orientation = LinearLayout.VERTICAL
        examCard.tag = "exam_card"
        examCard.background = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_card)
        examCard.setPadding(dp(14), dp(14), dp(14), dp(14))
        // العداد والشرطات في سطر واحد: العداد أول عنصر (اليمين في العربي) والشرطات على شماله،
        // والتعبية من اليمين للشمال، فأول شرطة على اليمين.
        // The counter and the dashes on one line: the counter is the first child (the right in Arabic)
        // and the dashes sit to its left, filling right to left, so the first dash is the rightmost.
        val progressRow = LinearLayout(this)
        progressRow.orientation = LinearLayout.HORIZONTAL
        progressRow.gravity = Gravity.CENTER_VERTICAL
        progressRow.tag = "exam_progress_row"
        val status = makeText("", TextStyle.SECONDARY, live = true)
        status.minHeight = 0
        status.setPadding(0, 0, 0, 0)
        status.tag = "exam_status"
        examStatus = status
        progressRow.addView(
            status,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .also { it.marginEnd = dp(12) }
        )
        progressRow.addView(dashes, LinearLayout.LayoutParams(0, thick, 1f))
        examCard.addView(
            progressRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .also { it.bottomMargin = dp(8) }
        )
        binding.content.addView(examCard, Tiles.lp(this, 6))
        val answers = store.answers()
        setExamProgress(answers.size, n)
        for ((qi, e) in exam.withIndex()) {
            val kind = getString(if (e.q.isTrueFalse) R.string.exam_kind_tf else R.string.exam_kind_mcq)
            // رقم السؤال سطر صغير فوق، والسؤال نفسه بخط عريض من غير بطاقة.
            // The question number is a small line above; the question itself is bold and unboxed.
            val qn = makeText(
                getString(R.string.exam_question_number, (qi + 1).toArabicDigits(), n.toArabicDigits(), kind),
                TextStyle.SECONDARY
            )
            qn.tag = "exam_qn_$qi"
            examCard.addView(qn, Tiles.lp(this, 8))
            val question = TextView(this)
            question.setTextAppearance(R.style.Maat_Title)
            question.textSize = 19f
            question.setTypeface(question.typeface, Typeface.BOLD)
            question.setTextColor(Tiles.color(this, R.attr.maatText))
            question.text = e.q.text
            question.isFocusable = true
            question.setPadding(dp(2), dp(6), dp(2), dp(10))
            question.tag = "exam_q_$qi"
            examCard.addView(question, Tiles.lp(this, 8))
            val cards = ArrayList<ChoiceCard>()
            for ((pos, orig) in e.order.withIndex()) {
                val text = e.q.options[orig]
                val desc = if (e.q.isTrueFalse) getString(R.string.exam_option_tf_desc, text)
                else getString(R.string.exam_option_desc, letters.getOrElse(pos) { "" }, text)
                val card = ChoiceCard(this)
                card.bind(if (e.q.isTrueFalse) null else letters.getOrElse(pos) { "" }, text, desc)
                card.tag = "exam_o_${qi}_$pos"
                card.setOnClickListener { choose(qi, orig) }
                examCard.addView(card, Tiles.lp(this, 8))
                cards.add(card)
            }
            optionButtons[qi] = cards
            answers[e.q.id]?.let { applyChoice(qi, it) }
        }
        optionButton(getString(R.string.exam_finish), getString(R.string.exam_finish)) { finishExam() }.tag = "exam_finish"
    }

    /**
     * لون الشرطة الممتلئة: ذهبي الثيم نفسه، فبيبان ذهبي في الكحلي والأبيض والذهبي.
     * The filled dash takes the theme's own gold, so it reads gold in the navy look and in the
     * gold-and-white one.
     */
    internal val dashFilledColor: Int get() = Tiles.color(this, R.attr.maatAccent2)

    /**
     * لون الشرطة الفاضية: كان EFE6CB، وهو نفس لون الكارت تقريبًا، فالمؤشر كان بيبان كإنه اتشال
     * قبل أول إجابة (سميرة سألت عنه، ١١ ديسمبر). بقى ذهبي شفاف بيبان على الكارت في الوضعين،
     * فالمستخدم بيشوف كل الشرطات من الأول وبيشوف اللي بيتملى.
     * The empty dash was EFE6CB, almost the card's own colour, so the indicator read as if it had
     * been removed before the first answer (Samira asked about it, 11 December). It is a translucent
     * gold that shows on the card in both modes, so every dash is visible from the start and the
     * filling is visible too.
     */
    internal val dashEmptyColor: Int
        get() = if (com.maat.legal.util.ThemeManager.isDark(this)) 0x59E8C36A else 0x59B08A2E

    /** الشرطات وسطره: كل شرطة تتملى لما سؤالها يتحل، بالترتيب، والنسبة بتتحسب من المجاب. */
    private fun setExamProgress(done: Int, n: Int) {
        val d = done.coerceIn(0, n)
        examDashViews.forEachIndexed { i, dash -> dash.setBackgroundColor(if (i < d) dashFilledColor else dashEmptyColor) }
        examDashes?.contentDescription = getString(
            R.string.exam_dashes_a11y, d.toArabicDigits(), n.toArabicDigits()
        )
        // سطر العداد زي الصورة المعتمدة: «أجبت عن ٣ من ١٠» من غير نسبة مئوية.
        // The counter line as the approved image has it: "you answered 3 of 10", no percentage.
        examStatus?.text = getString(R.string.exam_progress, done.toArabicDigits(), n.toArabicDigits())
    }

    /**
     * الاختيار بيتسجل، ولو كان فيه اختيار قبله بيتبدل بيه على طول: الإجابة بتفضل قابلة للتغيير
     * لحد ما المستخدم ينتقل. سطر الحالة بيقول الحكاية دي ويحط العداد جنبها.
     */
    private fun choose(qi: Int, orig: Int) {
        val e = exam[qi]
        store.setAnswer(e.q.id, orig)
        applyChoice(qi, orig)
        val n = exam.size
        val done = store.answers().size
        setExamProgress(done, n)
        val counter = examStatus?.text?.toString().orEmpty()
        examStatus?.text = counter + " " + getString(R.string.exam_change_hint) +
            if (done >= n) " " + getString(R.string.exam_all_answered) else ""
    }

    /** Marks the chosen option and leaves every option of the question open to another choice. Never reveals correctness. */
    private fun applyChoice(qi: Int, chosenOriginal: Int) {
        val e = exam[qi]
        val cards = optionButtons[qi] ?: return
        for ((pos, card) in cards.withIndex()) {
            val orig = e.order[pos]
            val text = e.q.options[orig]
            val letter = letters.getOrElse(pos) { "" }
            val plain = if (e.q.isTrueFalse) getString(R.string.exam_option_tf_desc, text)
            else getString(R.string.exam_option_desc, letter, text)
            val named = if (e.q.isTrueFalse) text else getString(R.string.exam_option_name, letter, text)
            val chosen = orig == chosenOriginal
            card.setChosen(chosen)
            card.contentDescription = if (chosen) getString(R.string.exam_chosen_desc, named) else plain
        }
    }

    private fun finishExam() {
        val answers = store.answers()
        if (answers.size < exam.size) {
            examStatus?.text = getString(R.string.exam_not_done, (exam.size -answers.size).toArabicDigits())
            return
        }
        store.finished = true
        store.synced = false
        store.score = records().count { it.correct }
        store.total = exam.size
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
        addText(getString(R.string.summary_heading), TextStyle.SUB_HEADING).tag ="summary_heading"
        addText(getString(R.string.summary_score, score.toArabicDigits(), recs.size.toArabicDigits()), TextStyle.HEADING).tag = "summary_score"
        for ((i, r) in recs.withIndex()) {
            val verdict = getString(if (r.correct) R.string.summary_right else R.string.summary_wrong)
            addText("السؤال ${(i + 1).toArabicDigits()}: $verdict", TextStyle.SUB_HEADING).tag ="sum_h_$i"
            addText(r.question, TextStyle.BODY).tag = "sum_q_$i"
            addText(getString(R.string.summary_yours, r.chosen), TextStyle.BODY).tag ="sum_a_$i"
            addText(getString(R.string.summary_correct, r.correctAnswer), TextStyle.BODY).tag = "sum_c_$i"
            // لو بنك الأسئلة اتغير والسؤال ده مش موجود، الملخص ما يقعش.
            // If the question bank changed and this question is gone, the summary must not crash.
            val expl = exam.firstOrNull { it.q.id == r.questionId }?.q?.explanation.orEmpty()
            addText(getString(R.string.summary_explanation, expl), TextStyle.BODY).tag ="sum_e_$i"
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
        // حساب المدرّس مابيسجّلش نتيجة اختبار: الشاشة أصلاً مابتعرضش امتحان له، وده حاجز تاني على الكتابة.
        // A teacher's account records no exam result: the screen shows no exam to them at all, and this
        // is a second guard on the write.
        if (com.maat.legal.lessons.Accounts.isTeacher(this, user.email)) {
            sync.text = getString(R.string.exam_teacher_only); return
        }
        if (!SubmissionService.isOnline(this)) { sync.text =getString(R.string.exam_sync_offline); return }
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
        addText(getString(R.string.account_signed_in, user.email), TextStyle.BODY).tag ="account_status"
        if (!backend.isEmailVerified()) {
            addText(getString(R.string.verify_needed), TextStyle.BODY, live = true).tag ="verify_status"
            optionButton(getString(R.string.verify_send), getString(R.string.verify_send)) {
                backend.sendVerification { r ->
                    main.post {
                        if (isFinishing || isDestroyed) return@post
                        val tv = binding.content.findViewWithTag<TextView>("verify_status") ?:return@post
                        r.fold({ tv.text = getString(R.string.verify_sent) }, { e ->
                            tv.text = getString(R.string.verify_failed) + " (" +failureCode(e) + ")"
                        })
                    }
                }
            }.tag = "verify_send"
            optionButton(getString(R.string.verify_check), getString(R.string.verify_check)) {
                backend.reloadUser { r ->
                    main.post {
                        if (isFinishing || isDestroyed) return@post
                        val tv = binding.content.findViewWithTag<TextView>("verify_status") ?:return@post
                        r.fold({
                            if (backend.isEmailVerified()) render() else tv.text =getString(R.string.verify_still)
                        }, { tv.text = getString(R.string.verify_still) })
                    }
                }
            }.tag = "verify_check"
        }
        optionButton(getString(R.string.account_sign_out), getString(R.string.account_sign_out)) {
            backend.signOut()
            // دليل الأسماء والإيميلات بيتفرّغ مع الخروج، فما يفضلش في الذاكرة لحد ما يدخل حد تاني.
            // The directory of names and addresses is dropped on the way out, so it does not sit in
            // memory until somebody else signs in.
            com.maat.legal.lessons.PeopleDirectory.clear()
            render()
        }.tag = "account_button"
        // The teacher dashboard is offered only to the teacher account; the security rules are what enforce it.
        if (com.maat.legal.lessons.Accounts.isTeacher(this, user.email)) {
            optionButton(getString(R.string.teacher_open), getString(R.string.teacher_open)) {
                startActivity(android.content.Intent(this, TeacherActivity::class.java))
            }.tag = "teacher_open"
        }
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
            for ((i, r) in e.rubric.withIndex()) addTo(modelBox, "${(i + 1).toArabicDigits()}. $r", TextStyle.BODY).tag = "rubric_$i"
        }
        modelBox.visibility = View.VISIBLE
        (modelBox.getChildAt(0) as? TextView)?.let { AccessibilityHelper.focusFor(it) }
    }

    private fun say(text: String) {
        sendStatus.visibility = View.VISIBLE
        sendStatus.text = text
    }

    // ------------------------------------------------------------- sending the essay

    private fun saveDraft() {
        val input = essayInput ?: return
        if (::lesson.isInitialized) prefs.edit().putString("essay_" + lesson.lessonId, input.text.toString()).apply()
    }

    private fun onSend() {
        // حساب المدرّس مابيسلّمش مقال طالب: مفيش تسليم بيتسجل باسمه.
        // A teacher's account sends no student essay: no submission is recorded in their name.
        if (com.maat.legal.lessons.Accounts.isTeacher(this, user.email)) {
            say(getString(R.string.exam_teacher_only)); return
        }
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
        pendingSend = pending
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
        if (!::feedbackBox.isInitialized || binding.content.findViewWithTag<View> ("feedback_box") == null) return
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

    override fun onDestroy() {
        pendingSend?.let { main.removeCallbacks(it) }
        pendingSend = null
        super.onDestroy()
    }

    companion object {
        /**
         * الشرطة والفجوة كأوزان: 26.7 للشرطة و5 للفجوة، بنفس نسبة الملف، فالامتداد الكلي بيتوزع
         * على أي عدد أسئلة. وألوان الشرطة بتيجي من الثيم نفسه (dashFilledColor وdashEmptyColor).
         */
        private const val DASH_WEIGHT = 17.2f
        private const val DASH_GAP_WEIGHT = 5f

        const val EXTRA_LESSON_ID = "lesson_id"
        const val EXTRA_EXAM = "lesson_exam_mode"
        var PENDING_MS = 20000L
    }
}
