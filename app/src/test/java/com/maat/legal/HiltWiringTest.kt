package com.maat.legal

import com.maat.legal.di.BackendModule
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SubmissionService
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * الربط بـHilt بيسلّم نفس الكائن اللي التطبيق شغال عليه، مش نسخة تانية. لو الميثود دي رجّعت
 * حاجة غير اللي في [SubmissionService]، الشاشات هتقرا من مكان والتستات هتستبدل مكان تاني.
 *
 * The Hilt wiring hands out the same object the app runs on, not a second one. If this returned
 * anything but what [SubmissionService] holds, the screens would read from one place while the
 * tests swapped another.
 */
class HiltWiringTest {

    @After fun tearDown() {
        SubmissionService.backend = FirebaseSubmissionBackend()
    }

    @Test fun theGraphHandsOutTheSameBackendTheAppUses() {
        val swapped = FirebaseSubmissionBackend()
        SubmissionService.backend = swapped

        assertSame(swapped, BackendModule.submissionBackend())
    }
}
