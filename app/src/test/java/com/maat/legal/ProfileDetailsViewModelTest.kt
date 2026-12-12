package com.maat.legal

import com.maat.legal.lessons.AccountState
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.ui.ProfileDetailsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * قراءة تفاصيل الملف: المستند بيوصل في الحالة، وفشل القراءة بيسيب التفاصيل فاضية بدل ما يرمي،
 * وبريد الحساب بيفضل معاه عشان السطر مايفضلش فاضي لو المستند مالوش بريد.
 *
 * Reading the profile details: the document lands in the state, a failed read leaves the details
 * empty instead of throwing, and the account's address stays with it so the line is not blank when
 * the document carries none.
 */
class ProfileDetailsViewModelTest {

    private val me = SignedInUser("s1", "student@example.com", "يوسف")

    private class DetailsFake(user: SignedInUser?) : FakeBackend(user) {
        var result: Result<AccountState> = Result.failure(IllegalStateException("NO_DOC"))
        override fun fetchAccount(user: SignedInUser, done: (Result<AccountState>) -> Unit) = done(result)
    }

    @Test fun theAccountsAddressStaysWithTheState() {
        val vm = ProfileDetailsViewModel(DetailsFake(me))

        vm.load(me)

        assertFalse(vm.state.value.loading)
        assertEquals(me.email, vm.state.value.fallbackEmail)
    }

    @Test fun aFailedReadLeavesTheDetailsEmpty() {
        val fake = DetailsFake(me)
        fake.result = Result.failure(IllegalStateException("PERMISSION_DENIED"))
        val vm = ProfileDetailsViewModel(fake)

        vm.load(me)

        assertFalse(vm.state.value.loading)
        assertNull(vm.state.value.account)
    }
}
