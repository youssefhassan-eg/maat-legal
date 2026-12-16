package com.maat.legal.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.viewModels
import com.maat.legal.R
import com.maat.legal.ai.AnswerText
import com.maat.legal.ai.AssistantClient
import com.maat.legal.ai.AssistantFailure
import com.maat.legal.ai.AssistantReply
import com.maat.legal.ai.AssistantSource
import com.maat.legal.ui.compose.AssistantActions
import com.maat.legal.ui.compose.AssistantScreen
import com.maat.legal.ui.compose.AssistantUiState
import com.maat.legal.util.AppExecutors
import com.maat.legal.util.SearchIndex

/**
 * المساعد: سؤال واحد بيتبعت لخدمة المساعد بتوكن Firebase، والرد بيتعرض منضّف من رموز الماركداون
 * ومن نفس النص بيتقري.
 *
 * كل اللي بيحصل على خيط الشغل: التوكن والطلب. الشاشة نفسها مالهاش أي شغل في الخلفية — مفيش مؤقت،
 * ولا إعادة محاولة، ولا تحديث دوري، فمفيش سحب على المعالج ولا على البطارية وهي مفتوحة.
 *
 * The assistant: one question goes to the assistant service with a Firebase token, and the reply is
 * shown cleaned of markdown and read from that same text.
 *
 * All the work happens on a worker thread: the token and the request. The screen itself runs nothing
 * in the background — no timer, no retry, no polling — so it draws nothing from the CPU or the
 * battery while it is open.
 */
class AssistantActivity : BaseActivity() {

    internal companion object {
        /**
         * عدد نصوص المواد اللي بتتبعت مع السؤال: أربعة كفاية للسياق، ومش تقيلة على الطلب.
         * How many article texts go with the question: four is enough context, and light on the request.
         */
        const val SOURCES_LIMIT = 4

        /**
         * نصوص المواد اللي بتتبعت مع السؤال: أول [SOURCES_LIMIT] نتايج من محرك البحث اللي شاشة البحث
         * الرئيسية بتستخدمه، فالترتيب بالصلة مش بهيكل القانون، والكلمات اللي مالهاش وجود في النصوص
         * مابتتحسبش. بيتنادى من خيط الشغل، ولو البحث وقع لأي سبب الطلب بيمشي من غير نصوص زي الأول.
         *
         * The article texts sent with the question: the first [SOURCES_LIMIT] hits from the search
         * engine the main search screen uses, so they come in relevance order rather than by law
         * hierarchy, and words no article contains do not count. Called from a worker thread, and if
         * the search fails for any reason the request goes without texts exactly as before.
         */
        internal fun sourcesFor(context: Context, question: String): List<AssistantSource> = try {
            SearchIndex.engine(context).search(question, SOURCES_LIMIT).map { hit ->
                AssistantSource(
                    hit.article.lawTitle.ifBlank { hit.article.lawId },
                    hit.article.articleNumber,
                    hit.article.text
                )
            }
        } catch (e: Throwable) {
            emptyList()
        }
    }

    /** صاحب السؤال اللي لسه ما اتبعتش، عشان يفضل موجود لو الشاشة اتعادت. / Owner of the unsent question so it survives a rebuild. */
    private val draft: AssistantDraftViewModel by viewModels()

    internal lateinit var uiState: AssistantUiState
    internal lateinit var actions: AssistantActions

    /** عدد الطلبات اللي اتبعتت فعلًا؛ الاختبار بيتأكد إن الطلب مش بيتبعت مرتين. */
    /** How many requests were actually sent; a test checks that one tap sends one request. */
    internal var asks: Int = 0
        private set

