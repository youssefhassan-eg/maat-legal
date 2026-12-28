package com.maat.legal

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.util.toArabicDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The TalkBack gate every Compose screen has to pass, checked from the screen's own semantics
 * tree rather than from the picture: what a screen reader would actually say, in order.
 *
 * The checks are the ones a person would make by hand: nothing you can press is nameless, the
 * same name is not spoken twice in a row, the screen says what it is with a real heading, and a
 * state the person must know (a law not in force, no results, a source that is not available) is
 * spoken as part of the thing it belongs to.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class TalkBackTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
    }
    @get:Rule val compose = createEmptyComposeRule()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun seed() = AssetJsonLoader(ctx).seedIfNeeded()

    /** Everything a screen reader would say on this screen, in reading order, one line per node. */
    private fun dump(name: String): List<NodeLine> {
        val out = ArrayList<NodeLine>()
        fun walk(n: SemanticsNode) {
            val cfg = n.config
            val text = cfg.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val desc = cfg.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            val clickable = cfg.getOrNull(SemanticsActions.OnClick) != null
            val heading = cfg.getOrNull(SemanticsProperties.Heading) != null
            val stateDesc = cfg.getOrNull(SemanticsProperties.StateDescription).orEmpty()
            val role = cfg.getOrNull(SemanticsProperties.Role)?.toString().orEmpty()
            if (text.isNotBlank() || desc.isNotBlank() || stateDesc.isNotBlank()) {
                // A content description wins: when it is set, that is the name the reader hears
                // instead of the visible words, which is how a screen can rename a button.
                out += NodeLine(desc.ifBlank { text }, clickable, heading, stateDesc, role)
            }
            n.children.forEach(::walk)
        }
        compose.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree =false).fetchSemanticsNodes()
            .forEach(::walk)
        java.io.File("/tmp/talkback_$name.txt").writeText(
            out.joinToString("\n") { line ->
                (if (line.clickable) "[button] " else if (line.heading) "[heading] " else "") +
                    line.name + (if (line.state.isNotBlank()) " {state: ${line.state}}" else "")
            }
        )
        return out
    }

    /** The XML part of the screen (screen bar, count, search box), read the way the reader gets it. */
    private fun viewLines(activity: android.app.Activity?): List<NodeLine> {
        if (activity == null) return emptyList()
        val out = ArrayList<NodeLine>()
        fun walk(v: android.view.View) {
            // Only what is actually on screen: the tabs keep their other screens alive in the
            // same window, and a screen reader never reaches a page the person is not on.
            if (v !== activity.window.decorView && !v.isShown) return
            val desc = v.contentDescription?.toString().orEmpty()
            val text = (v as? android.widget.TextView)?.text?.toString().orEmpty()
            val name = desc.ifBlank { text }
            if (name.isNotBlank()) {
                out += NodeLine(
                    name = name,
                    clickable = v.isClickable,
                    heading = androidx.core.view.ViewCompat.isAccessibilityHeading(v),
                    state = "",
                    role = v.javaClass.simpleName
                )
                // A view that carries its own description speaks for its children: the row is one
                // stop for the reader, so the children are not read again here.
                if (desc.isNotBlank()) return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private data class NodeLine(val name: String, val clickable: Boolean, val heading:Boolean, val state: String, val role: String)

    /**
     * The gate. Returns the problems found so a screen can be reported pass or fail by name.
     *
     * [barIsTheHeading] is for a screen whose whole title lives in the top bar: there its only
     * heading is the bar's, and that is the title it announces.
     */
    private fun audit(
        name: String,
        mustSay: List<String> = emptyList(),
        activity:android.app.Activity? = null,
        barIsTheHeading: Boolean = false
    ): List<String> {
        val lines = dump(name) + viewLines(activity)
        // The dump is the whole screen as the reader gets it, XML chrome included.
        java.io.File("/tmp/talkback_$name.txt").writeText(
            lines.joinToString("\n") { l ->
                (if (l.clickable) "[button] " else if (l.heading) "[heading] " else "") +l.name
            }
        )
        val problems = ArrayList<String>()
        lines.filter { it.clickable && it.name.isBlank() }.forEach { problems += "عنصر قابل للنقر بدون اسم" }
        val spoken = lines.map { it.name.trim() }
        // One way back per screen: the top bar's arrow. A second back or close control at the
        // bottom of the same screen is the same thing twice for someone who hears it.
        // Only a control counts: a sentence that happens to mention الرجوع إلى الجريدة is text,
        // not a way out of the screen.
        val waysBack = lines.count { it.clickable && (it.name.contains("رجوع") ||
it.name.startsWith("إغلاق")) }
        if (waysBack > 1) problems += "أكثر من طريقة للرجوع في نفس الشاشة: $waysBack"
        spoken.zipWithNext().forEach { (a, b) -> if (a == b && a.isNotBlank()) problems +="اسم متكرر مرتين ورا بعض: $a" }
        // الشريط العلوي بيرسم عنوان الشاشة كعنوان في كل الشاشات، فلو الفحص بيعدّه كل شاشة محتواها
        // مالهوش عنوان بتعدّي. العنوان بيتحسب بس لما يبقى غير عنوان الشريط.
        // The top bar draws the screen's title as a heading on every screen, so counting it would let
        // a screen whose own content has no heading pass. A heading counts only when it is not the
        // bar's own title.
        val headings = lines.filter { it.heading }
        val barTitle = activity?.title?.toString()?.trim().orEmpty()
        val fromBar =
            if (barTitle.isEmpty()) 0 else headings.count { it.name.trim() == barTitle }.coerceAtMost(1)
        if (barIsTheHeading) {
            if (headings.isEmpty()) problems += "الشاشة مالهاش عنوان معّلَم كعنوان"
        } else if (headings.size - fromBar <= 0) {
            problems += "الشاشة مالهاش عنوان معّلَم كعنوان غير عنوان الشريط"
        }
        mustSay.forEach { want -> if (spoken.none { it.contains(want) }) problems += "ناقص:$want" }
        java.io.File("/tmp/talkback_${name}_result.txt").writeText(
            if (problems.isEmpty()) "PASS" else problems.joinToString("\n")
        )
        return problems
    }

    /** Opens a drawer row by its spoken label, the way a reader reaches the screen. */
    /**
     * بينتظر لحد ما الشرط يتحقق، وبيفشل بعد أقصى مدة. الانتظار بمدة ثابتة كان بيعدّي على أمل إن
     * الوقت كفاية، ولما الجهاز يبقى بطيء الشاشة بتتقرا قبل ما تجهز.
     *
     * Waits until the condition holds, and fails after a maximum. A fixed wait used to pass on the
     * hope that the time was enough, and on a slow machine the screen was read before it was ready.
     */
    private fun settleUntil(what: String, maxMs: Long = 6000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < end) {
            settle(100)
            if (condition()) return
        }
        assertTrue("الشرط ما اتحققش في $maxMs مللي: $what", condition())
    }

    private fun openMenuTab(a: android.app.Activity, label: String) {
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems)
        for (i in 0 until box.childCount) {
            val v = box.getChildAt(i)
            if (v.contentDescription?.toString()?.startsWith(label) == true) {
                v.performClick()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                return
            }
        }
        throw AssertionError("no menu row for $label")
    }

    @Test fun home() {
        seed()
        val home = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        assertEquals(emptyList<String>(), audit("home", activity = home))
    }

    @Test fun sectionsAndLaws() {
        seed()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        // the sections live in the encyclopedia tab
        openMenuTab(a, "الأقسام")
        settle(800)
        assertEquals(emptyList<String>(), audit("sections", mustSay = listOf("عدد الأقسام"), activity = a))
        val frag = a.supportFragmentManager.findFragmentByTag("search") as com.maat.legal.ui.SearchFragment
        assertTrue(frag.clickRowForTest("القانون الجنائي"))
        settle(800)
        assertEquals(emptyList<String>(), audit("laws", mustSay = listOf("عدد القوانين", "مادة بحسب ترقيم المصدر"), activity = a))
        // the new code, the one that has not come into force yet
        assertTrue(frag.clickRowForTest("الجديد"))
        settle(800)
        assertEquals(emptyList<String>(), audit("articles", mustSay = listOf("لم يبدأ سريانه"), activity = a))
    }

    /** بينتظر مدة مع تدوير الخيط الرئيسي، عشان الشغل اللي بره الخيط يرجع ويتنفذ. */
    /**
     * بينتظر الشغل اللي بيروح وييجي على خيوط تانية (قراية من القاعدة أو من الملفات) لحد ما يرجع
     * ويتنفذ على الخيط الرئيسي، وبعدها بيقدّم الساعة الوهمية بالمدة المطلوبة فكل اللي مستحق فيها
     * بيتنفذ على طول وبنفس النتيجة كل مرة، وبعدها بيستنى الشغل اللي قدّم الساعة جدوله (بحث مؤجل أو
     * قراية تانية). النوم على الوقت الحقيقي كان بيخلّي النتيجة تتغير مع سرعة الجهاز.
     *
     * Waits for the work that goes out to other threads (a database or a file read) to come back and
     * run on the main thread, then advances the virtual clock by the interval so everything due in it
     * runs at once and with the same result every time, then waits for the work the clock's advance
     * scheduled (a debounced search or another read). Sleeping on real time made the result depend on
     * how fast the machine is.
     */
    private fun settle(ms: Long) {
        repeat(2) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(ms))
        repeat(2) {
            com.maat.legal.util.AppExecutors.drain(1_000)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
    }

    @Test fun article() {
        seed()
        val art = com.maat.legal.data.Db.search(ctx)
            .searchArticles("1", "eg_labour_14_2025").first { it.articleNumber == "1" }
        val intent = Intent(ctx, com.maat.legal.ui.ArticleActivity::class.java)
            .putExtra("law_id", art.lawId).putExtra("article_number", art.articleNumber)
        val a = Robolectric.buildActivity(com.maat.legal.ui.ArticleActivity::class.java, intent).setup().get()
        // المادة بتتقرا بره الخيط الرئيسي، فبنستنى مع تدوير الخيط الرئيسي.
        // The article is read off the main thread, so we wait while idling the main looper.
        settle(1500)
        assertEquals(emptyList<String>(), audit("article", mustSay =listOf(art.bodyText.take(20)), activity = a))
    }

    @Test fun definitions() {
        seed()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        openMenuTab(a, "التعريفات")
        settle(1000)
        assertEquals(emptyList<String>(), audit("definitions", mustSay = listOf("عدد التعريفات"), activity = a))
    }

    @Test fun definitionDetail() {
        seed()
        val i = Intent(ctx, com.maat.legal.ui.DefinitionActivity::class.java)
            .putExtra("definition_id", "def-049")
        val a = Robolectric.buildActivity(com.maat.legal.ui.DefinitionActivity::class.java, i).setup().get()
        settle(800)
        assertEquals(emptyList<String>(), audit("definition_detail", activity = a))
    }

    @Test fun cases() {
        seed()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        openMenuTab(a, "السوابق القضائية")
        settle(1500)
        assertEquals(emptyList<String>(), audit("cases", mustSay = listOf("حكم"), activity =a))
    }

    @Test fun favorites() {
        seed()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        openMenuTab(a, "المحفوظات")
        // الشاشة بتجهز على الخيط الرئيسي، فبنستنى ظهور «المفضلة» نفسها بدل مدة ثابتة.
        // The screen fills in on the main thread, so we wait for "المفضلة" itself instead of a fixed wait.
        settleUntil("شاشة المحفوظات بتقول المفضلة") {
            // الشاشة كومبوز، فالكلام اللي قارئ الشاشة بيسمعه جاي من شجرة السيمانتكس مش من الـviews.
            // The screen is Compose, so what the reader hears comes from the semantics tree, not the views.
            dump("favorites_probe").any { it.name.contains("المفضلة") }
        }
        assertEquals(emptyList<String>(), audit("favorites", mustSay = listOf("المفضلة"), activity = a))
    }

    @Test fun memos() {
        seed()
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
        settle(1500)
        openMenuTab(a, "منشئ المذكرات")
        settle(1200)
        assertEquals(emptyList<String>(), audit("memos", activity = a))
    }

    @Test fun adminDashboard() {
        seed()
        val previous = com.maat.legal.lessons.SubmissionService.backend
        try {
            val fb = AdminFake(com.maat.legal.lessons.SignedInUser("adm", TEST_ADMIN_EMAIL))
            com.maat.legal.lessons.SubmissionService.backend = fb
            // الدور من مستند الصلاحية، فالكاش بياخده قبل فتح الشاشة.
            // The role comes from the permission document, so the cache takes it before the screen opens.
            com.maat.legal.lessons.Accounts.store(ctx, fb.user!!, com.maat.legal.lessons.AccountState(false, false, null, true))
            val a =Robolectric.buildActivity(com.maat.legal.ui.AdminActivity::class.java).setup().get()
            settle(1000)
            assertEquals(
                emptyList<String>(),
                audit("admin", mustSay = listOf(ctx.getString(R.string.admin_refresh)), activity = a)
            )
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
        }
    }

    @Test fun teacherPanel() {
        seed()
        val previous = com.maat.legal.lessons.SubmissionService.backend
        val previousOnline = com.maat.legal.lessons.SubmissionService.onlineOverride
        try {
            com.maat.legal.lessons.SubmissionService.onlineOverride = true
            val fake = FakeBackend()
            fake.user = com.maat.legal.lessons.SignedInUser("uid-t", TEST_ADMIN_EMAIL)
            fake.verified = true
            val docId = "uid-1_ll-09-parties"
            val bank = com.maat.legal.lessons.LessonRepository.lesson(ctx, "ll-09-parties")!!.bank.take(2)
            fake.docs[docId] = linkedMapOf(
                "userId" to "uid-1",
                "lessonId" to "ll-09-parties",
                "email" to "maryam@example.com",
                "answers" to bank.map { q -> mapOf("questionId" to q.id, "type" to "mcq", "question" to q.text, "chosen" to q.options[q.correctIndex]) },
                "essay" to "إجابة الطالبة في الاختبار المقالي",
                "createdAt" to "TS"
            )
            com.maat.legal.lessons.SubmissionService.backend = fake
            val a =Robolectric.buildActivity(com.maat.legal.ui.TeacherActivity::class.java).setup().get()
            settle(1000)
            assertEquals(
                emptyList<String>(),
                audit("teacher_panel", mustSay =listOf(ctx.getString(R.string.teacher_refresh)), activity = a)
            )
            // وفتح التسليم نفسه: نفس الفحص على الخانات والأزرار.
            // And the open submission itself: the same check on its fields and buttons.
            a.openRow(docId)
            settle(600)
            assertEquals(
                emptyList<String>(),
                audit("teacher_detail", mustSay = listOf(
                    ctx.getString(R.string.teacher_essay_heading),
                    ctx.getString(R.string.teacher_save)
                ), activity = a)
            )
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
            com.maat.legal.lessons.SubmissionService.onlineOverride = previousOnline
        }
    }
    @Test fun assignments() {
        seed()
        val previous = com.maat.legal.lessons.SubmissionService.backend
        val previousOnline = com.maat.legal.lessons.SubmissionService.onlineOverride
        try {
            com.maat.legal.lessons.SubmissionService.onlineOverride = true
            val fb = AdminFake(com.maat.legal.lessons.SignedInUser("adm", TEST_ADMIN_EMAIL))
            val lid = com.maat.legal.lessons.LessonGate.curriculumLessons(ctx).first { it.available }.lessonId!!
            fb.assignments += com.maat.legal.lessons.Assignment(
                "a1", "واجب أول", com.maat.legal.lessons.Assignment.KIND_LESSON, lid, emptyList(),
                System.currentTimeMillis() + 86400000, listOf("u1")
            )
            com.maat.legal.lessons.SubmissionService.backend = fb
            com.maat.legal.lessons.Accounts.store(ctx, fb.user!!, com.maat.legal.lessons.AccountState(false, false, null, true))
            val a =Robolectric.buildActivity(com.maat.legal.ui.AssignmentsActivity::class.java).setup().get()
            settle(1000)
            assertEquals(
                emptyList<String>(),
                audit("assignments", mustSay = listOf(ctx.getString(R.string.assign_new)), activity = a, barIsTheHeading = true)
            )
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
            com.maat.legal.lessons.SubmissionService.onlineOverride = previousOnline
        }
    }

    @Test fun studentFile() {
        seed()
        val admin = com.maat.legal.lessons.SignedInUser("a1", TEST_ADMIN_EMAIL, "يوسف")
        val lessonId = "ll-09-parties"
        val bank = com.maat.legal.lessons.LessonRepository.lesson(ctx, lessonId)!!.bank
        val q = bank.first()
        val row = com.maat.legal.lessons.SubmissionRow(
            "u1_$lessonId", "u1", lessonId, "m@example.com", null, null,
            listOf(
                com.maat.legal.lessons.SubmittedAnswer(q.id, "", q.options[q.correctIndex]),
                com.maat.legal.lessons.SubmittedAnswer(q.id, "", "غلط")
            ),
            null, 1_700_000_000_000L, null
        )
        val previous = com.maat.legal.lessons.SubmissionService.backend
        try {
            com.maat.legal.lessons.SubmissionService.backend = object : AdminFake(admin) {
                override fun listSubmissions(cb:(Result<List<com.maat.legal.lessons.SubmissionRow>>) -> Unit) =
                    cb(Result.success(listOf(row)))
                override fun listAllDone(cb: (Result<Set<String>>) -> Unit) =cb(Result.success(setOf("as1|u1")))
            }
            val intent = Intent(ctx, com.maat.legal.ui.StudentFileActivity::class.java)
                .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_UID, "u1")
                .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_NAME, "مريم")
                .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_EMAIL, "m@example.com")
            val a =Robolectric.buildActivity(com.maat.legal.ui.StudentFileActivity::class.java, intent).setup().get()
            settle(1000)
            assertEquals(
                emptyList<String>(),
                audit("student_file", mustSay = listOf(
                    ctx.getString(R.string.student_file_title),
                    ctx.getString(R.string.student_file_who, "مريم"),
                    ctx.getString(R.string.student_file_lessons_heading)
                ), activity = a)
            )
            // زرار الرسالة بيتقري باسم الزرار وباسم الطالب اللي الرسالة بتروح له.
            // The message button is read with the button's own words and the name of the student the
            // message reaches.
            val message = said("student_file_message")
            assertTrue("اسم زرار الرسالة: $message", message.contains(ctx.getString(R.string.contacts_message)))
            assertTrue("والرسالة بتروح لمين: $message", message.contains("مريم"))
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
        }
    }

    @Test fun curriculum() {
        seed()
        // الشاشة بقت محتاجة حساب: الدروس والامتحانات مقفولة على الزائر.
        // The screen now needs an account: lessons and exams are closed to a guest.
        val previous = com.maat.legal.lessons.SubmissionService.backend
        val fake = FakeBackend()
        fake.user = com.maat.legal.lessons.SignedInUser("uid-c", "student@example.com")
        com.maat.legal.lessons.SubmissionService.backend = fake
        try {
            val a = Robolectric.buildActivity(MainActivity::class.java, Intent(ctx, MainActivity::class.java)).setup().get()
            settle(1500)
            openMenuTab(a, "اللغة القانونية")
            settle(1200)
            assertEquals(emptyList<String>(), audit("curriculum", activity = a))
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
        }
    }

    @Test fun lectures() {
        seed()
        val a =Robolectric.buildActivity(com.maat.legal.ui.LecturesActivity::class.java).setup().get()
        settle(1200)
        assertEquals(
            emptyList<String>(),
            audit("lectures", mustSay = listOf(ctx.getString(R.string.lec_title)), activity =a)
        )
    }

    @Test fun memoEditor() {
        seed()
        val intent = com.maat.legal.ui.MemoEditorActivity.intent(ctx, "univ_exam_grievance")
        val ed = Robolectric.buildActivity(com.maat.legal.ui.MemoEditorActivity::class.java, intent).setup().get()
        // القالب بيتقرا بره الخيط الرئيسي، فبنستنى مع تدوير الخيط الرئيسي.
        // The template is read off the main thread, so we wait while idling the main looper.
        settle(2000)
        assertEquals(
            emptyList<String>(),
            audit("memo_editor", mustSay = listOf(
                ctx.getString(R.string.field_recipient),
                ctx.getString(R.string.field_facts),
                ctx.getString(R.string.preview_heading),
                ctx.getString(R.string.save_memo)
            ), activity = ed)
        )
    }

    @Test fun about() {
        seed()
        val about =Robolectric.buildActivity(com.maat.legal.ui.AboutActivity::class.java).setup().get()
        settle(800)
        assertEquals(emptyList<String>(), audit("about", activity = about))
    }

    @Test fun settings() {
        seed()
        val set =Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        settle(800)
        assertEquals(emptyList<String>(), audit("settings", activity = set))
    }

    @Test fun whatToDo() {
        seed()
        val wtd =Robolectric.buildActivity(com.maat.legal.ui.WhatToDoActivity::class.java).setup().get()
        settle(800)
        assertEquals(emptyList<String>(), audit("wtd", activity = wtd))
    }

    /**
     * وقت الرسالة زي ما الشاشة بتحسبه، عشان الفحص يقول نفس الكلام اللي بيتسمع.
     * The message's time the way the screen works it out, so the check says what is heard.
     */
    private fun whenOf(ms: Long): String {
        val c = java.util.Calendar.getInstance().also { it.timeInMillis = ms }
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(ms))
        return ctx.getString(
            R.string.msg_when,
            c.get(java.util.Calendar.DAY_OF_MONTH).toArabicDigits(),
            (c.get(java.util.Calendar.MONTH) + 1).toArabicDigits(),
            c.get(java.util.Calendar.YEAR).toArabicDigits(),
            time.toArabicDigits()
        )
    }

    /** الكلام اللي القارئ الصوتي بيقوله على عنصر واحد. / What the reader says for one element. */
    private fun said(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    /**
     * رسالة واحدة من معلم لطالبة، زي اللي بتوصل من السحابة.
     * One message from a teacher to a student, as the cloud delivers it.
     */
    private fun seedOneMessage(me: com.maat.legal.lessons.SignedInUser, body: String, sentAt: Long): MessageFake {
        val teacher = com.maat.legal.lessons.SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
        val fake = MessageFake(me)
        fake.all.add(
            com.maat.legal.lessons.TeacherMessage(
                id = "m1", threadId = "m1",
                fromUid = teacher.uid, fromEmail = teacher.email, fromName = teacher.name,
                toUid = me.uid, toEmail = me.email, lessonId = "",
                body = body, sentAt = sentAt, readAt = null, fromTeacher = true, toRole = ""
            )
        )
        return fake
    }

    /**
     * القايمة: كل محادثة بتتقري كوحدة واحدة — اسم اللي كتب، وآخر كلام، والوقت — وعدد غير المقروء
     * بيتعلن قبل القايمة. الدكتور كفيف، فده اللي بيوصله من الشاشة.
     *
     * The list: every conversation is read as one unit — who wrote, the last line, and the time — and
     * the unread count is announced before the list. The doctor is blind, so this is what reaches him.
     */
    @Test fun messagesList() {
        seed()
        val previous = com.maat.legal.lessons.SubmissionService.backend
        val me = com.maat.legal.lessons.SignedInUser("s1", "s@example.com", "منى")
        val body = "ممكن توضيح الدرس؟"
        val sentAt = 1_800_000_000_000L
        try {
            com.maat.legal.lessons.SubmissionService.backend = seedOneMessage(me, body, sentAt)
            val a = Robolectric.buildActivity(
                com.maat.legal.ui.MessagesActivity::class.java,
                Intent(ctx, com.maat.legal.ui.MessagesActivity::class.java)
            ).setup().get()
            settle(1000)
            assertEquals(
                emptyList<String>(),
                audit("messages_list", mustSay = listOf(ctx.getString(R.string.msg_title)), activity = a, barIsTheHeading = true)
            )
            val row = said("msg_thread_0")
            assertTrue("اسم المرسل في وصف الصف: $row", row.contains("يوسف"))
            assertTrue("نص الرسالة في وصف الصف: $row", row.contains(body))
            assertTrue("وقت الرسالة في وصف الصف: $row", row.contains(whenOf(sentAt)))
            assertTrue("علامة الجديد في وصف الصف: $row", row.contains("جديد"))
            assertEquals(
                "عدد غير المقروء بيتعلن قبل القايمة",
                ctx.getString(R.string.msg_unread_count, 1.toArabicDigits()),
                said("msg_unread_count")
            )
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
        }
    }

    /**
     * والمحادثة المفتوحة: كل رسالة بتتقري باسم صاحبها ووقتها ونصها، والرد خانة لوحدها.
     * The open conversation: every message is read with its sender, its time and its text, and the
     * reply is its own field.
     */
    @Test fun messageThread() {
        seed()
        val previous = com.maat.legal.lessons.SubmissionService.backend
        val me = com.maat.legal.lessons.SignedInUser("s1", "s@example.com", "منى")
        val body = "ممكن توضيح الدرس؟"
        val sentAt = 1_800_000_000_000L
        try {
            com.maat.legal.lessons.SubmissionService.backend = seedOneMessage(me, body, sentAt)
            val a = Robolectric.buildActivity(
                com.maat.legal.ui.MessagesActivity::class.java,
                Intent(ctx, com.maat.legal.ui.MessagesActivity::class.java)
            ).setup().get()
            settle(1000)
            // فتح المحادثة بنفس اللي بيحصل لما الصف يتضغط.
            // Opening the conversation the way the row's press does.
            a.actions.onOpen("m1")
            settle(600)
            assertEquals(
                emptyList<String>(),
                audit(
                    "message_thread",
                    mustSay = listOf(
                        body,
                        ctx.getString(R.string.msg_reply_label),
                        ctx.getString(R.string.msg_send)
                    ),
                    activity = a,
                    barIsTheHeading = true
                )
            )
            val bubble = said("msg_bubble_0")
            assertTrue("اسم صاحب الرسالة في الفقاعة: $bubble", bubble.contains("يوسف"))
            assertTrue("نص الرسالة في الفقاعة: $bubble", bubble.contains(body))
            assertTrue("وقت الرسالة في الفقاعة: $bubble", bubble.contains(whenOf(sentAt)))
            assertEquals("عنوان المحادثة اسم اللي كتب", "يوسف", a.uiState.openTitle)
            // جوه المحادثة زرار مكالمة صوتية، ووصفه بيقول هو بيعمل إيه ومع مين.
            // Inside the conversation there is a voice call button, and its description says what it
            // does and who it is with.
            val call = said("msg_call")
            assertTrue("زرار المكالمة بيقول إنها مكالمة صوتية: $call", call.contains(ctx.getString(R.string.msg_call)))
            assertTrue("وبيقول مع مين: $call", call.contains("يوسف"))
        } finally {
            com.maat.legal.lessons.SubmissionService.backend = previous
        }
    }
}
