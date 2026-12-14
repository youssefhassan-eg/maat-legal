package com.maat.legal.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.maat.legal.R
import com.maat.legal.calls.CallAdded
import com.maat.legal.calls.CallApi
import com.maat.legal.calls.CallFailure
import com.maat.legal.lessons.PeopleDirectory
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.ui.compose.AddPersonUi
import com.maat.legal.ui.compose.CallAddActions
import com.maat.legal.ui.compose.CallAddScreen
import com.maat.legal.ui.compose.CallAddUiState
import com.maat.legal.util.AppExecutors
import kotlinx.coroutines.launch

/**
 * شاشة «إضافة شخص»: قايمة الحسابات اللي ممكن تتضاف للمكالمة الشغالة، بالبحث بالاسم، واللي في
 * المكالمة أصلًا مش ظاهر فيها. الاسم بس هو اللي بيبان، زي قسم التواصل.
 *
 * الاختيار بينادي `/call/add` على الـWorker، وهو اللي بيقرر: السقف، والصلاحية، واللي مشغول، واللي
 * جهازه مش مسجل. كل فشل بيتقال بنصه المعتمد، والسطر بيتعلن لوحده.
 *
 * الشاشة بترجع `RESULT_OK` لما الطلب ينجح، وشاشة المكالمة هي اللي بتقول إن الإضافة اتبعتت.
 *
 * The "add a person" screen: the accounts that can be added to the running call, searched by name,
 * with whoever is already in the call left out. Only the name shows, like the contact section.
 *
 * A pick calls /call/add on the Worker, which decides: the cap, the permission, who is busy and whose
 * phone is not registered. Every failure is said in its approved line, and the line is announced on
 * its own.
 *
 * The screen returns RESULT_OK once the request works, and the call screen is what says the request
 * went.
 */
class CallAddActivity : BaseActivity() {

    internal lateinit var uiState: CallAddUiState
    internal lateinit var actions: CallAddActions

    /** الاختبار بيحط الحساب هنا بدل حساب فايربيز. / Tests put the account here instead of Firebase. */
    @Volatile
    internal var userOverride: SignedInUser? = null

    /** الاختبار بيحط بديل هنا بدل الشبكة. / Tests put a stand-in here instead of the network. */
    @Volatile
    internal var addOverride: ((String) -> Result<CallAdded>)? = null

    /** كل اللي ممكن يتضاف، قبل البحث. / Everybody who can be added, before the search. */
    private var all: List<AddPersonUi> = emptyList()

    /** طلب ماشي دلوقتي؟ الدوسة التانية بتتسيب لحد ما الأول يخلص. */
    /** Is a request out? A second tap is ignored until the first settles. */
    private var busy = false

    private var callId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.call_add_title)
        callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty().trim()
        val skip = intent?.getStringArrayListExtra(EXTRA_SKIP_UIDS).orEmpty().toSet()
        uiState = CallAddUiState(
            searchHint = getString(R.string.msg_search_hint),
            emptyLine = getString(R.string.call_add_empty)
        )
        actions = Actions()
        setScreenContent { CallAddScreen(uiState, actions) }
        if (callId.isEmpty()) {
            uiState.status = getString(R.string.call_add_failed, getString(R.string.call_someone), "bad_request")
            return
        }
        val user = userOverride ?: SubmissionService.backend.currentUser()
        // من غير حساب مفيش قايمة، والسطر المعتمد بيقول إن مفيش حد يتضاف.
        // With no account there is no list, and the approved line says there is nobody to add.
        if (user == null) return
        // نفس دليل قسم التواصل، ومن غير اللي في المكالمة أصلًا.
        // The same directory the contact section uses, minus whoever is already in the call.
        lifecycleScope.launch {
            val result = PeopleDirectory.load(user)
            if (isFinishing || isDestroyed) return@launch
            all = result.getOrDefault(emptyList())
                .filter { it.uid != user.uid && it.uid !in skip }
                .map { AddPersonUi(it.uid, it.name.ifBlank { it.email }) }
            show(uiState.search)
        }
    }

    /** القايمة بعد البحث: بالاسم، ومن غير قراءة تانية للسحابة. / The list after the search: by name, no second read. */
    private fun show(query: String) {
        val q = query.trim()
        uiState.people = if (q.isEmpty()) all else all.filter { it.name.contains(q, true) }
    }

    /**
     * اختيار واحد: الطلب على الـWorker، وكل فشل بنصه. الطلب بيتمشي على خيط الشبكة والنتيجة بترجع
     * للخيط الرئيسي.
     *
     * A pick: the request goes to the Worker, and every failure comes with its line. The request runs
     * on the network thread and the result comes back on the main thread.
     */
    internal fun add(uid: String) {
        if (busy || uid.isBlank() || callId.isBlank()) return
        val name = all.firstOrNull { it.uid == uid }?.name ?: getString(R.string.call_someone)
        busy = true
        uiState.status = ""
        val standIn = addOverride
        if (standIn != null) {
            AppExecutors.main { finishAdd(standIn(uid), name) }
            return
        }
        CallApi.addWithAccount(callId, uid) { result ->
            AppExecutors.main { finishAdd(result, name) }
        }
    }

    private fun finishAdd(result: Result<CallAdded>, name: String) {
        if (isFinishing || isDestroyed) return
        busy = false
        result.fold(
            onSuccess = {
                // نجحت: شاشة المكالمة هي اللي بتقول إن الإضافة اتبعتت، فمفيش سطر بيتوه هنا.
                // It worked: the call screen is what says the request went, so no line is lost here.
                setResult(Activity.RESULT_OK)
                finish()
            },
            onFailure = { error ->
                val failure = if (error is CallFailure) error else CallApi.classify(error)
                uiState.status = when (failure.code) {
                    "full" -> getString(R.string.call_add_full)
                    "conflict" -> getString(R.string.call_add_busy, name)
                    "callee_unreachable" -> getString(R.string.call_add_unreachable, name)
                    // جهاز الشخص متسجل على مشروع تاني: ده مش «مش متاح»، وليه سطره اللي بيقول السبب.
                    // The person's phone is registered on another project: that is not "unreachable",
                    // and it has its own line naming the reason.
                    "callee_push_mismatch" -> getString(R.string.call_add_push_mismatch, name)
                    else -> getString(R.string.call_add_failed, name, failure.code)
                }
            }
        )
    }

    private inner class Actions : CallAddActions {
        override fun onSearchChange(text: String) {
            uiState.search = text
            show(text)
        }

        override fun onPick(uid: String) = add(uid)
    }

    companion object {
        /** المكالمة اللي بيتضاف لها. / The call somebody is being added to. */
        const val EXTRA_CALL_ID = "callId"

        /** اللي في المكالمة دلوقتي، عشان ما يظهروش في القايمة. / Who is in the call now, so they are not listed. */
        const val EXTRA_SKIP_UIDS = "skipUids"

        /** شاشة الإضافة لمكالمة، ومن غير اللي فيها. / The add screen for a call, minus who is in it. */
        fun intent(context: Context, callId: String, skipUids: List<String>): Intent =
            Intent(context, CallAddActivity::class.java)
                .putExtra(EXTRA_CALL_ID, callId)
                .putStringArrayListExtra(EXTRA_SKIP_UIDS, ArrayList(skipUids))
    }
}
