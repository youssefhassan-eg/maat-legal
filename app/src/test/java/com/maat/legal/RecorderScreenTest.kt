package com.maat.legal

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maat.legal.lessons.FirebaseSubmissionBackend
import com.maat.legal.lessons.SignedInUser
import com.maat.legal.lessons.SubmissionService
import com.maat.legal.record.RecordingStore as Store
import com.maat.legal.ui.RecorderActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * شاشة التسجيل: إشعار المسح بعد ثلاثين يوم بيتقري قبل زر التسجيل، وزر التسجيل بيطلب الميكروفون
 * الأول قبل أي حاجة تانية.
 *
 * The recorder screen: the thirty-day deletion notice is read before the start button, and the start
 * button asks for the microphone before anything else happens.
 *
 * الشاشة كومبوز، فالحالة اللي بتتفتح بيها بتتظبط قبل ما الـrule يفتح النشاط، والقراءة والضغط
 * بيتموا من شجرة الكومبوز.
 * The screen is Compose, so the state it opens in is set before the rule launches the activity, and
 * reads and presses go through the Compose tree.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RecorderScreenTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val teacher = SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
    private val fake = FakeBackend(teacher)

    init {
        val c = ApplicationProvider.getApplicationContext<Context>()
        c.getSharedPreferences("maat_account", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        SubmissionService.backend = fake
    }

    /**
     * الملف المقطوع بيتعمل قبل ما الـrule تفتح النشاط: الشاشة بتقراه في `onCreate`، فلو اتأخر
     * الكارت مش هيظهر خالص.
     *
     * The interrupted file is created before the rule launches the activity: the screen reads it in
     * `onCreate`, so created later the card never shows at all.
     */
    private val interruptedStart = System.currentTimeMillis() - 90_000L
    private val interruptedFile: java.io.File by lazy {
        Store.newFile(ctx, interruptedStart).apply {
            writeBytes(ByteArray(4096))
            setLastModified(interruptedStart + 90_000L)
        }
    }

    init { interruptedFile }

    /**
     * كل الكلام اللي العنصر بيقوله لقارئ الشاشة: النص والوصف الصوتي، اللي موجود منهم.
     * الكارت مش لازم يكون فيه وصف صوتي، فمابنفترضش إنه موجود.
     *
     * All the words a node says to a screen reader: its text and its content description, whichever
     * of them exists. A card need not carry a content description, so nothing here assumes one.
     */
    private fun spokenText(node: SemanticsNode): String =
        listOfNotNull(
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
        ).filter { it.isNotBlank() }.joinToString(" ")

    @get:org.junit.Rule val compose = createAndroidComposeRule<RecorderActivity>()

    @org.junit.Before fun noModelDownload() {
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ التست مابيلمسش الشبكة.
        // The model downloads on the real screen only; a test never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
    }

    @After fun tearDown() {
        com.maat.legal.record.DenoiseModel.downloadOverride = null
        RecorderActivity.factory = null
        RecorderActivity.skipPermission = false
        SubmissionService.backend = FirebaseSubmissionBackend()
        Store.dir(ctx).listFiles()?.forEach { it.delete() }
    }

    @Test fun theExpiryIsSaidAloudOnTheRecorderBeforeTheStartButton() {
        assertFalse("a teacher opens the recorder", compose.activity.isFinishing)
        val notice = compose.onNodeWithTag("rec_retention").fetchSemanticsNode()
        val said = spokenText(notice)
        assertTrue(said, said.contains("ثلاثين يومًا"))

        // الترتيب معناه إنه بيتقري قبل زر التسجيل، مش بعده.
        // The order is what makes it heard before the start button, not after it.
        val start = compose.onNodeWithTag("rec_start").fetchSemanticsNode()
        assertTrue(
            "notice y ${notice.positionInRoot.y}, start y ${start.positionInRoot.y}",
            notice.positionInRoot.y < start.positionInRoot.y
        )
    }

    /** سطر الحالة بيتقري لوحده كل ما يتغير، وده اللي بيخلي قارئ الشاشة ينطق الحالة الجديدة. */
    /**
     * تسجيل اتقطع: الكارت بيظهر بمدة وتاريخ بالكلام، وزرارين واضحين، ومساحة لمس ٤٨dp على الأقل،
     * والمسح بيسأل تأكيد قبل ما يمسح.
     *
     * An interrupted recording: the card shows the length and the date in words, two clear buttons,
     * at least 48dp of touch, and deleting asks for confirmation first.
     */
    @Test fun anInterruptedRecordingIsShownAndDeletingItAsksFirst() {
        val tmp = interruptedFile

        val line = compose.onNodeWithTag("rec_interrupted_line").fetchSemanticsNode()
        val said = spokenText(line)
        assertTrue("السطر بيقول المدة: " + said, said.contains("دقيقة") || said.contains("ثانية"))

        // التاريخ بالكلام مش رقم خام: اسم الشهر بالعربي موجود، ومفيش طابع زمني في السطر. صياغة
        // التاريخ في النشاط (`DateFormat.getDateInstance(LONG, ar-EG)`) مالهاش أي تغطية غير السطر ده.
        // The date is said in words, not as a raw number: the Arabic month name is there and no
        // epoch stamp leaks in. The activity's own date formatting has no other coverage than this line.
        val month = java.text.SimpleDateFormat("MMMM", java.util.Locale("ar", "EG"))
            .format(java.util.Date(interruptedStart))
        assertTrue("السطر بيقول التاريخ بالكلام: " + said, said.contains(month))
        assertFalse("السطر فيه رقم خام: " + said, said.contains(interruptedStart.toString()))

        // كل زرار ليه اسم، والأسماء مختلفة، عشان قارئ الشاشة مايقولش نفس الكلمة للزرارين.
        // Each button has a name and the names differ, so a screen reader never says the same word twice.
        val play = spokenText(compose.onNodeWithTag("rec_interrupted_play").fetchSemanticsNode())
        val discard = spokenText(compose.onNodeWithTag("rec_interrupted_discard").fetchSemanticsNode())
        assertTrue("زرار التشغيل ليه اسم: '$play'", play.isNotBlank())
        assertTrue("زرار المسح ليه اسم: '$discard'", discard.isNotBlank())
        assertTrue("الزرارين أسماؤهم مختلفة: '$play' / '$discard'", play != discard)

        // مساحة اللمس والإتاحة بتتأكد في `AccessibilityGateTest`؛ هنا السلوك بس.
        // Touch size and accessibility are asserted in AccessibilityGateTest; this is behaviour only.
        compose.onNodeWithTag("rec_interrupted_discard").performClick()
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertTrue("الملف لسه موجود قبل التأكيد", tmp.exists())
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        assertFalse("الملف اتمسح بعد التأكيد", tmp.exists())
    }

    /**
     * زرار التشغيل بيعرض الصوت، ومابيمسحش ومابيشيلش الكارت: التسجيل مايضيعش من ضغطة فضول.
     * Play plays the audio; it never deletes it and never takes the card away, so a curious press
     * cannot lose the recording.
     */
    @Test fun playingTheInterruptedRecordingNeverDeletesIt() {
        val tmp = interruptedFile
        compose.onNodeWithTag("rec_interrupted_play").performClick()
        compose.waitForIdle()
        assertTrue("الملف لسه موجود بعد التشغيل", tmp.exists())
        compose.onNodeWithTag("rec_interrupted_line").fetchSemanticsNode()
        assertFalse(
            "التسجيل اتحوّل لمحفوظ من غير قرار المستخدم",
            Store.list(ctx).any { it.startedAt == interruptedStart }
        )
    }

    /**
     * قفل الشاشة من غير اختيار = حفظ: الصوت بيرجع في القايمة، والملف المؤقت بيمشي.
     * Closing the screen without a choice keeps the recording: it comes back in the list and the
     * "_tmp" file is gone.
     */
    @Test fun closingTheScreenWithoutAChoiceKeepsTheInterruptedRecording() {
        val tmp = interruptedFile
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse("الملف المؤقت لسه مكانه بعد الحفظ", tmp.exists())
        assertTrue(
            "التسجيل مالاقاش طريقه للقايمة",
            Store.list(ctx).any { it.startedAt == interruptedStart }
        )
    }

    @Test fun theStatusLineIsAnnouncedWhenItChanges() {
        val node = compose.onNodeWithTag("rec_status").fetchSemanticsNode()
        assertEquals(
            androidx.compose.ui.semantics.LiveRegionMode.Polite,
            node.config[SemanticsProperties.LiveRegion]
        )
    }

    @Test fun theRecorderAlsoAsksBeforeItOpensTheMicrophone() {
        compose.onNodeWithTag("rec_start").performClick()
        assertEquals(ctx.getString(R.string.rec_need_permission), compose.activity.uiState.status)
        // أول حاجة بتفتح هي طلب الإذن من النظام، مش إعدادات التطبيق.
        // The first thing that opens is the system's permission request, not the app's settings.
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(compose.activity).nextStartedActivity?.action)
    }
}
