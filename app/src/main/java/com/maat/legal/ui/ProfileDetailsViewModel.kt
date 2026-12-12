package com.maat.legal.ui

import androidx.lifecycle.ViewModel
import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * اللي تفاصيل الملف الشخصي بتتقرا منه: مستند الحساب (الاسم والبريد والنوع وتاريخ الميلاد وكفيف أو
 * مبصر). مفيش نصوص هنا — الشاشة هي اللي بتسمّي القيم.
 *
 * What the profile details are read from: the account document (name, address, gender, birth date and
 * blind or sighted). No strings here — the screen names the values.
 */
data class ProfileDetailsState(
    /** القراءة لسه ماشية. / The read is still going. */
    val loading: Boolean = true,
    /** مستند الحساب، أو null لما القراءة تفشل أو المستند مش موجود. / The account document, or null. */
    val account: AccountState? = null,
    /** بريد صاحب الملف زي ما الحساب شايله، لما المستند ميلاقيش بريد. / The owner's address from the account, when the document carries none. */
    val fallbackEmail: String = ""
)

/**
 * صاحب قراءة تفاصيل الملف: قراءة واحدة للمستند، والنتيجة بتفضل معاه، فالرجوع من شاشة التعديل بيقرا
 * تاني لما الشاشة تطلب، ولفّ الشاشة مش بيقرا من نفسه.
 *
 * The owner of the profile details read: one read of the document, and the result stays with it, so
 * coming back from the edit screen reads again when the screen asks, and a rotation does not read on
 * its own.
 */
@HiltViewModel
class ProfileDetailsViewModel @Inject constructor(
    private val backend: SubmissionBackend
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileDetailsState())
    val state: StateFlow<ProfileDetailsState> = _state.asStateFlow()

    /** بيقرا مستند الحساب من الأول. / Reads the account document from the top. */
    fun load(user: SignedInUser) {
        _state.value = ProfileDetailsState(loading = true, account = _state.value.account, fallbackEmail = user.email)
        backend.fetchAccount(user) { result ->
            _state.value = ProfileDetailsState(
                loading = false,
                account = result.getOrNull(),
                fallbackEmail = user.email
            )
        }
    }
}
