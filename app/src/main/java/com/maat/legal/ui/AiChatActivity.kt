package com.maat.legal.ui

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.maat.legal.R
import com.maat.legal.ai.AiAnswerer
import com.maat.legal.ai.AppCheckSetup
import com.maat.legal.ai.AiConfig
import com.maat.legal.ai.AiGrounding
import com.maat.legal.ai.AiPrompt
import com.maat.legal.ai.AiTurn
import com.maat.legal.ai.AiUsage
import com.maat.legal.ai.FirebaseAiAnswerer
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.lessons.failureCode
import com.maat.legal.ui.compose.AiChatActions
import com.maat.legal.ui.compose.AiChatScreen
import com.maat.legal.ui.compose.AiChatUiState
import com.maat.legal.util.AccessibilityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * شاشة المساعد: بتقرا السؤال، بتدوّر في مواد التطبيق وأحكامه، وبعدين تطلب الإجابة من المساعد
 * بالسياق ده. مفيش نص قانوني بيتكتب من غير مصدر، ولو مفيش مصدر الشاشة بتقول «مش لاقي ده في المصادر».
 * والحد اليومي لكل مستخدم بيتقرا من حسابه وبيتسجل عليه.
 *
 * The assistant screen: it reads the question, searches the app's articles and cases, then asks the
 * assistant with that context. No legal text is written without a source, and with no source the
 * screen says "not found in the sources". The daily limit is read from the user's account and
 * recorded on it.
 */
class AiChatActivity : BaseActivity() {

    internal lateinit var uiState: AiChatUiState
    internal lateinit var actions: AiChatActions

    /** المساعد نفسه. مكان واحد بس بيعرف الـSDK، والشاشة بتتعامل مع الواجهة. */
    /** The assistant itself. One place knows the SDK; the screen talks to the interface. */
    internal var answerer: AiAnswerer = FirebaseAiAnswerer()

