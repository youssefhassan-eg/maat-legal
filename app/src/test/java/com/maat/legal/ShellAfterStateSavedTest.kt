package com.maat.legal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.util.AppExecutors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * أول فتحة بتجهّز المحتوى في الخلفية وبتفتح الشل على الخيط الرئيسي. لو المستخدم خرج من التطبيق
 * والمحتوى لسه بيجهّز، الكوميت كان بيحصل بعد ما الحالة اتحفظت، وده بيرمي `IllegalStateException`
 * وبيوقّع العملية كلها. الشل لازم يستنى لحد ما النشاط يرجع، وبعدها يفتح.
 *
 * The first launch prepares the content in the background and opens the shell on the main thread. If
 * the person leaves while the content is still being prepared, the commit used to happen after the
 * state was saved, which throws `IllegalStateException` and takes the whole process down. The shell
 * has to wait until the activity comes back, and open then.
 *
 * والاختبارات اللي تحت بتغطي اللي حوالين نفس العيب: إن الشل ما يتكررش، وإنه يفتح تاني بعد ما العملية
 * تموت وترجع، وإن التنقل بين الشاشات ما يكوميتش على حالة متحفظة.
 *
 * The tests below cover what sits around the same fault: the shell is never attached twice, it opens
 * again after the process dies and comes back, and moving between screens never commits on a saved
 * state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ShellAfterStateSavedTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private val shellTags = listOf("search", "memo", "cases", "lessons", "favorites", "defs")

    private fun settle() {
        AppExecutors.drain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun theShellWaitsForTheActivityToComeBackInsteadOfCommittingAfterTheStateIsSaved() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val controller = Robolectric
            .buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java))
            .create()
        val activity = controller.get()

        // المستخدم خرج من التطبيق والمحتوى لسه بيجهّز: الحالة اتحفظت.
        // The person left the app while the content was still being prepared: the state is saved.
        controller.saveInstanceState(Bundle())
        settle()

        assertNull(
            "مفيش كوميت بعد ما الحالة اتحفظت / nothing is committed after the state was saved",
            activity.supportFragmentManager.findFragmentByTag("search")
        )

        // رجع للتطبيق: الشل بيتفتح دلوقتي.
        // Back in the app: the shell opens now.
        controller.start().resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull(
            "الشل اتفتح بعد الرجوع / the shell opens after the return",
            activity.supportFragmentManager.findFragmentByTag("search")
        )
    }

    @Test
    fun theShellIsAttachedOnceAndNeverTwice() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val controller = Robolectric
            .buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java))
            .setup()
        val activity = controller.get()
        settle()

        // الشل موجود من الفتحة الأولى، وطلب تاني (زي كولباك تجهيز وصل متأخر) ما بيضيفش نسخة تانية.
        // The shell is there from the first launch, and a second request (a late preparation callback)
        // adds no second copy.
        activity.attachShellWhenPossible(seedFailed = false)
        shadowOf(Looper.getMainLooper()).idle()

        val counts = shellTags.map { tag -> tag to activity.supportFragmentManager.fragments.count { it.tag == tag } }
        assertTrue("شاشة متكررة في الشل / a shell screen is there more than once: $counts", counts.all { it.second == 1 })
        assertTrue(
            "عدد شاشات الشل / shell screen count: ${activity.supportFragmentManager.fragments.size}",
            activity.supportFragmentManager.fragments.size >= shellTags.size
        )
    }

    @Test
    fun theShellOpensAfterTheProcessDiesAndTheActivityComesBack() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val saved = Bundle()
        val first = Robolectric
            .buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java))
            .create()
        // خرج وهو لسه بيفتح: الشل اتأجل.
        // Left while it was still opening: the shell is deferred.
        first.saveInstanceState(saved)
        settle()
        first.destroy()

        // العملية ماتت والموبايل رجّع النشاط بالحالة المحفوظة.
        // The process died and the phone brought the activity back with its saved state.
        val second = Robolectric
            .buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java))
            .create(saved)
        settle()
        second.start().resume()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull(
            "الشل فتح بعد الرجوع من الموت / the shell opens after coming back from death",
            second.get().supportFragmentManager.findFragmentByTag("search")
        )
    }

    @Test
    fun movingBetweenScreensOnASavedStateDoesNotCommit() {
        AssetJsonLoader(ctx).seedIfNeeded()
        val controller = Robolectric
            .buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java))
            .setup()
        val activity = controller.get()
        settle()
        val before = activity.current

        // الحالة اتحفظت، والتنقل بيتطلب: بيرجع من غير كوميت ومن غير استثناء.
        // The state is saved and a move is asked for: it returns with no commit and no exception.
        controller.saveInstanceState(Bundle())
        activity.select(2)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("الشاشة ما اتغيّرتش / the screen did not change", before, activity.current)
    }
}