    /**
     * الاختبار بيحط بديل هنا بدل الشبكة والتوكن، فالطلب بيمشي في نفس الطريق من غيره.
     * Tests put a stand-in here instead of the network and the token, so the request takes the same
     * path without them.
     */
    @Volatile internal var askOverride: ((String) -> Result<AssistantReply>)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.assistant_title)
        uiState = AssistantUiState(
            heading = getString(R.string.assistant_title),
            intro = getString(R.string.assistant_intro),
            fieldHint = getString(R.string.assistant_field_hint),
            askLabel = getString(R.string.assistant_ask),
            answerLabel = getString(R.string.assistant_answer_label),
            errorCodeLabel = getString(R.string.assistant_error_code)
        )
        // السؤال اللي اتكتب قبل إعادة الشاشة بيرجع زي ما كان.
        // The question typed before the screen was rebuilt comes back as it was.
        uiState.question = draft.question
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: the bar and the content in a single composition.
        setScreenContent { AssistantScreen(uiState, actions) }
        if (askOverride == null && !AssistantClient.isConfigured()) {
            // بناء من غير عنوان: الشاشة بتقول ده قبل ما حد يكتب سؤال، مش بعد ما يبعته.
            // A build with no endpoint: the screen says so before anyone types, not after sending.
            uiState.status = getString(R.string.assistant_no_endpoint)
        }
    }

    private inner class Actions : AssistantActions {
        override fun onQuestionChange(text: String) {
            draft.setQuestion(text)
            uiState.question = text
        }

        override fun onAsk() = ask()
    }

    /** الطلب: تحقق من السؤال، وبعدين التوكن، وبعدين الشبكة — كله بره الخيط الرئيسي. */
    /** The request: check the question, then the token, then the network — all off the main thread. */
    internal fun ask() {
        if (uiState.busy) return
        val question = uiState.question.trim()
        if (question.isEmpty()) {
            uiState.status = getString(R.string.assistant_need_question)
            return
        }
        if (question.length > AssistantClient.MAX_QUESTION) {
            uiState.status = getString(R.string.assistant_too_long)
            return
        }
        val standIn = askOverride
        if (standIn == null) {
            if (!AssistantClient.isConfigured()) {
                uiState.status = getString(R.string.assistant_no_endpoint)
                return
            }
            if (currentUser() == null) {
                uiState.status = getString(R.string.assistant_need_account)
                return
            }
        }
        asks++
        uiState.busy = true
        uiState.answer = ""
        uiState.errorCode = ""
        uiState.status = getString(R.string.assistant_sending)
        if (standIn != null) {
            AppExecutors.networkIO.execute { deliver(standIn(question)) }
            return
        }
        val user = currentUser()
        if (user == null) {
            deliver(Result.failure(AssistantFailure("no_token", "")))
            return
        }
        // التوكن بيتجدد لو لازم، والطلب بيتبعت لما يوصل.
        // The token refreshes when it has to, and the request goes when it arrives.
        user.getIdToken(false).addOnCompleteListener { task ->
            val token = try {
                task.result?.token
            } catch (e: Throwable) {
                null
            }
            if (token.isNullOrBlank()) {
                deliver(Result.failure(AssistantFailure("no_token", "")))
            } else {
                AppExecutors.networkIO.execute {
                    deliver(AssistantClient.ask(token, question, sourcesFor(question)))
                }
            }
        }
    }

    /** نصوص المواد للسؤال، من نفس المحرك ومن غير Activity عشان الاختبار يناديها. */
    /** The question's article texts, from the same engine and without an Activity so a test can call it. */
    internal fun sourcesFor(question: String): List<AssistantSource> = sourcesFor(this, question)

    /** الحساب الحالي، أو null لو فايربيز مش متاح في البناء ده. / The current account, or null when Firebase is unavailable. */
    private fun currentUser(): com.google.firebase.auth.FirebaseUser? = try {
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
    } catch (e: Throwable) {
        null
    }

    /** الرد بيرجع للخيط الرئيسي، والتنضيف بيحصل مرة واحدة هنا قبل العرض وقبل النطق. */
    /** The reply comes back to the main thread, and the cleaning happens once, here, before both. */
    private fun deliver(result: Result<AssistantReply>) {
        AppExecutors.main {
            if (isFinishing || isDestroyed) return@main
            uiState.busy = false
            result.fold(
                onSuccess = { reply ->
                    val cleaned = AnswerText.clean(reply.text)
                    uiState.answer = cleaned
                    uiState.status = if (cleaned.isEmpty()) {
                        getString(R.string.assistant_bad_reply)
                    } else {
                        getString(R.string.assistant_ready)
                    }
                },
                onFailure = { error ->
                    uiState.answer = ""
                    if (error is AssistantFailure) {
                        uiState.status = error.messageAr.ifBlank { getString(R.string.assistant_error_generic) }
                        uiState.errorCode = if (error.messageAr.isBlank()) "" else error.code
                    } else {
                        uiState.status = getString(R.string.assistant_network_error)
                        uiState.errorCode = ""
                    }
                }
            )
        }
    }
}
