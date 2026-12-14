package com.maat.legal.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maat.legal.data.Db
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.AnswerRecord
import com.maat.legal.lessons.ExamBuilder
import com.maat.legal.lessons.ExamQuestion
import com.maat.legal.lessons.ExamStore
import com.maat.legal.lessons.Lesson
import com.maat.legal.lessons.LessonGate
import com.maat.legal.lessons.LessonRepository
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.StudentProfile
import com.maat.legal.lessons.SubmissionBackend
import com.maat.legal.lessons.SubmissionPayload
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * المرحلة اللي الشاشة واقفة عليها. كل مرحلة ليها محتوى واحد بس، فالشاشة مابتعرضش حاجتين مع بعض
 * ولا بتسأل «هل المستخدم داخل؟» في نص الرسم.
 *
 * The stage the screen stands on. Every stage has one content only, so the screen never shows two
 * things at once and never asks "is the user signed in?" halfway through drawing.
 */
enum class LessonStage { MISSING, GATE, SUSPENDED, LOCKED, TEACHER_ONLY, NEEDS_CODE, GRADUATE, READING, EXAM, RESULT }

/** نوع سطر حالة الإرسال. النص نفسه بيتكتب في الشاشة، والحالة دي بتقول أي جملة تتقال. */
/** The kind of the send status line. The words live in the screen; this says which line to say. */
enum class SendKind { NONE, SENDING, PENDING, SENT, FAILED, NEEDS_TEXT, NEEDS_NETWORK, TEACHER_ONLY }

data class SendStatus(val kind: SendKind = SendKind.NONE, val code: String? = null)

/** حالة سطر التفعيل بالبريد. / The state of the email activation line. */
enum class VerifyKind { NONE, SENT, FAILED, STILL }

data class VerifyStatus(val kind: VerifyKind = VerifyKind.NONE, val code: String? = null)

/** آخر حاجة اتقالت عن الاختبار: تلميح، أو الناقص، أو حال الإرسال. */
/** The last thing said about the exam: a hint, what is left, or the sending state. */
enum class ExamNote { NONE, HINT, ALL_ANSWERED, NOT_DONE, TEACHER_ONLY, OFFLINE, SENDING, SENT, FAILED }

data class ExamStatus(val note: ExamNote = ExamNote.NONE, val left: Int = 0, val code: String? = null)

/** إجابة الطالب المرسلة وملاحظة المعلم، زي ما وصلوا من السحابة أو من الكاش. */
/** The student's sent answer and the teacher's note, as they came from the cloud or the cache. */
data class LessonFeedback(val essay: String, val note: String?)

/**
 * اللي شاشة الدرس بتعرضه قبل ما يتحوّل لنصوص: المرحلة، والدرس، والاختبار وإجاباته، والمقال وحال
 * إرساله، والملخص، وملاحظة المعلم. مفيش نصوص هنا، الشاشة هي اللي بتعرف اللغة والأرقام.
 *
 * What the lesson screen shows before it turns into text: the stage, the lesson, the exam and its
 * answers, the essay and its sending state, the summary and the teacher's note. No strings here;
 * the screen knows the language and the digits.
 */
data class LessonState(
    val lessonId: String = "",
    val examMode: Boolean = false,
    val stage: LessonStage = LessonStage.MISSING,
    val lesson: Lesson? = null,
    val blocker: LessonGate.Blocker? = null,
    val user: SignedInUser? = null,
    val isTeacher: Boolean = false,
    val exam: List<ExamQuestion> = emptyList(),
    val answers: Map<String, Int> = emptyMap(),
    val finished: Boolean = false,
    val score: Int = 0,
    val synced: Boolean = false,
    val examStatus: ExamStatus = ExamStatus(),
    val essay: String = "",
    val modelShown: Boolean = false,
    val essayStatus: SendStatus = SendStatus(),
    val summary: String = "",
    val summaryReady: Boolean = false,
    /** ورقة تعديل الملخص مفتوحة ولا لأ. / Whether the summary sheet is open. */
    val summaryEditing: Boolean = false,
    val feedback: LessonFeedback? = null,
    val emailVerified: Boolean = true,
    val verifyStatus: VerifyStatus = VerifyStatus()
)

