package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.SubmissionBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * اللي إعدادات المستخدم في السحابة بترجّعه: الخريطة زي ما هي، أو null لو القراءة فشلت أو لسه مافيش.
 * مفيش نصوص ولا Context هنا — الشاشة هي اللي بتدمج الخريطة في إعداداتها.
 *
 * What the user's cloud settings come back with: the map as it is, or null when the read failed or
 * there is none. No strings and no Context here — the screen is what merges the map into its settings.
 */
data class SettingsCloudState(
    /** القراءة خلصت، نجحت أو فشلت. / The read finished, whether it worked or not. */
    val loaded: Boolean = false,
    /** إعدادات السحابة، أو null. / The cloud settings, or null. */
    val map: Map<String, Any>? = null
)

/**
 * صاحب قراءة وكتابة إعدادات السحابة: السحب مرة عند فتح الشاشة، والرفع بعد أي حفظ محلي. الشاشة
 * بتقرر إمتى تسحب وإمتى ترفع، والـViewModel بيعمل النداء وبيحفظ اللي رجع.
 *
 * The owner of the cloud settings read and write: the pull once when the screen opens, and the push
 * after any local save. The screen decides when to pull and when to push, and the ViewModel makes
 * the call and keeps what came back.
 */
@HiltViewModel
class SettingsCloudViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsCloudState())
    val state: StateFlow<SettingsCloudState> = _state.asStateFlow()

    /**
     * بيسحب إعدادات المستخدم من السحابة. الشاشة بتسلّم الباك إند اللي التطبيق شغال عليه دلوقتي، لأن
     * اللي اتقدم للـViewModel وقت إنشائه بيفضل هو هو طول عمر الشاشة حتى لو التطبيق بدّل الباك إند
     * بعد كده، وساعتها القراءة بتروح لمكان تاني.
     *
     * Pulls the user's settings from the cloud. The screen hands in the backend the app is running on
     * right now, because the one injected when the ViewModel was created stays the same for the
     * screen's whole life even if the app swaps the backend afterwards, and the read then goes
     * somewhere else.
     */
    fun pull(backend: SubmissionBackend = this.backend) {
        val user = backend.currentUser() ?: return
        backend.getUserSettings(user) { result ->
            _state.value = SettingsCloudState(loaded = true, map = result.getOrNull())
        }
    }

    /**
     * بيرفع الإعدادات لمستند المستخدم. فشل الرفع مش بيرجع للمستخدم: الحفظ المحلي حصل خلاص،
     * والسطر اللي على الشاشة بيقول إن التغييرات اتحفظت.
     *
     * Pushes the settings to the user's document. A failed push does not reach the user: the local
     * save already happened, and the line on the screen says the changes were saved.
     */
    fun push(values: Map<String, Any>, backend: SubmissionBackend = this.backend) {
        val user = backend.currentUser() ?: return
        backend.saveUserSettings(user, values) { }
    }
}
