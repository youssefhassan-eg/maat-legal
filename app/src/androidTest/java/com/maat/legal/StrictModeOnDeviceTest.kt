package com.maat.legal

import android.os.StrictMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Collections
import java.util.concurrent.Executor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * إثبات StrictMode على جهاز: المسار الحرج (فتح التطبيق ثم بحث) مابيعملش قراية ولا كتابة على الخيط
 * الرئيسي، ومفيش Activity اتسابت معلّقة. البوابة بتتقاس على الجهاز مش في الاختبارات المحلية، لأن
 * اعتراض القراية والكتابة (`BlockGuard`) مش موجود في بيئة الاختبارات المحلية أصلًا.
 *
 * StrictMode proven on a device: the critical path (opening the app, then a search) does no read or
 * write on the main thread, and no Activity is left behind. It is measured on the device rather than
 * in the local unit tests, because the disk read and write interception (`BlockGuard`) does not exist
 * in the local test environment at all.
 *
 * الاختبار بيبدأ بفحص ذاتي: بيكتب ملف عن قصد على الخيط الرئيسي ولازم المستمع يستقبله. لو المستمع
 * مابيستقبلش حاجة، الاختبار بيفشل بصوت عالي بدل ما يعدّي وهو بيقيس صفر مخالفات من غير ما يشوف حاجة.
 * The test starts with a self-check: it deliberately writes a file on the main thread and the listener
 * must receive it. If the listener receives nothing, the test fails loudly instead of passing while
 * measuring zero violations without having seen anything.
 *
 * `penaltyListener` اتضاف في API 28، والأقل منه بيتخطى بدل ما يعدّي فاضي.
 * `penaltyListener` arrived in API 28, and anything below it is skipped rather than passing empty.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 28)
class StrictModeOnDeviceTest {

    /** مخالفات الخيط الرئيسي: دي اللي البوابة بتقيسها. / Main-thread violations: what the gate measures. */
    private val threadViolations = Collections.synchronizedList(ArrayList<String>())

    /** مخالفات سياسة الـVM: بتتطبع للمعلومة، ومش بوابة لأن وقت الجمع بيختلف من جهاز لجهاز. */
    private val vmViolations = Collections.synchronizedList(ArrayList<String>())

    /**
     * بيركّب المستمع قبل ما الشاشة تفتح، فالاعتراض بيغطي الإقلاع نفسه، وبعدها بيثبت إنه بيستقبل.
     * Installs the listener before the screen opens, so the interception covers the launch itself,
     * and then proves the listener receives.
     */
    private inner class Install : ExternalResource() {
        override fun before() {
            // تنفيذ مباشر: المخالفة بتوصل في نفس اللحظة اللي حصلت فيها، فمفيش انتظار ولا توقيت ضايع.
            // Direct execution: the violation arrives at the moment it happens, so nothing waits.
            val direct = Executor { it.run() }
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyListener(direct) { v -> threadViolations += describe(v.stackTrace) }
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectAll()
                    .penaltyListener(direct) { v -> vmViolations += v.javaClass.simpleName }
                    .build()
            )
            val probe = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "strictmode-selfcheck.txt")
            probe.writeText("x")
            assertTrue(
                "StrictMode مابيرسلش المخالفات على الجهاز ده، فالفحص ده مالوش معنى / " +
                    "the listener never received the deliberate write, so this check would prove nothing",
                threadViolations.isNotEmpty()
            )
            threadViolations.clear()
        }
    }

    private fun describe(stack: Array<StackTraceElement>): String =
        stack.take(8).joinToString("\n") { it.toString() }

    private val screen = createAndroidComposeRule<MainActivity>()

    // الترتيب مقصود: تسجيل الجولة، ثم المستمع، ثم الشاشة. الجولة الأول لأنها لازم تكون متسجّلة قبل
    // ما الرئيسية تفتح، والمستمع قبل الشاشة لأن أي عكس بيفوّت مخالفات الإقلاع.
    // The order is the point: the tour record, then the listener, then the screen. The tour first
    // because it has to be recorded before home opens, and the listener before the screen because
    // reversing them misses the launch.
    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(GuideSeenRule()).around(Install()).around(screen)

    /**
     * المسار اللي المستخدم بيمشيه أول ما يفتح: الإقلاع، وبحث بيكتب في الخانة ويدوس.
     * The path the reader walks first: launch, then a search typed in the box and pressed.
     */
    @Test
    fun theCriticalPathKeepsIoOffTheMainThread() {
        val box = screen.onNodeWithTag("home_search_field")
        box.performClick()
        box.performTextReplacement("قانون")
        screen.onNodeWithTag("home_search_icon").performClick()
        // الفهرس بيتبني من المحتوى اللي في الأصول، فالمهلة دي للفهرس مش للشبكة.
        // The index is built from the bundled content, so this wait is for the index, not the network.
        screen.waitUntil(timeoutMillis = 120_000) { screen.activity.rows.isNotEmpty() }
        screen.waitForIdle()
        if (vmViolations.isNotEmpty()) {
            println("StrictMode VM notes (informational):\n" + vmViolations.joinToString("\n---\n"))
        }
        assertTrue(
            "StrictMode سجّل قراية أو كتابة على الخيط الرئيسي في المسار الحرج / " +
                "StrictMode reported main-thread I/O on the critical path:\n" +
                threadViolations.joinToString("\n---\n"),
            threadViolations.isEmpty()
        )
    }
}