/**
 * صاحب حالة الدرس: بيقرا الدرس، وبيقرر المرحلة من الحساب والقفل، وبيحفظ إجابات الاختبار والمقال
 * والملخص، وبيتابع الإرسال والملاحظات. الشاشة بتستقبل الحالة وترسمها، ومابتقراش من السحابة ولا
 * من الجهاز بنفسها.
 *
 * The owner of the lesson state: it reads the lesson, decides the stage from the account and the
 * order gate, keeps the exam answers, the essay and the summary, and follows sending and feedback.
 * The screen receives the state and draws it, and never reads from the cloud or the device itself.
 */
@HiltViewModel
class LessonViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(LessonState())
    val state: StateFlow<LessonState> = _state.asStateFlow()

    private val prefs by lazy { context.getSharedPreferences("maat_lessons", Context.MODE_PRIVATE) }

    private var sending = false
    private var examSending = false

    /** بيفتح الدرس من أوله: المرحلة، والاختبار لو كان وضع التمارين، والملخص، والملاحظات. */
    /** Opens the lesson from the top: the stage, the exam in exercise mode, the summary and the notes. */
    fun start(lessonId: String, examMode: Boolean) {
        _state.value = LessonState(lessonId = lessonId, examMode = examMode)
        load()
        // الملاحظات بتتقرا للمستخدم اللي شايف الدرس بجد. المقفول والموقوف مالهمش دعوة بنداء سحابي
        // وهو مش قادر يفتح حاجة.
        // Feedback is read for a user who actually sees the lesson. A locked or suspended account
        // has no business making a cloud call while it cannot open anything.
        if (contentStage(_state.value.stage)) fetchFeedback()
    }

    /** المراحل اللي فيها محتوى بيتعرض: القراءة والتمارين والنتيجة. / The stages that show content: reading, exercises and the result. */
    private fun contentStage(stage: LessonStage): Boolean =
        stage == LessonStage.READING || stage == LessonStage.EXAM || stage == LessonStage.RESULT

    /**
     * بعد الدخول: بيعيد قراءة المرحلة، وبيسأل عن الملاحظات بس لو الدرس بقى معروض فعلًا. داخل على
     * البوابة أو محتاج كود؟ مفيش نداء سحابي زيادة.
     *
     * After signing in: re-reads the stage, and asks for the feedback only when the lesson is
     * actually shown. Still on the gate or needing a code? No extra cloud call.
     */
    fun signedIn() {
        load()
        if (contentStage(_state.value.stage)) fetchFeedback()
    }

    /** بيعيد قراءة المرحلة بعد الدخول أو الخروج أو التفعيل، من غير ما يمسح اللي المستخدم كتبه. */
    /** Re-reads the stage after signing in, out or activating, without dropping what the user wrote. */
    fun load() {
        val previous = _state.value
        val id = previous.lessonId
        val lesson = LessonRepository.lesson(context, id)
        if (lesson == null) {
            _state.value = previous.copy(stage = LessonStage.MISSING, lesson = null)
            return
        }
        val user = backend.currentUser()
        val teacher = user != null && Accounts.isTeacher(context, user.email)
        val stage = stageFor(lesson, user, teacher, previous.examMode)
        val store = if (user == null) null else ExamStore(context, user.uid, id)
        val exam = if (user == null) emptyList() else ExamBuilder.build(lesson.bank, user.uid, id)
        val answers = store?.answers().orEmpty()
        val finished = store?.finished == true
        _state.value = previous.copy(
            lesson = lesson,
            user = user,
            isTeacher = teacher,
            stage = stage,
            blocker = blockerFor(lesson, user, teacher),
            exam = exam,
            answers = answers,
            finished = finished,
            score = store?.score ?: 0,
            synced = store?.synced == true,
            essay = prefs.getString(essayKey(id), "").orEmpty(),
            emailVerified = backend.isEmailVerified()
        )
        if (stage == LessonStage.READING || stage == LessonStage.EXAM) readSummary()
    }

    /**
     * المرحلة بالترتيب اللي الشاشة كانت بتقف عليه: البوابة، وبعدها الحساب الموقوف، وبعدها قواعد
     * التمارين (المدرّس، والكود، والقفل)، وبعدها الخريج، وبعدها المحتوى.
     *
     * The stage in the order the screen used to settle on: the gate, then a suspended account, then
     * the exercise rules (teacher, code, the order gate), then a graduate, then the content.
     */
    private fun stageFor(lesson: Lesson, user: SignedInUser?, teacher: Boolean, examMode: Boolean): LessonStage {
        if (user == null) return LessonStage.GATE
        val graduate = StudentProfile.isGraduate(context, user.uid, user.email)
        return when {
            Accounts.isSuspended(context, user.uid) -> LessonStage.SUSPENDED
            examMode && teacher -> LessonStage.TEACHER_ONLY
            examMode && !graduate && !Accounts.verified(context, user.uid) -> LessonStage.NEEDS_CODE
            blockerFor(lesson, user, teacher) != null -> LessonStage.LOCKED
            graduate -> LessonStage.GRADUATE
            !examMode -> LessonStage.READING
            ExamStore(context, user.uid, lesson.lessonId).finished -> LessonStage.RESULT
            else -> LessonStage.EXAM
        }
    }

    private fun blockerFor(lesson: Lesson, user: SignedInUser?, teacher: Boolean): LessonGate.Blocker? {
        if (user == null) return null
        return LessonGate.blocker(context, user.uid, lesson.lessonId, isTeacher = teacher)
    }

    /** بيقرا الملخص المحفوظ من الجهاز بره الخيط الرئيسي، وبيحطه في الحالة لما يرجع. */
    /** Reads the saved summary off the main thread and puts it in the state when it returns. */
    private fun readSummary() {
        val id = _state.value.lessonId
        viewModelScope.launch {
            val saved = withContext(io) {
                try {
                    Db.user(context).getLessonSummary(id)
                } catch (e: Exception) {
                    ""
                }
            }
            if (_state.value.lessonId == id) {
                _state.value = _state.value.copy(summary = saved, summaryReady = true)
            }
        }
    }

    /** بيفتح ورقة تعديل الملخص أو يقفلها. / Opens the summary sheet or closes it. */
    fun summaryEditing(open: Boolean) {
        _state.value = _state.value.copy(summaryEditing = open)
    }

    /** بيحفظ ملخص الطالب للدرس، ويرجّع المحفوظ في الحالة بعد ما الكتابة تخلص. */
    /** Saves the student's summary for the lesson, and returns the saved text to the state when the write ends. */
    fun saveSummary(text: String) {
        val id = _state.value.lessonId
        viewModelScope.launch {
            withContext(io) {
                try {
                    Db.user(context).setLessonSummary(id, text)
                } catch (e: Exception) {
                    // الملخص على الجهاز؛ لو الكتابة فشلت الشاشة بتفضل على اللي المستخدم شايفه.
                    // The summary is on the device; a failed write leaves the screen on what the user sees.
                }
            }
            if (_state.value.lessonId == id) {
                _state.value = _state.value.copy(summary = text.trim(), summaryReady = true, summaryEditing = false)
            }
        }
    }

    /**
     * الاختيار بيتسجل، ولو كان فيه اختيار قبله بيتبدل بيه على طول: الإجابة بتفضل قابلة للتغيير
     * لحد ما الاختبار يخلص.
     *
     * The choice is recorded, and an earlier one is replaced at once: the answer stays changeable
     * until the exam is finished.
     */
    fun choose(question: Int, original: Int) {
        val s = _state.value
        val user = s.user ?: return
        val e = s.exam.getOrNull(question) ?: return
        ExamStore(context, user.uid, s.lessonId).setAnswer(e.q.id, original)
        val answers = s.answers + (e.q.id to original)
        val left = s.exam.size - answers.size
        val note = if (left <= 0) ExamNote.ALL_ANSWERED else ExamNote.HINT
        _state.value = s.copy(answers = answers, examStatus = ExamStatus(note, left))
    }

    /** إنهاء الاختبار: مايتقفلش قبل ما كل الأسئلة تتجاوب، والنتيجة تظهر بعد آخر سؤال بس. */
    /** Finishing the exam: not before every question is answered, and the result shows only after the last one. */
    fun finishExam() {
        val s = _state.value
        val user = s.user ?: return
        val left = s.exam.size - s.answers.size
        if (left > 0) {
            _state.value = s.copy(examStatus = ExamStatus(ExamNote.NOT_DONE, left))
            return
        }
        val store = ExamStore(context, user.uid, s.lessonId)
        store.finished = true
        store.synced = false
        store.score = records(s).count { it.correct }
        store.total = s.exam.size
        _state.value = s.copy(
            stage = LessonStage.RESULT,
            finished = true,
            score = store.score,
            synced = false,
            examStatus = ExamStatus(ExamNote.NONE)
        )
        syncExam()
    }

    private fun records(s: LessonState): List<AnswerRecord> = s.exam.mapNotNull { e ->
        s.answers[e.q.id]?.let { ExamBuilder.record(e, it) }
    }

    /**
     * إرسال نتيجة الاختبار. المدرّس مابيسجّلش نتيجة، واللي مش متصل النتيجة بتفضل على الجهاز
     * والزرار بيرجع يبعتها.
     *
     * Sending the exam result. A teacher records no result, and an offline result stays on the
     * device while the button sends it again.
     */
    fun syncExam() {
        val s = _state.value
        val user = s.user ?: return
        if (s.synced || examSending) return
        if (s.isTeacher) {
            _state.value = s.copy(examStatus = ExamStatus(ExamNote.TEACHER_ONLY))
            return
        }
        if (!SubmissionService.isOnline(context)) {
            _state.value = s.copy(examStatus = ExamStatus(ExamNote.OFFLINE))
            return
        }
        examSending = true
        _state.value = s.copy(examStatus = ExamStatus(ExamNote.SENDING))
        val fields = SubmissionPayload.exam(user.uid, s.lessonId, user.email, records(s))
        backend.upsert(user, s.lessonId, fields) { result ->
            examSending = false
            val now = _state.value
            if (now.lessonId != s.lessonId || now.user?.uid != user.uid) return@upsert
            result.fold(
                {
                    ExamStore(context, user.uid, s.lessonId).synced = true
                    _state.value = now.copy(synced = true, examStatus = ExamStatus(ExamNote.SENT))
                },
                { error ->
                    _state.value = now.copy(examStatus = ExamStatus(ExamNote.FAILED, code = failureCode(error)))
                }
            )
        }
    }

    /** مقال الطالب بيتحفظ على الجهاز مع كل تغيير، ويرجع لما يفتح الدرس تاني. */
    /** The student's essay is kept on the device with every change, and comes back when the lesson reopens. */
    fun essayChanged(text: String) {
        _state.value = _state.value.copy(essay = text)
        prefs.edit().putString(essayKey(_state.value.lessonId), text).apply()
    }

    /** الإجابة النموذجية وقائمة المراجعة بتتفتح بعد ما الطالب يكتب إجابته. */
    /** The model answer and the checklist open after the student writes an answer. */
    fun showModel() {
        val s = _state.value
        if (s.essay.isBlank()) {
            _state.value = s.copy(essayStatus = SendStatus(SendKind.NEEDS_TEXT))
            return
        }
        _state.value = s.copy(modelShown = true, essayStatus = SendStatus())
    }

    /**
     * إرسال المقال. المدرّس مابيسلّمش مقال طالب، والمقال الفاضي مايتقالش إنه اتبعت، واللي مش متصل
     * بيشوف إن الإرسال محتاج اتصال. الإرسال البطيء بيقول إنه لسه معلق بدل ما يخلي الطالب يبعته تاني.
     *
     * Sending the essay. A teacher submits no student essay, a blank essay is never called sent, and
     * an offline user is told the send needs a connection. A slow send says it is still pending
     * instead of letting the student send it again.
     */
    fun sendEssay() {
        val s = _state.value
        val user = s.user ?: return
        if (s.isTeacher) {
            _state.value = s.copy(essayStatus = SendStatus(SendKind.TEACHER_ONLY))
            return
        }
        val text = s.essay
        if (text.isBlank()) {
            _state.value = s.copy(essayStatus = SendStatus(SendKind.NEEDS_TEXT))
            return
        }
        if (!SubmissionService.isOnline(context)) {
            _state.value = s.copy(essayStatus = SendStatus(SendKind.NEEDS_NETWORK))
            return
        }
        if (sending) return
        sending = true
        _state.value = s.copy(essayStatus = SendStatus(SendKind.SENDING))
        viewModelScope.launch {
            delay(PENDING_MS)
            val now = _state.value
            if (sending && now.essayStatus.kind == SendKind.SENDING) {
                _state.value = now.copy(essayStatus = SendStatus(SendKind.PENDING))
            }
        }
        val fields = SubmissionPayload.essay(user.uid, s.lessonId, user.email, text)
        backend.upsert(user, s.lessonId, fields) { result ->
            sending = false
            val now = _state.value
            if (now.lessonId != s.lessonId || now.user?.uid != user.uid) return@upsert
            result.fold(
                {
                    _state.value = now.copy(essayStatus = SendStatus(SendKind.SENT))
                    fetchFeedback()
                },
                { error ->
                    _state.value = now.copy(essayStatus = SendStatus(SendKind.FAILED, failureCode(error)))
                }
            )
        }
    }

    /** بيبعت رسالة تفعيل البريد، والحالة بتقول بعتت ولا فشلت. */
    /** Sends the activation email, and the state says whether it went or failed. */
    fun sendVerification() {
        backend.sendVerification { result ->
            _state.value = _state.value.copy(
                verifyStatus = result.fold(
                    { VerifyStatus(VerifyKind.SENT) },
                    { error -> VerifyStatus(VerifyKind.FAILED, failureCode(error)) }
                )
            )
        }
    }

    /** بيعيد قراءة الحساب من السحابة: لو البريد اتفعل بيمشي، وغير كده بيفضل يقول لسه. */
    /** Re-reads the account from the cloud: an activated email moves on, anything else says "still". */
    fun checkVerification() {
        backend.reloadUser { result ->
            val verified = result.fold({ backend.isEmailVerified() }, { false })
            if (verified) {
                _state.value = _state.value.copy(verifyStatus = VerifyStatus(), emailVerified = true)
                load()
            } else {
                _state.value = _state.value.copy(verifyStatus = VerifyStatus(VerifyKind.STILL))
            }
        }
    }

    /** الخروج بيفرّغ دليل الأسماء، والشاشة بترجع للبوابة زي ما كانت. */
    /** Signing out clears the names directory, and the screen goes back to the gate as it was. */
    fun signOut() {
        backend.signOut()
        com.maat.legal.lessons.PeopleDirectory.clear()
        _state.value = _state.value.copy(
            stage = LessonStage.GATE,
            user = null,
            exam = emptyList(),
            answers = emptyMap(),
            finished = false,
            examStatus = ExamStatus(),
            essayStatus = SendStatus(),
            verifyStatus = VerifyStatus(),
            feedback = null
        )
    }

    /**
     * ملاحظة المعلم وإجابة الطالب المرسلة. بتتقرا من السحابة لو فيه اتصال، وبتتخزن على الجهاز
     * عشان تبان من غير اتصال المرة الجاية.
     *
     * The teacher's note and the student's sent answer. They are read from the cloud when there is a
     * connection, and cached on the device so they show without one next time.
     */
    fun fetchFeedback() {
        val s = _state.value
        val user = s.user ?: return
        cachedFeedback(user, s.lessonId)?.let { cached -> _state.value = _state.value.copy(feedback = cached) }
        if (!SubmissionService.isOnline(context)) return
        backend.fetch(user, s.lessonId) { result ->
            val now = _state.value
            if (now.lessonId != s.lessonId || now.user?.uid != user.uid) return@fetch
            result.onSuccess { remote ->
                if (remote != null && (!remote.essay.isNullOrBlank() || remote.feedback != null)) {
                    prefs.edit()
                        .putString(
                            cacheKey(user.uid, s.lessonId),
                            JSONObject()
                                .put("essay", remote.essay ?: "")
                                .put("feedback", remote.feedback ?: JSONObject.NULL)
                                .toString()
                        )
                        .apply()
                    _state.value = now.copy(feedback = LessonFeedback(remote.essay.orEmpty(), remote.feedback))
                }
            }
        }
    }

    private fun cachedFeedback(user: SignedInUser, lessonId: String): LessonFeedback? {
        val raw = prefs.getString(cacheKey(user.uid, lessonId), null) ?: return null
        return try {
            val o = JSONObject(raw)
            LessonFeedback(o.optString("essay", ""), if (o.isNull("feedback")) null else o.getString("feedback"))
        } catch (e: Exception) {
            null
        }
    }

    /** المسودة بتتحفظ لما الشاشة تسيب المقدمة، زي ما كانت. / The draft is saved when the screen leaves the front, as before. */
    fun saveDraft() {
        val s = _state.value
        if (s.lessonId.isNotBlank()) prefs.edit().putString(essayKey(s.lessonId), s.essay).apply()
    }

    private fun essayKey(lessonId: String) = "essay_$lessonId"

    private fun cacheKey(uid: String, lessonId: String) = "fb_${uid}_$lessonId"

    internal companion object {
        /**
         * الخيط اللي قراءة وكتابة الجهاز بتشتغل عليه. التستات بتحط عليه `Dispatchers.Unconfined`
         * فالشغل يبقى فوري، والسباق بين التست والقراءة اللي على خيط خلفي بيختفي.
         * الحقل على الـcompanion مش على النسخة، لأن الشاشة بتعمل الـViewModel جوه onCreate، ومفيش
         * طريقة تحط القيمة على النسخة قبل ما الشاشة تتفتح.
         * The dispatcher the device reads and writes run on. Tests put `Dispatchers.Unconfined` on it
         * so the work is immediate, and the race between the test and a background read is gone. It
         * sits on the companion, not the instance, because the screen builds its ViewModel inside
         * onCreate, so there is no way to set it on the instance before the screen opens.
         *
         * seam للتستات بس: الإنتاج بيسيبه `Dispatchers.IO` ومايلمسوش. أي كود إنتاج بيقراه هو
         * readSummary/saveSummary، والتستات بتحط `Dispatchers.Unconfined` وبترجّعه في @After.
         * A seam for the tests only: production leaves it on `Dispatchers.IO` and never touches it.
         * The only production readers are readSummary/saveSummary; tests put
         * `Dispatchers.Unconfined` on it and put it back in @After.
         */
        internal var io: CoroutineDispatcher = Dispatchers.IO

        /** بعد عشرين ثانية من غير رد، الإرسال بيتقال إنه لسه معلق. / After twenty seconds without an answer, the send is said to be pending. */
        const val PENDING_MS = 20_000L
    }
}