    /** أسئلة النهاردة في الجلسة دي، للاحتياط لو قراءة السحابة فشلت. */
    /** Today's questions in this session, in case the cloud read fails. */
    private var askedThisSession = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.ai_title)
        uiState = AiChatUiState(
            banner = getString(R.string.ai_banner),
            intro = getString(R.string.ai_intro),
            hint = getString(R.string.ai_field_hint),
            micLabel = getString(R.string.ai_mic),
            sendLabel = getString(R.string.ai_send),
            clearLabel = getString(R.string.ai_clear),
            thinkingLine = getString(R.string.ai_thinking),
            emptyLine = getString(R.string.ai_empty),
            limitLine = getString(R.string.ai_limit_done)
        )
        actions = Actions()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { AiChatScreen(uiState, actions) }
        val uid = SubmissionService.backend.currentUser()?.uid
        if (uid == null) { uiState.status = getString(R.string.msg_signed_out); return }
        AiUsage.read(uid) { used, allowed ->
            runOnUiThread {
                if (!allowed) uiState.status = getString(R.string.ai_limit_done)
                else if (used > 0) uiState.status = getString(R.string.ai_remaining, (AiConfig.DAILY_LIMIT - used).toString())
            }
        }
    }

    private fun send() {
        val uid = SubmissionService.backend.currentUser()?.uid
        if (uid == null) { uiState.status = getString(R.string.msg_signed_out); return }
        val question = uiState.input.trim()
        if (question.isEmpty() || uiState.busy) return
        if (askedThisSession >= AiConfig.DAILY_LIMIT) {
            uiState.status = getString(R.string.ai_limit_done)
            AccessibilityHelper.announce(this, getString(R.string.ai_limit_done))
            return
        }
        // App Check متوقف في نسخة الإصدار، فالسيرفر هيرفض كل طلب. الشاشة بتقول ده قبل ما تبعت
        // أي حاجة، والسؤال بيفضل في الحقل عشان مايتوهش.
        // App Check is off in a release, so the server would refuse every call. The screen says so
        // before sending anything, and the question stays in the field so it is not lost.
        if (AppCheckSetup.assistantBlocked()) {
            uiState.busy = false
            uiState.status = getString(R.string.ai_not_in_release)
            AccessibilityHelper.announce(this, uiState.status)
            AppCheckSetup.noteAssistantOff(this)
            return
        }
        uiState.input = ""
        uiState.busy = true
        uiState.status = ""
        uiState.turns = uiState.turns + AiTurn(fromUser = true, text = question)
        lifecycleScope.launch {
            val grounded = withContext(Dispatchers.IO) { AiGrounding.find(this@AiChatActivity, question) }
            val answer = try {
                answerer.answer(question, grounded.context)
            } catch (e: Throwable) {
                uiState.busy = false
                if (AppCheckSetup.isRejection(e)) {
                    // رفض من الخدمة (App Check): رسالة عربية بتقول إن المساعد مش متاح وباقي التطبيق
                    // شغال، والتفاصيل بتتكتب في «سجل الأخطاء» بس — مفيش رسالة Firebase خام للمستخدم.
                    // A refusal from the service (App Check): an Arabic line saying the assistant is
                    // unavailable and the rest of the app works; the details go to "سجل الأخطاء" only,
                    // and no raw Firebase message reaches the user.
                    AppCheckSetup.noteRejection(e)
                    uiState.status = getString(R.string.ai_rejected)
                    AccessibilityHelper.announce(this@AiChatActivity, uiState.status)
                } else {
                    // فشل الشبكة أو الخدمة: رسالة عربية واضحة وكود الخطأ، مش رسالة خام.
                    // A network or service failure: a clear Arabic line and the code, never a raw error.
                    uiState.status = getString(R.string.ai_failed, failureCode(e))
                }
                return@launch
            }
            askedThisSession += 1
            AiUsage.record(uid)
            // إجابة فاضية أو من غير مصدر بتتقال صريحة: «مش لاقي ده في المصادر».
            // An empty answer, or one with no source behind it, is said plainly: not found in the sources.
            val text = when {
                grounded.sources.isEmpty() -> AiPrompt.NOT_FOUND
                answer.isBlank() -> AiPrompt.NOT_FOUND
                else -> answer
            }
            uiState.turns = uiState.turns + AiTurn(fromUser = false, text = text)
            uiState.busy = false
            uiState.status = if (grounded.sources.isEmpty()) {
                getString(R.string.ai_no_source)
            } else {
                getString(R.string.ai_sources, grounded.sources.joinToString("؛ "))
            }
            AccessibilityHelper.announce(this@AiChatActivity, text)
        }
    }

    /** مُعرّف الكلام بيرجّع نص، والنص بيملا الحقل. / The recogniser returns words; the words fill the field. */
    private val micVoice = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (r.resultCode == android.app.Activity.RESULT_OK && said.isNotEmpty()) {
            uiState.input = said
            AccessibilityHelper.announce(this, said)
        } else if (r.resultCode == android.app.Activity.RESULT_OK) {
            uiState.status = getString(R.string.smart_voice_empty)
        }
    }

    private val micPermission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) launchMic() else uiState.status = getString(R.string.voice_permission_denied)
    }

    private fun launchMic() {
        val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, getString(R.string.smart_voice_prompt))
        try { micVoice.launch(i) } catch (e: Exception) { uiState.status = getString(R.string.smart_voice_unavailable) }
    }

    private inner class Actions : AiChatActions {
        override fun onInputChange(text: String) { uiState.input = text }

        override fun onSend() = send()

        /** الميكروفون: إذن، وبعده مُعرّف الكلام العربي، والكلام بيملا الحقل من غير إرسال. */
        /** The mic: permission first, then the Arabic recogniser; the words fill the field and never send. */
        override fun onMic() {
            if (!com.maat.legal.util.MicPermission.granted(this@AiChatActivity)) {
                micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                return
            }
            launchMic()
        }

        override fun onClear() {
            uiState.turns = emptyList()
            uiState.status = ""
            uiState.input = ""
            AccessibilityHelper.announce(this@AiChatActivity, getString(R.string.ai_cleared))
        }
    }
}
