package com.maat.legal

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.lessons.Accounts
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.record.RecordingStore
import com.maat.legal.ui.RecorderActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * التسجيلات بتتمسح بعد ثلاثين يوم من تاريخ التسجيل، والمستخدم لازم يعرف ده قبل ما يسجل.
 * A lecture recording is deleted thirty days after it was recorded, and the user is told so
 * before recording, not after.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RecordingRetentionTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
    private val day = 24L * 60L * 60L * 1000L

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        RecorderActivity.factory = null
        RecorderActivity.skipPermission = false
        SubmissionService.backend = com.maat.legal.lessons.FirebaseSubmissionBackend()
        RecordingStore.dir(ctx).listFiles()?.forEach { it.delete() }
    }

    private fun recording(startedAt: Long): File =
        File(RecordingStore.dir(ctx), "rec_${startedAt}_60.m4a").also { it.writeBytes(ByteArray(8)) }

    @Test fun aRecordingOlderThanThirtyDaysIsDeletedAndANewerOneIsKept() {
        val now = 1_800_000_000_000L
        val old = recording(now - 31 * day)
        val fresh = recording(now - 29 * day)

        val removed = RecordingStore.pruneExpired(ctx, now)

        assertEquals(1, removed)
        assertFalse("a thirty-one day old recording must be gone", old.exists())
        assertTrue("a twenty-nine day old recording must stay", fresh.exists())
    }

    @Test fun exactlyThirtyDaysIsTheBoundary() {
        val now = 1_800_000_000_000L
        val atThirty = recording(now - 30 * day)
        val justUnder = recording(now - 30 * day + 60_000L)

        RecordingStore.pruneExpired(ctx, now)

        assertFalse("thirty days exactly is the end of the month", atThirty.exists())
        assertTrue("a minute short of thirty days is still inside the month", justUnder.exists())
    }

}
