package com.maat.legal

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import com.maat.legal.ui.AboutActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
class RenderTest {

    // الدور بقى من مستند صلاحية في Firestore، فالكاش بيتظبط قبل كل فحص زي ما بيتظبط عند تسجيل الدخول.
    // The role now comes from a permission document in Firestore, so the cache is seeded before each test the way sign-in seeds it.
    @org.junit.Before fun seedAdminRole() {
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        // شاشة السوابق مابتبدأش استيراد ١١٣٥ حكم جوه اختبار رسم: الاختبار بيزرع اللي محتاجه.
        // The case-law screen starts no 1135-ruling import inside a render test: the test seeds
        // what it needs.
        com.maat.legal.data.Db.rulings(c).autoImportOnOpen = false
    }

    @org.junit.After fun restoreAutoImport() {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.maat.legal.data.Db.rulings(c).autoImportOnOpen = true
    }
    private fun assertShot(a: Activity, name: String, fullScroll: Boolean) {
        val decor = a.window.decorView
        val w = 1080
        var h = 2400
        if (fullScroll) {
            val sv = decor.findViewById<View>(android.R.id.content).let { findScroll(it) }
            if (sv != null) {
                decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                h = sv.getChildAt(0).measuredHeight + 200
            }
        }
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
    }
    private fun findScroll(v: View): ScrollView? {
        if (v is ScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }
    @Test fun about() {
        val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        assertShot(a, "about_top", false)
        assertShot(a, "about_full", true)
    }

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
    @Test fun articleScreen() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val db =com.maat.legal.data.Db.search(androidx.test.core.app.ApplicationProvider .getApplicationContext())
        val a = db.searchArticles("1", "eg_labour_14_2025").first { it.articleNumber == "1" }
        val intent =com.maat.legal.ui.ArticleActivity.intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), a)
        val act =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.ArticleActivity::class.java, intent).setup().get()
        settle(1200)
        assertShot(act, "article_screen", false)
        // One way out: the top bar's arrow, and no second close button at the bottom.
        val names = ArrayList<String>()
        fun walk(v: View) {
            if (v is android.widget.TextView && v.isShown) names += v.text.toString()
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(act.window.decorView)
        org.junit.Assert.assertFalse("a close button is still on the screen", names.any { it == act.getString(R.string.close) })
    }
    @Test fun assignments() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        com.maat.legal.lessons.SubmissionService.onlineOverride = true
        val fb = AdminFake(com.maat.legal.lessons.SignedInUser("adm", TEST_ADMIN_EMAIL))
        val lid =com.maat.legal.lessons.LessonGate.curriculumLessons(androidx.test.core.app.ApplicationProvider .getApplicationContext())
            .first { it.available }.lessonId!!
        fb.assignments += com.maat.legal.lessons.Assignment(
            "a1", "واجب أول", com.maat.legal.lessons.Assignment.KIND_LESSON, lid, emptyList(),
            System.currentTimeMillis() + 86400000, listOf("u1", "u3")
        )
        com.maat.legal.lessons.SubmissionService.backend = fb
        val act =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.AssignmentsActivity::class.java).setup().get()
        settle(1200)
        assertShot(act, "assignments", true)
        com.maat.legal.lessons.SubmissionService.backend =com.maat.legal.lessons.FirebaseSubmissionBackend()
        com.maat.legal.lessons.SubmissionService.onlineOverride = null
    }

    @Test fun studentFile() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val admin = com.maat.legal.lessons.SignedInUser("a1", TEST_ADMIN_EMAIL, "يوسف")
        val lessonId = "ll-09-parties"
        val bank =com.maat.legal.lessons.LessonRepository.lesson(androidx.test.core.app.ApplicationProvider.getApplicationContext(), lessonId)!!.bank
        val q = bank.first()
        val row = com.maat.legal.lessons.SubmissionRow(
            "u1_$lessonId", "u1", lessonId, "m@example.com", null, null,
            listOf(
                com.maat.legal.lessons.SubmittedAnswer(q.id, "", q.options[q.correctIndex]),
                com.maat.legal.lessons.SubmittedAnswer(q.id, "", "غلط")
            ),
            null, 1_700_000_000_000L, null
        )
        com.maat.legal.lessons.SubmissionService.backend = object : AdminFake(admin) {
            override fun listSubmissions(cb:(Result<List<com.maat.legal.lessons.SubmissionRow>>) -> Unit) =cb(Result.success(listOf(row)))
            override fun listAllDone(cb: (Result<Set<String>>) -> Unit) =cb(Result.success(setOf("as1|u1")))
        }
        val intent = android.content.Intent(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            com.maat.legal.ui.StudentFileActivity::class.java
        )
            .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_UID, "u1")
            .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_NAME, "مريم")
            .putExtra(com.maat.legal.ui.StudentFileActivity.EXTRA_EMAIL, "m@example.com")
        val act =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.StudentFileActivity::class.java, intent).setup().get()
        settle(1500)
        assertShot(act, "student_file", true)
        com.maat.legal.lessons.SubmissionService.backend =com.maat.legal.lessons.FirebaseSubmissionBackend()
    }

    @Test fun lectures() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val act =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.LecturesActivity::class.java).setup().get()
        settle(1500)
        assertShot(act, "lectures", false)
    }

    @Test fun memoEditor() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val intent =com.maat.legal.ui.MemoEditorActivity.intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), "univ_exam_grievance")
        val act =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.MemoEditorActivity::class.java, intent).setup().get()
        settle(1500)
        assertShot(act, "memo_editor", true)
    }

    @Test fun smart() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(3000)
        assertShot(a, "home_search_empty", false)
        a.searchAsTypedForTest("المادة 14 قانون عقوبات")
        settle(4000)
        assertShot(a, "home_search_results", false)
        a.searchAsTypedForTest("ظظظظ")
        settle(2000)
        assertShot(a, "home_search_none", false)
        a.searchAsTypedForTest("حرامي سرق مني")
        settle(4000)
        assertShot(a, "home_search_colloquial", false)
    }
    @Test fun mainScreen() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(5000)
        assertShot(a, "main", false)
        // The menu as a person opens it: the current section carries the filled row.
        a.openMenu()
        settle(800)
        assertShot(a, "drawer", false)
    }

    @Test fun lessonsList() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        val fake = FakeBackend()
        // الشاشة بقت محتاجة حساب: الدروس والامتحانات مقفولة على الزائر.
        // The screen now needs an account: lessons and exams are closed to a guest.
        fake.user = com.maat.legal.lessons.SignedInUser("uid-r", "reader@example.com")
        com.maat.legal.lessons.SubmissionService.backend = fake
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(4000)
        openMenuTab(a, "اللغة القانونية")
        settle(800)
        assertShot(a, "lessons_list_top", false)
        val frag = a.supportFragmentManager.findFragmentByTag("lessons") as com.maat.legal.ui.LegalLanguageFragment
        val decor = a.window.decorView
        val w = 1080
        val tall = 20000
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, tall)
        val bmp = Bitmap.createBitmap(w, tall, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("lessons_list_full", bmp)
        // The rows the screen actually built: a unit title is a heading with no tap, a lesson is one
        // tappable tile, and a closed lesson says so instead of opening.
        val rows = frag.renderedRows
        var headers = 0; var lessons = 0
        for (row in rows) {
            if (row.isHeader) headers++ else lessons++
        }
        org.junit.Assert.assertEquals(7, headers)
        org.junit.Assert.assertEquals(27, lessons)
        val sb = StringBuilder("rows=" + rows.size + " headers=" + headers + " lessons=" +lessons + "\n")
        rows.forEachIndexed { i, row ->
            sb.append(i).append(" | ").append(row.text.replace("\n", " / "))
                .append(" | desc=").append(row.description)
                .append(" | clickable=").append(row.onClick != null)
                .append(" | heading=").append(row.isHeader)
                .append('\n')
        }
        java.io.File("/tmp/lessons_rows.txt").writeText(sb.toString())
    }

    @Test fun entrySignInAndTeacherTab() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        val fb = FakeBackend()
        com.maat.legal.lessons.SubmissionService.backend = fb

        // 1. First launch with no account: the app opens as a guest. The encyclopedia, the notes and the
        //    saved list open with no sign-in window, and the window comes up only for a protected tab.
        com.maat.legal.lessons.SubmissionService.onlineOverride = true
        val first = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        org.junit.Assert.assertNull("مفيش نافذة دخول عند الفتح", authWindow())
        openMenuTab(first, "الأقسام")
        settle(600)
        org.junit.Assert.assertFalse("الموسوعة بتفتح للزائر",
            first.supportFragmentManager.findFragmentByTag("search")!!.isHidden)
        org.junit.Assert.assertNull("من غير نافذة دخول", authWindow())
        openMenuTab(first, "منشئ المذكرات")
        settle(600)
        org.junit.Assert.assertFalse("الملاحظات بتفتح للزائر",
            first.supportFragmentManager.findFragmentByTag("memo")!!.isHidden)
        org.junit.Assert.assertNull("من غير نافذة دخول", authWindow())
        openMenuTab(first, "المحفوظات")
        settle(600)
        org.junit.Assert.assertFalse("المحفوظات بتفتح للزائر",
            first.supportFragmentManager.findFragmentByTag("favorites")!!.isHidden)
        org.junit.Assert.assertNull("من غير نافذة دخول", authWindow())
        // والحاجة المحمية هي اللي بتفتح النافذة المشتركة.
        // And the protected tab is what brings the shared window up.
        openMenuTab(first, "اللغة القانونية")
        settle(600)
        org.junit.Assert.assertNotNull("تاب الدروس بيفتح نافذة الدخول", authWindow())
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertTrue("sign-in dialog", dlg != null && dlg.isShowing)
        val decor = dlg.window!!.decorView
        decor.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val dw = 1080
        decor.measure(View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        decor.layout(0, 0, dw, decor.measuredHeight)
        val db = Bitmap.createBitmap(dw, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(db))
        saveShot("signin_required", db)
        java.io.File("/tmp/signin_required.txt").writeText(
            "shown=true\n" +
                (dlg.findViewById<android.widget.TextView> (android.R.id.title)?.text?.toString() ?: "") + "\n" +
                dlg.findViewById<android.widget.TextView> (android.R.id.message)?.text?.toString().orEmpty()
        )
        dlg.dismiss()
        first.finish()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false

        // 2. Teacher account with an unverified email: tab visible, lessons screen explains why.
        fb.user = com.maat.legal.lessons.SignedInUser("uid-teacher", TEST_ADMIN_EMAIL)
        fb.verified = false
        val t = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        org.junit.Assert.assertTrue("the teacher row is in the menu", menuHas(t, "لوحة المتابعة"))
        openMenuTab(t, "اللغة القانونية")
        settle(600)
        assertShot(t, "lessons_teacher_unverified", false)
        val tf = t.supportFragmentManager.findFragmentByTag("lessons") as com.maat.legal.ui.LegalLanguageFragment
        val tView = tf.view!!
        java.io.File("/tmp/lessons_teacher_unverified.txt").writeText(
            "profile=" + tf.renderedProfile + "\n" +
                "noteVisible=" + (tf.renderedTeacherNote != null) + "\n" +
                "note=" + tf.renderedTeacherNote
        )
        t.finish()

        // 3. Student account: no teacher tab, profile line with the level.
        fb.user = com.maat.legal.lessons.SignedInUser("uid-student", "student@example.com")
        fb.verified = true
        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        org.junit.Assert.assertFalse("no teacher row for a student", menuHas(st, "لوحة المتابعة"))
        openMenuTab(st, "اللغة القانونية")
        settle(600)
        assertShot(st, "lessons_student_profile", false)
        val sf = st.supportFragmentManager.findFragmentByTag("lessons") as com.maat.legal.ui.LegalLanguageFragment
        java.io.File("/tmp/lessons_student_profile.txt").writeText(
            "profile=" + sf.renderedProfile + "\n" +
                "noteVisible=" + (sf.renderedTeacherNote != null)
        )
        st.finish()
    }

    @Test fun lawScreens() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(3000)
        val db = com.maat.legal.data.Db.search(a)
        // The app opens on the home question; the sections live one tap away in the menu.
        openMenuTab(a, "الأقسام")
        settle(500)
        // law list for the criminal section and the labour section
        val frag = a.supportFragmentManager.findFragmentByTag("search") as com.maat.legal.ui.SearchFragment
        fun fld(o: Any, n: String): Any? = o.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(o)
        // The list is drawn in Compose now, so the click goes through the same row action the
        // drawn row invokes; the Compose list itself is checked by the screenshot that follows.
        fun clickRow(text: String) {
            if (!frag.clickRowForTest(text)) throw AssertionError("row not found: " + text + " hidden=${frag.isHidden} sec=${fld(frag,"section")} law=${fld(frag,"law") != null} rows=${frag.rowTextsForTest().map { it.take(25) }}")
            settle(1500)
        }
        // The back arrow now goes up one level at a time and leaves the tab only from the top level,
        // so "back to the sections list" means pressing back while a section or law is open.
        fun up() { var n = 0; while (!frag.isHidden && (fld(frag, "section") != null || fld(frag, "law") != null) && n++ < 4) { a.onBackPressedDispatcher.onBackPressed(); settle(1000) } }
        assertShot(a, "sections", false)
        clickRow("القانون الجنائي")
        assertShot(a, "criminal_laws", false)
        clickRow("الإجراءات الجنائية")
        assertShot(a, "crimproc_articles", false)
        up()
        clickRow("القانون الجنائي"); clickRow("العقوبات"); assertShot(a, "penal_articles", false)
        up(); clickRow("قانون العمل"); assertShot(a, "labour_laws", false)
        clickRow("العمل"); assertShot(a, "labour_articles", false)
        up(); clickRow("حقوق ذوي الهمم"); assertShot(a, "disability_laws", false)
        clickRow("ذوي"); assertShot(a, "disability_articles", false)
        up(); clickRow("التعليم العالي"); assertShot(a, "he_laws", false)
        up(); clickRow("القانون الجنائي"); assertShot(a, "criminal_laws", false)
        clickRow("الجديد"); assertShot(a, "crimproc174_law", false)
        up(); clickRow("الأحوال الشخصية"); assertShot(a, "personal_laws", false)
        clickRow("100 لسنة 1985"); assertShot(a, "law100_1985", false)
        val lw = db.searchArticles("7", "eg_labour_14_2025").firstOrNull { it.articleNumber =="7" }
            ?: error("missing eg_labour_14_2025 article 7")
        com.maat.legal.ui.ArticleActions.showArticle(a, lw); settle(500)
        java.io.File("/tmp/dlg_labour7.txt").writeText(lw.statusBlock() +lw.bodyText.take(200) + "\n\n" + lw.provenanceLines() + "\nmarker=" + lw.marker)
        val lw1 = db.searchArticles("1", "eg_labour_14_2025").firstOrNull { it.articleNumber == "1" }
            ?: error("missing eg_labour_14_2025 article 1")
        java.io.File("/tmp/dlg_labour1.txt").writeText(lw1.marker + "\n" +lw1.provenanceLines())
        // article dialog for a repealed penal article and an unofficial one
        val rep = db.searchArticles("64", "eg_penal_58_1937").firstOrNull { it.articleNumber == "64" }
            ?: error("missing eg_penal_58_1937 article 64")
        com.maat.legal.ui.ArticleActions.showArticle(a, rep)
        settle(500)
        java.io.File("/tmp/dlg_repealed.txt").writeText(rep.statusBlock() + rep.bodyText +"\n\n" + rep.provenanceLines())
        val cp = db.searchArticles("1", "eg_crimproc_150_1950").firstOrNull { it.articleNumber == "1" }
            ?: error("missing eg_crimproc_150_1950 article 1")
        java.io.File("/tmp/dlg_crimproc.txt").writeText(cp.statusBlock() +cp.bodyText.take(100) + "\n\n" + cp.provenanceLines())
        val dd = db.searchArticles("50 مكررا", "eg_disability_10_2018").firstOrNull { it.articleNumber.startsWith("50 ") }
            ?: error("missing eg_disability_10_2018 article 50 mokarrar")
        java.io.File("/tmp/dlg_50.txt").writeText(dd.statusBlock() + dd.bodyText.take(80) +"\n\n" + dd.provenanceLines())
        val un = db.searchArticles("110", "eg_universities_49_1972").firstOrNull { it.articleNumber == "110" }
            ?: error("missing eg_universities_49_1972 article 110")
        java.io.File("/tmp/dlg_110.txt").writeText(un.statusBlock() + un.bodyText.take(400) +"\n\n" + un.provenanceLines())
    }

    private fun assertDialogShot(name: String): View {
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            ?: throw AssertionError("no dialog is open for " + name)
        val decor = d.window!!.decorView
        val w = 1000; val h = 1500
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST))
        decor.layout(0, 0, w, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(w, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        saveShot("$name", bmp)
        // full-length snapshot of the dialog body (the dialog window itself clips at its scroll area)
        val sv = decor.findViewWithTag<View>("amendment").parent.parent as android.widget.ScrollView
        val child = sv.getChildAt(0)
        child.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        child.layout(0, 0, 900, child.measuredHeight)
        val b2 = Bitmap.createBitmap(900, child.measuredHeight, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b2); cv.drawColor(android.graphics.Color.WHITE); child.draw(cv)
        saveShot("${name}_full", b2)
        return decor
    }

    /** The first text view in the tree whose text contains [needle]. */
    private fun textWith(root: View, needle: String): android.widget.TextView? {
        if (root is android.widget.TextView && root.text?.contains(needle) == true) return root
        if (root is android.view.ViewGroup) for (i in 0 until root.childCount) textWith(root.getChildAt(i), needle)?.let { return it }
        return null
    }

    @Test fun amendmentDialogs() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val db = com.maat.legal.data.Db.search(a)
        // An article opens as its own full screen now, not as a dialog.
        val with = db.searchArticles("102", "eg_const_2014").first { it.articleNumber == "102" }
        val articleWith = Robolectric.buildActivity(
            com.maat.legal.ui.ArticleActivity::class.java,
            com.maat.legal.ui.ArticleActivity.intent(a, with)
        ).setup().get()
        // المادة بتتقرا بره الخيط الرئيسي، فالمهلة أطول شوية.
        // The article is read off the main thread, so the wait is a little longer.
        settle(1200)
        assertShot(articleWith, "article_amended", true)
        // الشاشة بقت Compose، فبنقرا الأجزاء اللي بترسمها بدل ما ندوّر على TextView.
        // The screen is Compose now, so we read the parts it draws instead of hunting a TextView.
        val amended = articleWith.renderedParts.firstOrNull { it.contains("سجل التعديل") }
        org.junit.Assert.assertNotNull("the amendment log must be on the article screen", amended)
        org.junit.Assert.assertTrue(amended!!.isNotBlank())

        val without = db.searchArticles("1", "eg_const_2014").first { it.articleNumber == "1" }
        val articleWithout = Robolectric.buildActivity(
            com.maat.legal.ui.ArticleActivity::class.java,
            com.maat.legal.ui.ArticleActivity.intent(a, without)
        ).setup().get()
        settle(1200)
        assertShot(articleWithout, "article_unamended", true)
        val unamended = articleWithout.renderedParts.firstOrNull { it.contains("تاريخ التعديل غير موثق.") }
        org.junit.Assert.assertNotNull("an article with no recorded amendment must say so", unamended)
        org.junit.Assert.assertTrue(without.toCitation().contains("تاريخ التعديل غير موثق."))
        org.junit.Assert.assertTrue(with.toCitation().contains("سجل التعديل"))
    }

    @Test fun lessonScreens() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val ctx =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        val fb = FakeBackend()
        com.maat.legal.lessons.SubmissionService.backend = fb
        fun lesson() = Robolectric.buildActivity(com.maat.legal.ui.LessonActivity::class.java, android.content.Intent(ctx, com.maat.legal.ui.LessonActivity::class.java).putExtra("lesson_id", "ll-01-legal-language").putExtra(com.maat.legal.ui.LessonActivity.EXTRA_EXAM, true)).setup().get()
        val g = lesson()
        assertShot(g, "lesson_gate", false)
        fb.user = com.maat.legal.lessons.SignedInUser("render-uid", "student@example.com")
        val a = lesson()
        // الشاشة على كومبوز: الإجابة بتتسجل من الأفعال اللي الشاشة بتطلبها، زي ما الزرار بيعمل.
        // The screen is on Compose: an answer is recorded through the actions the screen asks for,
        // the way the button does.
        a.actions.onChoose(0, 1)
        a.actions.onChoose(1, 0)
        settle(200)
        assertShot(a, "exam_mid_full", true)
        for (i in 2 until 10) a.actions.onChoose(i, 0)
        a.actions.onFinishExam()
        settle(300)
        assertShot(a, "exam_summary_full", true)
    }

    /** نافذة الدخول المشتركة لو مفتوحة، أو null. / The shared sign-in window when it is up, or null. */
    private fun authWindow(): View? =
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
            ?.findViewWithTag<View>("auth_login_button")

    /** The menu row with this label, as the screen builds it. */
    private fun menuHas(a: android.app.Activity, label: String): Boolean {
        val box = a.findViewById<android.view.ViewGroup>(R.id.drawerItems) ?: return false
        for (i in 0 until box.childCount) {
            if (box.getChildAt(i).contentDescription?.toString()?.startsWith(label) == true) return true
        }
        return false
    }

    /** Opens a tab the way a person does: by pressing its row in the menu. */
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

    @Test fun favoritesAndMemos() {

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        openMenuTab(a, "المحفوظات")
        settle(1500)
        assertShot(a, "favorites_screen", false)
        openMenuTab(a, "منشئ المذكرات")
        settle(1500)
        assertShot(a, "memos_screen", false)
    }

    @Test fun lessonReader() {
        // قارئ الدرس: النص كله في بطاقة واحدة بعناوين ذهبية، والخلاصة في بطاقة لوحدها.
        // The lesson reader: all the text in one card with gold headings, the summary in its own card.

com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        val fb = FakeBackend(com.maat.legal.lessons.SignedInUser("uid-student", "student@example.com"))
        fb.verified = true
        com.maat.legal.lessons.SubmissionService.backend = fb
        val i = android.content.Intent(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            com.maat.legal.ui.LessonActivity::class.java
        ).putExtra(com.maat.legal.ui.LessonActivity.EXTRA_LESSON_ID, "ll-01-legal-language")
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.LessonActivity::class.java, i).setup().get()
        settle(1500)
        assertShot(a, "lesson_reader", false)
        assertShot(a, "lesson_reader_full", true)
        a.finish()
    }

    @Test fun settingsShots() {
        // الإعدادات: قائمة الأقسام، وبعدها قسم الشكل اللي فيه السمة وحجم الخط.
        // Settings: the section list, then the look section that holds the theme and the font size.com.maat.legal.data.AssetJsonLoader(androidx.test.core.app.ApplicationProvider.getApplicationContext()).seedIfNeeded()
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        settle(1500)
        assertShot(a, "settings_menu", true)
        a.finish()
    }

    @Test fun lecturePlayerShot() {
        // مشغّل المحاضرة: اسم المحاضرة في النص والمدة تحته، شريط تقدم، وتلات زراير دايرة.
        // The lecture player: the name centred with the duration under it, a progress bar, and
        // three round controls.
        val f =java.io.File(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "shot_lecture.m4a")
        f.writeBytes(ByteArray(2000))
        val i = android.content.Intent(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            com.maat.legal.ui.LecturePlayerActivity::class.java
        ).putExtra(com.maat.legal.ui.LecturePlayerActivity.EXTRA_FILE, f.absolutePath)
            .putExtra(com.maat.legal.ui.LecturePlayerActivity.EXTRA_TITLE, "١ محاضرة")
            .putExtra(com.maat.legal.ui.LecturePlayerActivity.EXTRA_DURATION, 900)
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.LecturePlayerActivity::class.java, i).setup().get()
        settle(1200)
        assertShot(a, "lecture_player", false)
        a.finish()
    }

    @Test fun recorderShot() {
        // شاشة التسجيل: لازم الوقت فيها يبان صح بعد ما بقى الفورمات واحد في التطبيق كله.
        // The recorder screen: the time has to read correctly now that the app has one formatter.
        com.maat.legal.lessons.SubmissionService.onlineOverride = false
        com.maat.legal.lessons.SubmissionService.backend =
            com.maat.legal.lessons.SignedInUser("t1", TEST_ADMIN_EMAIL).let { FakeBackend(it) }
        // النموذج بيتنزّل في الشاشة الحقيقية بس؛ اللقطة مابيلمسش الشبكة.
        // The model downloads on the real screen only; the shot never touches the network.
        com.maat.legal.record.DenoiseModel.downloadOverride = { _, _, done -> done(false) }
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.RecorderActivity::class.java).setup().get()
        settle(1200)
        assertShot(a, "recorder_screen", true)
        a.finish()
        com.maat.legal.record.DenoiseModel.downloadOverride = null
    }
    @Test fun profileShot() {
        // الملف الشخصي: طالب مسجل، بريده لسه مش متأكد، فبيبان زرار رابط التفعيل وحالته.
        // The account page: a signed-in student whose address is not verified yet, so the
        // activation-link button and its status line show.
        com.maat.legal.lessons.SubmissionService.backend =
            com.maat.legal.lessons.SignedInUser("u1", "s@example.com").let { FakeBackend(it).apply { verified = false } }
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.ProfileActivity::class.java).setup ().get()
        settle(1200)
        assertShot(a, "profile_screen", true)
        a.finish()
    }

    @Test fun newAssignmentShot() {
        // الواجب الجديد: العنوان وخانة الاسم وأربع أزرار اختيار وزرار الحفظ.
        // The new assignment: the heading, the title field, four picker buttons and the save button.
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        com.maat.legal.lessons.SubmissionService.backend =
            com.maat.legal.lessons.SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف").let { FakeBackend(it) }
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.NewAssignmentActivity::class.java) .setup().get()
        settle(1200)
        assertShot(a, "new_assignment", true)
        a.finish()
    }

    @Test fun englishShot() {
        // الواجهة بالإنجليزي: الشاشة الرئيسية والقائمة والإعدادات.
        // The interface in English: the home screen, the drawer and the settings screen.
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.maat.legal.data.SettingsStore.clear(c)
        com.maat.legal.data.SettingsStore.setListedInDirectory(c, false)
        val prefs = c.getSharedPreferences("maat_user_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("language", "en").commit()
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.MainActivity::class.java).setup().get ()
        settle(1200)
        assertShot(a, "home_en", true)
        a.finish()
        val s2 =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.SettingsActivity::class.java).setup().get()
        settle(1000)
        assertShot(s2, "settings_en", true)
        s2.finish()
        prefs.edit().putString("language", "ar").commit()
    }

    @Test fun messagesShot() {
        // الرسائل: محادثة واحدة من طالبة، وبعدها نفس المحادثة مفتوحة بردّ من المعلم.
        // Messages: one conversation from a student, then the same conversation open with a reply.
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit()
            .putBoolean("admin_email_" + TEST_ADMIN_EMAIL, true).apply()
        val teacher = com.maat.legal.lessons.SignedInUser("t1", TEST_ADMIN_EMAIL, "يوسف")
        val fake = MessageFake(teacher)
        fake.all.add(
            com.maat.legal.lessons.TeacherMessage(
                id = "m1", threadId = "m1",
                fromUid = "s1", fromEmail = "s@example.com", fromName = "منى",
                toUid = "", toEmail = "", lessonId = "l1",
                body = "ممكن توضيح في درس الإثبات؟", sentAt = 1_800_000_000_000L,
                readAt = null, fromTeacher = false, toRole = "teacher"
            )
        )
        com.maat.legal.lessons.SubmissionService.backend = fake
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.MessagesActivity::class.java).setup().get()
        settle(1200)
        assertShot(a, "messages_list", true)
        a.actions.onOpen("m1")
        a.uiState.reply = "أكيد، بكرا نشرحها تاني"
        settle(800)
        assertShot(a, "messages_thread", true)
        a.finish()
    }

    @Test fun notificationsShot() {
        // الإشعارات: درجة مقالي وملاحظة معلم على درس.
        // Notifications: an essay grade and a teacher's note on a lesson.
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        com.maat.legal.lessons.SubmissionService.backend =
            com.maat.legal.NoticesFake(com.maat.legal.lessons.SignedInUser("s1",
"s@example.com", "منى"))
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.NotificationsActivity::class.java) .setup().get()
        settle(1200)
        assertShot(a, "notifications", true)
        a.finish()
    }

    @Test fun contactsShot() {
        // تواصل الطلاب: طلب صداقة واردر، وصديق، واللي بتتابعهم، ونتايج البحث.
        // Student contact: an incoming friend request, a friend, who I follow, and search results.
        val c =androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        c.getSharedPreferences("maat_account", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val me = com.maat.legal.lessons.SignedInUser("s1", "s@example.com", "منى")
        val fake = object : FakeBackend(me) {
            override fun listDirectory(done:(Result<List<com.maat.legal.lessons.StudentCard>>) -> Unit) = done(
                Result.success(
                    listOf(
                        com.maat.legal.lessons.StudentCard("s2", "أحمد سيد", "الحقوق", "جامعة القاهرة"),
                        com.maat.legal.lessons.StudentCard("s3", "سارة محمد", "الحقوق", "جامعة عين شمس"),
                        com.maat.legal.lessons.StudentCard("s4", "خالد فؤاد", "الحقوق", "جامعة الإسكندرية"),
                        com.maat.legal.lessons.StudentCard("s5", "هدى كمال", "الحقوق", "جامعة القاهرة"),
                        com.maat.legal.lessons.StudentCard("s1", "منى", "الحقوق", "جامعة القاهرة")
                    )
                )
            )
            override fun watchMyConnections(uid: String, onData:(Result<List<com.maat.legal.lessons.Connection>>) -> Unit): () -> Unit {
                onData(
                    Result.success(
                        listOf(
                            com.maat.legal.lessons.Connection("c1", "s1", "s2", com.maat.legal.lessons.Connection.PENDING, "s2", 1_800_000_000_000L),
                            com.maat.legal.lessons.Connection("c2", "s1", "s3", com.maat.legal.lessons.Connection.FRIENDS, "s1", 1_700_000_000_000L)
                        )
                    )
                )
                return { }
            }
            override fun watchFollowing(uid: String, onData: (Result<Set<String>>) -> Unit):() -> Unit {
                onData(Result.success(setOf("s5"))); return { }
            }
        }
        com.maat.legal.lessons.SubmissionService.backend = fake
        val a =org.robolectric.Robolectric.buildActivity(com.maat.legal.ui.ContactsActivity::class.java).setup().get()
        settle(1200)
        assertShot(a, "contacts", true)
        a.finish()
    }

    @Test fun cases() {
        // الزرع هنا صريح: استيراد واحد قبل الشاشة، فالصفوف موجودة قبل الرسم.
        // Seeded here on purpose: one import before the screen, so the rows are there before drawing.
        com.maat.legal.data.Db.rulings(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ).importIfNeeded()
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle(2500)
        openMenuTab(a, "السوابق القضائية")
        settle(1500)
        assertShot(a, "cases_list", false)
        val frag = a.supportFragmentManager.fragments
            .filterIsInstance<com.maat.legal.ui.CasesFragment>().first()
        // The list is drawn in Compose; rows are opened through the same action the drawn row runs.
        org.junit.Assert.assertTrue(
            "a Court of Cassation ruling is on screen",
            frag.rowTextsForTest().any { it.contains("الطعن رقم") }
        )
        val firstRow = frag.rowTextsForTest().firstOrNull().orEmpty()
        println("CASE_ROW0=" + firstRow)
        org.junit.Assert.assertTrue("no case row on screen", frag.clickRowForTest(firstRow.take(20)))
        settle(500)
        // لقطة الورقة اللي طلعت، عشان تتراجع بالعين.
        // A picture of the sheet that opened, so it can be looked at.
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.let { dv ->
            val w = 1080; val h = 2400
            // الشاشة اللي تحت الأول، وبعدها الورقة فوقها، عشان اللقطة تبان زي اللي المستخدم بيشوفه.
            // The screen underneath first, then the sheet over it, so the picture shows what the
            // person actually sees instead of the dialog window on its own.
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val screen = a.window.decorView
            screen.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            screen.layout(0, 0, w, h)
            screen.draw(canvas)
            canvas.drawColor(0x99000000.toInt())
            dv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            dv.layout(0, 0, w, h)
            dv.draw(canvas)
            saveShot("case_sheet", bmp)
        }
        val dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        val msg = dlg?.findViewById<android.widget.TextView> (android.R.id.message)?.text?.toString() ?: "NO_DIALOG"
        println("CASE_DIALOG_TITLE=" + dlg?.findViewById<android.widget.TextView> (androidx.appcompat.R.id.alertTitle)?.text)
        println("CASE_DIALOG_LEN=" + msg.length)
        println("CASE_DIALOG=" + msg)
        dlg?.dismiss()
        // open the case that carries the material-error correction
        val found = frag.rowTextsForTest().firstOrNull { it.contains("188") }.orEmpty()
        if (found.isNotEmpty()) frag.clickRowForTest(found.take(20))
        settle(500)
        val d2 = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        println("CORR_ROW=" + found)
        println("CORR_DIALOG=" + (d2?.findViewById<android.widget.TextView> (android.R.id.message)?.text ?: "NO_DIALOG"))
    }
}
