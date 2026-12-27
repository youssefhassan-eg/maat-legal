package com.maat.legal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.util.AppExecutors
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class ShellAfterStateSavedTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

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
        AppExecutors.drain()
        shadowOf(Looper.getMainLooper()).idle()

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
}
