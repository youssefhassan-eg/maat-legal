package com.maat.legal

import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.TeacherCard
import com.maat.legal.ui.TeachersViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الـViewModel هو اللي بيقرا ويفلتر ويحفظ، فالحالات دي بتتفحص من غير شاشة: نفس الحساب مايظهرش،
 * والترتيب بالاسم، وفشل القراءة بيحمل كوده، ومفيش حساب معناه شاشة مقفولة.
 *
 * The ViewModel is what reads, filters and keeps, so these cases are checked without a screen: the
 * viewer's own account never shows, the order is by name, a failed read carries its code, and no
 * account means a closed screen.
 */
class TeachersViewModelTest {

    private val me = SignedInUser("s1", "student@example.com", "يوسف")

    private fun viewModel(
        user: SignedInUser?,
        cards: List<TeacherCard> = emptyList(),
        failure: Throwable? = null
    ): TeachersViewModel {
        val fake = TeachersFake(user)
        fake.cards = cards
        fake.failure = failure
        return TeachersViewModel(fake)
    }

    @Test fun theViewersOwnCardIsDroppedAndTheRestIsByName() {
        val vm = viewModel(
            me,
            listOf(
                TeacherCard("t2", "د. مريم", "اقتصاد"),
                TeacherCard("s1", "يوسف", "حقوق"),
                TeacherCard("t1", "أ. أحمد", "حقوق"),
                TeacherCard("", "بلا معرّف", "")
            )
        )

        val state = vm.state.value
        assertFalse("القراءة خلصت / the read finished", state.loading)
        assertNull("مفيش فشل / no failure", state.failure)
        assertEquals(listOf("t1", "t2"), state.cards.map { it.uid })
    }

    @Test fun aFailedReadKeepsItsCode() {
        val vm = viewModel(me, failure = IllegalStateException("PERMISSION_DENIED"))

        val state = vm.state.value
        assertEquals("PERMISSION_DENIED", state.failure)
        assertTrue("مفيش قايمة وقت الفشل / no list on a failure", state.cards.isEmpty())
    }

    @Test fun noAccountMeansSignedOut() {
        val vm = viewModel(null)

        assertTrue(vm.state.value.signedOut)
        assertFalse(vm.state.value.loading)
    }
}
