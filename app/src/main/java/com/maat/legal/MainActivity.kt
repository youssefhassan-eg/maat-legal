package com.maat.legal

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.databinding.ActivityMainBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.ui.ArticleActions
import com.maat.legal.ui.BaseActivity
import com.maat.legal.ui.CasesFragment
import com.maat.legal.ui.DefinitionActivity
import com.maat.legal.ui.FavoritesFragment
import com.maat.legal.ui.LessonActivity
import com.maat.legal.ui.MemoFragment
import com.maat.legal.ui.SearchFragment
import com.maat.legal.ui.SessionGuard
import com.maat.legal.ui.compose.HomeActions
import com.maat.legal.ui.compose.HomeRow
import com.maat.legal.ui.compose.HomeScreen
import com.maat.legal.ui.compose.HomeState
import com.maat.legal.ui.compose.MaatTheme
import com.maat.legal.util.ArticleReference
import com.maat.legal.util.DefinitionSearch
import com.maat.legal.util.QuestionIndex
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.SynonymExpander
import com.maat.legal.util.toArabicDigits

/**
 * The main screen: one question, one search box on the page itself, and a menu that opens over
 * whatever is showing. The home screen is Compose; the six content sections are fragments in the
 * container under it. Every menu row is a labelled control with a spoken description, and the
 * current section says so in a filled row that reads clearly on the navy page.
 */
class MainActivity : BaseActivity() {

    override val showTopBar: Boolean = false

    /** The tabs the person opened in this session, newest last. The back arrow retraces them.*/
    private val history = ArrayList<Int>()
    private var insetTop = 0
    private var insetBottom = 0

    // The home screen's state. Compose reads these, so a change here redraws the screen.
    private var query by mutableStateOf("")
    private var searching by mutableStateOf(false)
    private var statusText by mutableStateOf<String?>(null)
    private var rows by mutableStateOf<List<HomeRow>>(emptyList())
    private var padTop by mutableStateOf(0)
    private var padBottom by mutableStateOf(0)
    /** عدّ اد طلب البحث الذكي: بينقله لخانة البحث في الرئيسية. / The smart-search request counter that moves to the home box. */
    private var searchFocus by mutableStateOf(0)

    private var requestId = 0

    private val homeActions by lazy {
        HomeActions(
            onQueryChange = { q ->
                query = q
                if (q.isBlank()) { rows = emptyList(); statusText = null }
                syncBack()
            },
            onSearch = { runSearch() },
            onMic = { startVoice() },
            onMenu = { openDrawer() },
            // الاقتراح بيتكتب في الخانة ويتدور عليه بنفس المسار.
            // A suggestion fills the box and goes through the same search path.
            onSuggestion = { q -> query = q; runSearch() },
            onGuided = { select(3) },
            onSmart = { openSmartSearch() },
            // كرة «المحفوظات» بتفتح تاب المحفوظات، والصورة الرمزية بتفتح الملف الشخصي.
            // The saved chip opens the saved tab; the avatar opens the profile.
            onSaved = { select(4) },
            onProfile = { startActivity(Intent(this, com.maat.legal.ui.ProfileActivity::class.java)) }
        )
    }

    /**
     * نوع صاحب الحساب، وبيتاخد من طبقة النصوص الواحدة. المذكر هو الاحتياطي.
     * The account holder's gender, taken from the one text layer. Masculine is the fallback.
     */
    private fun isFemale(): Boolean =
        com.maat.legal.util.GenderText.isFemale(this, com.maat.legal.lessons.SubmissionService.backend.currentUser()?.uid)

    /** تحية الصفحة: كلمة مرحبا واسم صاحب الحساب، وفاضية لما مفيش حساب مسجل. */
    /** The page greeting: the hello and the account holder's name, empty when nobody is signed in. */
    internal fun homeGreeting(): String {
        val name =com.maat.legal.lessons.SubmissionService.backend.currentUser()?.name.orEmpty().trim()
        return if (name.isEmpty()) "" else getString(R.string.home_greeting, name)
    }

    private val backCallback = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // A search on the page goes back to the question first; only then does the arrow retrace tabs.
            if (searchActive()) { clearSearch(); return }
            val frag = supportFragmentManager.findFragmentByTag(tags.getOrNull(current) ?: "")
            if (frag is SearchFragment && frag.consumeBack()) return
            val prev = if (history.isNotEmpty()) history.removeAt(history.size - 1) else HOME
            select(prev, record = false)
        }
    }

    private lateinit var binding: ActivityMainBinding
    private val tags = listOf("search", "memo", "cases", "lessons", "favorites", "defs")
    private var current = HOME

    /** One row of the side menu. [tab] selects a content tab; [open] starts another screen.*/
    private data class MenuRow(
        val label: String,
        val icon: Int,
        val tab: Int? = null,
        val muted: Boolean = false,
        val open: (() -> Unit)? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.app_name)
        // Every launch and every return opens on the home question, never where the person left off.
        current = HOME
        // الخلفية: تدرّج الصفحة من السمة، مرة واحدة لكل الشاشات اللي جوه التطبيق.
        // The backdrop: the page gradient from the theme, once for every screen inside the app.
        binding.pageBackdrop.setContent {
            com.maat.legal.ui.compose.MaatTheme { com.maat.legal.ui.compose.PageBackdrop() }
        }

        binding.homeContent.setContent {
            MaatTheme {
                HomeScreen(
                    state = HomeState(
                        greeting = homeGreeting(),
                        query = query,
                        searching = searching,
                        status = statusText,
                        rows = rows,
                        padTop = padTop,
                        padBottom = padBottom,
                        searchFocus = searchFocus,
                        female = isFemale()
                    ),
                    actions = homeActions
                )
            }
        }

        onBackPressedDispatcher.addCallback(this, backCallback)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val b = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            insetTop = b.top
            insetBottom = maxOf(b.bottom, ime.bottom)
            applyInsets()
            insets
        }
        binding.drawerAccount.setOnClickListener {
            closeDrawer()
            startActivity(Intent(this, com.maat.legal.ui.ProfileActivity::class.java))
        }
        com.maat.legal.util.ErrorLog.install(applicationContext)
        com.maat.legal.ui.AuthPrompt.require(this) { refreshMenu() }
        if (savedInstanceState == null) offerUpdateIfNewer()
        subscribeToUpdates()
        if (supportFragmentManager.findFragmentByTag(tags[0]) != null) {
            showShell()
        } else {
            seedThenShowShell()
        }
    }

    private fun applyInsets() {
        val home = current == HOME
        padTop = if (home) insetTop else 0
        padBottom = if (home) insetBottom else 0
        binding.fragmentContainer.setPadding(0, if (home) 0 else insetTop, 0, insetBottom)
    }

    /** Opened from the menu button of any screen. */
    fun openMenu() = openDrawer()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_GO_HOME, false)) {
            history.clear()
            if (::binding.isInitialized && supportFragmentManager.findFragmentByTag(tags[0]) != null) select(HOME, announce = false, record = false) else current = HOME
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_MENU, false)) binding.root.post { openDrawer() }
        intent.removeExtra(EXTRA_GO_HOME); intent.removeExtra(EXTRA_OPEN_MENU)
    }

    override fun onStart() {
        super.onStart()
        // Back after a long absence: the home screen, and a fresh trail of screens.
        if (SessionGuard.consumeHomeRequest()) {
            history.clear()
            closeDrawer()
            if (current != HOME && supportFragmentManager.findFragmentByTag(tags[0]) != null) select(HOME, announce = false, record = false)
        }
    }

    private fun openDrawer() {
        buildMenu()
        binding.drawerLayout.openDrawer(binding.drawerPanel, false)
        // The focus lands on the section the person is already in, and TalkBack says it is the current one.
        val active = binding.drawerItems.getChildAt(currentMenuIndex())
        active?.post { active.requestFocus() }
    }
    /** The row index of the current section inside the menu, as buildMenu lays it out. */
    private fun currentMenuIndex(): Int {
        val box = binding.drawerItems
        for (i in 0 until box.childCount) {
            val d = box.getChildAt(i).contentDescription?.toString().orEmpty()
            if (d.endsWith(getString(R.string.drawer_current))) return i
        }
        return 0
    }

    private fun closeDrawer() {
        if (binding.drawerLayout.isDrawerOpen(binding.drawerPanel)) binding.drawerLayout.closeDrawer(binding.drawerPanel, false)
    }

    /** Once per launch: if a newer release is published, ask with two plain buttons. A failed check says nothing. */
    private fun offerUpdateIfNewer() {
        com.maat.legal.update.UpdateScheduler.schedule(this)
        com.maat.legal.update.UpdateChecker.fetchLatest { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val info = r.getOrNull() ?: return@runOnUiThread
                if (!com.maat.legal.update.UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE)) return@runOnUiThread
                // The notification is the normal way to hear about a release: once per version, and
                // tapping it opens the release page. The dialog is only the fallback when the phone
                // will not show notifications.
                if (com.maat.legal.update.UpdateNotifier.notifyIfNew(this, info)) return@runOnUiThread
                val v = com.maat.legal.util.toArabicDigitsOf(info.versionCode)
                val d = androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.update_dialog_title)
                    .setMessage(getString(R.string.update_dialog_message, v, com.maat.legal.util.toArabicDigitsOf(BuildConfig.VERSION_CODE)))
                    .setPositiveButton(R.string.update_dialog_yes) { _, _ ->
                        startActivity(Intent(this, com.maat.legal.ui.SettingsActivity::class.java)
                            .putExtra(com.maat.legal.ui.SettingsActivity.EXTRA_AUTO_UPDATE, true))
                    }
                    .setNegativeButton(R.string.update_dialog_no, null)
                    .create()
                d.show()
                updateDialog = d
            }
        }
    }

    @Volatile var updateDialog: androidx.appcompat.app.AlertDialog? = null

    /** Joins the "updates" topic so a published release can notify this phone. Silent when Firebase is unavailable. */
    private fun subscribeToUpdates() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 72)
            }

com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("updates")
        } catch (e: Throwable) { }
    }

    private fun seedThenShowShell() {
        val appContext = applicationContext
        com.maat.legal.util.AppExecutors.diskIO.execute {
            var ok = true
            try {
                AssetJsonLoader(appContext).seedIfNeeded()
            } catch (e: Exception) {
                ok = false
                com.maat.legal.util.ErrorLog.record(appContext, "seed", e)
            }
            // Published corrections to the law text. Silent on every failure:
            // the bundled text stays as it is.
            com.maat.legal.data.LawUpdate.sync(appContext)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val fm = supportFragmentManager
                val tx = fm.beginTransaction()
                val fragments = listOf<Fragment>(
                    SearchFragment(), MemoFragment(), CasesFragment(),
                    com.maat.legal.ui.LegalLanguageFragment(), FavoritesFragment(),
                    com.maat.legal.ui.DefinitionsFragment()
                )
                fragments.forEachIndexed { i, f ->
                    tx.add(R.id.fragmentContainer, f, tags[i])
                    tx.hide(f)
                }
                tx.commitNow()
                showShell()
                if (!ok) {
                    // Seeding is one transaction, so on failure the previous content is
                    // still there. Keep the app usable and say what happened.
                    statusText = getString(R.string.load_failed)
                }
            }
        }
    }

    private fun showShell() {
        statusText = null
        buildMenu()
        select(current, announce = false)
    }

    /**
     * The menu, in the order the design gives: the sections first, then the account screens,
     * then settings and about. Recording is a teacher row only; the screen and the rules refuse
     * a student as well, so hiding it here is convenience, not the check.
     */
    private fun buildMenu() {
        val box = binding.drawerItems
        box.removeAllViews()
        val user = com.maat.legal.lessons.SubmissionService.backend.currentUser()
        val isTeacher = com.maat.legal.lessons.Accounts.isTeacher(this, user?.email)
        showAccount(user)
        val rows = ArrayList<MenuRow>()
        rows += MenuRow(getString(R.string.drawer_home), R.drawable.ic_home, tab = HOME)
        rows += MenuRow(getString(R.string.drawer_sections), R.drawable.ic_grid, tab = 0)
        // Recording belongs to the teacher account. The screen and the Firestore rules refuse a
        // student as well, so this row is convenience, never the check.
        if (isTeacher) rows += MenuRow(getString(R.string.drawer_record), R.drawable.ic_mic) {
            startActivity(Intent(this, com.maat.legal.ui.RecorderActivity::class.java))
        }
        rows += MenuRow(getString(R.string.drawer_cases), R.drawable.ic_gavel, tab = 2)
        rows += MenuRow(getString(R.string.drawer_memo), R.drawable.ic_note, tab = 1)
        rows += MenuRow(getString(R.string.drawer_lessons), R.drawable.ic_lesson, tab = 3)
        rows += MenuRow(getString(R.string.drawer_defs), R.drawable.ic_book, tab = 5)
        // «بحث ذكي» اتشال من القائمة: خانة البحث في الرئيسية هي الباب الوحيد للبحث، وبنك الأسئلة
        // ليه بنده. / "Smart search" is gone from the menu: the home search box is the one way in,
        // and the question bank has a row of its own.
        // بنك الأسئلة: بحث في صيغ الأسئلة المربوطة بالمواد، وكل نتيجة بتفتح المادة.
        // The question bank: search the question wordings linked to articles; a result opens the article.
        rows += MenuRow(getString(R.string.qbank_title), R.drawable.ic_search) {
            startActivity(Intent(this, com.maat.legal.ui.QbankActivity::class.java))
        }
        rows += MenuRow(getString(R.string.wtd_button), R.drawable.ic_help) {
            startActivity(Intent(this, com.maat.legal.ui.WhatToDoActivity::class.java))
        }
        rows += MenuRow(getString(R.string.drawer_records), R.drawable.ic_headphones) {
            startActivity(Intent(this, com.maat.legal.ui.LecturesActivity::class.java))
        }
        rows += MenuRow(getString(R.string.drawer_favorites), R.drawable.ic_bookmark, tab = 4)
        // الرسائل: للطالب «مراسلة المدرس»، وللمعلم صندوق الرسايل اللي جاتله.
        // Messages: "message the teacher" for a student, the inbox that came in for a teacher.
        if (user != null) rows += MenuRow(
            getString(if (isTeacher) R.string.drawer_messages_teacher else R.string.drawer_message_teacher),
            R.drawable.ic_note
        ) {
            startActivity(Intent(this, com.maat.legal.ui.MessagesActivity::class.java))
        }
        // Assignments belong to a student account; a teacher sets them, so the row is not theirs.
        if (user != null && !isTeacher) rows += MenuRow(getString(R.string.drawer_assign), R.drawable.ic_list) {
            startActivity(Intent(this, com.maat.legal.ui.AssignmentsActivity::class.java))
        }
        // إشعارات الطالب: الدرجات والملاحظات، وباب تاني غير باب الرسائل.
        // The student's notifications: grades and notes, a different door from the messages.
        if (user != null && !isTeacher) rows +=MenuRow(getString(R.string.drawer_notifications), R.drawable.ic_bookmark) {
            startActivity(Intent(this, com.maat.legal.ui.NotificationsActivity::class.java))
        }
        // تواصل الطلاب: بيبان للطالب والمعلم. المعلم بيدخل يشوف الدليل ويفتح ملف الطالب ويراسله،
        // والطالب بيضيف زمايله ويتابعهم.
        // Student contact: shown to a student and to a teacher. A teacher opens the directory, the
        // student's file and a message to them; a student adds and follows classmates.
        if (user != null) rows += MenuRow(getString(R.string.drawer_contacts), R.drawable.ic_list) {
            startActivity(Intent(this, com.maat.legal.ui.ContactsActivity::class.java))
        }
        // كود الحساب للطالب: المعلم مالوش كود، فالسطر مايبانش له.
        // The account code is for a student: a teacher has no code, so the row is not shown to them.
        if (user != null && !isTeacher) rows += MenuRow(getString(R.string.drawer_code), R.drawable.ic_check) {
            startActivity(Intent(this, com.maat.legal.ui.AccessCodeActivity::class.java))
        }
        // The two dashboards stay reachable for the accounts that own them; nobody else sees them.
        if (isTeacher) rows += MenuRow(getString(R.string.drawer_teacher_panel), R.drawable.ic_check) {
            startActivity(Intent(this, com.maat.legal.ui.TeacherActivity::class.java))
        }
        if (com.maat.legal.lessons.Accounts.isAdmin(this, user?.uid)) rows +=MenuRow(getString(R.string.drawer_admin_panel), R.drawable.ic_check) {
            startActivity(Intent(this, com.maat.legal.ui.AdminActivity::class.java))
        }
        rows.forEach { r ->
            val active = r.tab != null && r.tab == current
            box.addView(menuRowView(r, active))
        }
        // فاصل رفيع، وبعده شاشات الحساب الثلاثة بصوت أهدى، مثبتين تحت القائمة زي الملف.
        // A thin divider, then the three account screens in a quieter voice, pinned under the list
        // as the design file has them.
        val bottom = binding.drawerBottom
        bottom.removeAllViews()
        val divider = View(this)
        divider.setBackgroundColor(themeColor(R.attr.maatDivider))
        bottom.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).also {
            it.topMargin = dp(16); it.bottomMargin = dp(8)
        })
        // «الملف الشخصي» اتشال من تحت اللوحة كمان؛ مكانه صورة الحساب في أعلى الرئيسية.
        // "Profile" is gone from the foot of the panel too; its door is the account picture on home.
        listOf(
            MenuRow(getString(R.string.settings_button), R.drawable.ic_settings, muted = true) {
                startActivity(Intent(this, com.maat.legal.ui.SettingsActivity::class.java))
            },
            // صفحة المصادر: كل مصدر باسمه ورابطه في مكان واحد، مش متكرر في كل شاشة.
            // The sources page: every source with its name and link in one place, not repeated per screen.
            MenuRow(getString(R.string.sources_title), R.drawable.ic_book, muted = true) {
                startActivity(Intent(this, com.maat.legal.ui.SourcesActivity::class.java))
            },
            MenuRow(getString(R.string.about_button), R.drawable.ic_info, muted = true) {
                startActivity(Intent(this, com.maat.legal.ui.AboutActivity::class.java))
            }
        ).forEach { bottom.addView(menuRowView(it, false)) }
    }

    /** The account at the top of the menu: the name on one line, the address on its own line.*/
    private fun showAccount(user: com.maat.legal.lessons.SignedInUser?) {
        // «غير مسجل الدخول» بتتقال لما مفيش حساب خالص. حساب مسجل من غير اسم بيعرض بريده،
        // مش كلمة إنه مش مسجل — ده كان عيب الشاشة اللي الدكتور لقاه.
        // "Not signed in" is said only when there is no account at all. A signed-in account with
        // no saved name shows its address instead, never the not-signed-in wording, which is the
        // defect the doctor found.
        val name = when {
            user == null -> getString(R.string.profile_signed_out_short)
            user.name.isNotBlank() -> user.name
            user.email.isNotBlank() -> user.email
            else -> getString(R.string.drawer_no_name)
        }
        val email = user?.email.orEmpty()
        binding.drawerAccountName.text = name
        binding.drawerAccountEmail.text = email
        binding.drawerAccountEmail.visibility = if (email.isBlank()) View.GONE else View.VISIBLE
        binding.drawerAccount.contentDescription = getString(R.string.drawer_account_desc, name, email)
    }

    /**
     * بند واحد في القائمة. البند اللي إحنا فيه بيتحدد من الشاشة الحالية نفسها (r.tab == current)،
     * مش من آخر نقرة، فمفيش صف بيتحدد غلط بعد إغلاق وفتح. شكله: خلفية كريمي F4E7C6 من الثيم،
     * وحّد داخلي 1.2 ذهبي شفاف، وشريط 20×3 على 5 من اليسار، والنص بلون النص بوزن عريض.
     *
     * One menu row. The row we are in comes from the current screen itself (r.tab == current), not
     * from the last tap, so closing and opening never marks the wrong row. Its look: the theme's
     * cream fill, a 1.2dp translucent gold inner edge, a 20x3 bar 5dp from the left, and the label
     * in the text colour in bold.
     */
    private fun menuRowView(r: MenuRow, active: Boolean): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        // مساحة اللمس 48 على الأقل، والشكل زي ما سميرة كتبته.
        // A 48dp touch area at least, with the visual exactly as Samira wrote it.
        row.minimumHeight = dp(48)
        row.background = if (active) androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_drawer_item_active) else null
        row.isFocusable = true
        row.isClickable = true
        row.contentDescription = if (active) getString(R.string.drawer_current_line, r.label) else r.label

        // المحتوى جوه حشوة 14 أفقيًا و11 رأسيًا، عشان شريط البند المحدد يعدي على الحشوة ويقف على 5 من اليسار.
        // The content sits in 14dp horizontal and 11dp vertical padding, so the current-row bar can
        // reach the edge and stand 5dp from the left.
        val content = LinearLayout(this)
        content.orientation = LinearLayout.HORIZONTAL
        content.gravity = Gravity.CENTER_VERTICAL
        content.setPadding(dp(14), dp(11), dp(14), dp(11))
        // Icon first so it sits on the right in Arabic, then the label.
        val icon = ImageView(this)
        icon.setImageResource(r.icon)
        icon.imageTintList = android.content.res.ColorStateList.valueOf(
            themeColor(if (r.muted) R.attr.maatTextSecondary else R.attr.maatAccent2)
        )
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // الأيقونة 23 في البنود و20 في اللي تحت، والنص 15 في البنود و12.5 تحت.
        // The icon is 23dp in the rows and 20dp at the foot, the label 15 in the rows and 12.5 below.
        val iconSize = if (r.muted) 20 else 23
        content.addView(icon, LinearLayout.LayoutParams(dp(iconSize), dp(iconSize)).also { it.marginEnd = dp(14) })
        val label = TextView(this)
        label.setTextAppearance(if (r.muted) R.style.Maat_Caption else R.style.Maat_Subtitle)
        label.text = r.label
        label.textSize = if (r.muted) 12.5f else 15f
        // ألوان الملف للثيم الفاتح: أسفل اللوحة #8E8A7C والصف المحدد #3E3B33، والباقي لون النص؛
        // والكحلي بيفضل بتوكناته زي ما هي.
        // The design file's colours for the light theme: the foot of the panel #8E8A7C, the selected
        // row #3E3B33, and the rest the text colour; navy keeps its own tokens as they are.
        label.setTextColor(
            when {
                com.maat.legal.util.ThemeManager.isDark(this) -> themeColor(if (r.muted) R.attr.maatTextSecondary else R.attr.maatText)
                r.muted -> 0xFF8E8A7C.toInt()
                active -> 0xFF3E3B33.toInt()
                else -> themeColor(R.attr.maatText)
            }
        )
        if (active) label.setTypeface(label.typeface, Typeface.BOLD)
        content.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (active) {
            // الشريط في أقصى اليسار فعليًا: آخر عنصر في الصف، وفي العربي آخر عنصر هو الأيسر.
            // The bar at the physical far left: the last child of the row, which is the left in Arabic.
            val bar = View(this)
            bar.setBackgroundColor(themeColor(R.attr.maatAccent2))
            val barLp = LinearLayout.LayoutParams(dp(20), dp(3))
            barLp.marginEnd = dp(5)
            barLp.gravity = Gravity.CENTER_VERTICAL
            row.addView(bar, barLp)
        }

        row.setOnClickListener {
            closeDrawer()
            if (r.tab != null) select(r.tab) else r.open?.invoke()
        }
        return row
    }
    private fun themeColor(attr: Int): Int {
        val a = theme.obtainStyledAttributes(intArrayOf(attr))
        val c = a.getColor(0, 0)
        a.recycle()
        return c
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Called when the account changes, so the teacher and admin rows appear or disappear. */
    private fun refreshMenu() {
        buildMenu()
    }

    private fun select(index: Int, announce: Boolean = true, record: Boolean = true) {
        if (record && index != current && history.lastOrNull() != index) history.add(current)
        current = index
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        tags.forEachIndexed { i, tag ->
            val f = fm.findFragmentByTag(tag) ?: return@forEachIndexed
            if (i == index) tx.show(f) else tx.hide(f)
        }
        tx.commitNow()
        val home = index == HOME
        binding.homeContent.visibility = if (home) View.VISIBLE else View.GONE
        binding.fragmentContainer.visibility = if (home) View.GONE else View.VISIBLE
        syncBack()
        applyInsets()
        if (!home) (fm.findFragmentByTag(tags[index]) as?com.maat.legal.ui.Resettable)?.resetToRoot()
        if (announce && home) binding.homeContent.announceForAccessibility(getString(R.string.drawer_home))
        buildMenu()
    }

    /**
     * البحث الذكي من كارت الرئيسية أو من القائمة: الرئيسية، والمؤشر في خانة البحث.
     * Smart search from the home card or the menu: the home page, with the cursor in the search box.
     */
    private fun openSmartSearch() {
        select(HOME)
        searchFocus++
    }

    private fun searchActive() = query.isNotBlank() || rows.isNotEmpty()

    private fun clearSearch() {
        query = ""
        rows = emptyList()
        statusText = null
        syncBack()
    }

    private fun syncBack() {
        backCallback.isEnabled = current != HOME || history.isNotEmpty() || searchActive()
    }

    // ---------------------------------------------------------------- the one search

    /**
     * إذن الميكروفون وقت الاستخدام: بيتطلب أول ما المستخدم يدوس البحث بالصوت، مش عند فتح التطبيق.
     * The microphone permission at use time: asked when voice search is pressed, not when the app opens.
     */
    private val micLauncher =registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchVoice() else voiceDenied()
    }

    /** The phone's own speech recogniser, in Arabic. The app itself records nothing. */
    private val voiceLauncher =registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said =r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty ()
        if (r.resultCode == RESULT_OK && said.isNotEmpty()) {
            query = said
            runSearch()
        } else if (r.resultCode == RESULT_OK) {
            statusText = getString(R.string.smart_voice_empty)
        }
    }

    /**
     * البحث بالصوت: بيطلب الإذن الأول لو مش ممنوح، وبعدها يفتح الميكروفون.
     * Voice search: asks for the permission first when it is not granted, then opens the microphone.
     */
    internal fun startVoice() {
        if (com.maat.legal.util.MicPermission.granted(this)) { launchVoice(); return }
        statusText = getString(R.string.voice_need_permission)
        binding.homeContent.announceForAccessibility(statusText.orEmpty())
        micLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    /**
     * بعد الرفض: البحث بالصوت بيقول إنه محتاج الميكروفون، والكتابة شغالة زي ما هي،
     * والرفض النهائي بيوديه إعدادات التطبيق.
     *
     * After a refusal: voice search says it needs the microphone, typing keeps working, and a
     * permanent refusal offers the app's settings.
     */
    internal fun voiceDenied(permanent: Boolean =com.maat.legal.util.MicPermission.permanentlyDenied(this)) {
        statusText = getString(R.string.voice_permission_denied)
        binding.homeContent.announceForAccessibility(statusText.orEmpty())
        if (permanent) com.maat.legal.util.MicPermission.askForSettings(this)
    }

    private fun launchVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.smart_voice_prompt))
        try { voiceLauncher.launch(i) } catch (e: Exception) {
            statusText = getString(R.string.smart_voice_unavailable)
        }
    }

    /** السطر اللي الشاشة بتقوله دلوقتي، عشان الاختبارات تقرا اللي قارئ الشاشة بيقراه. */
    /** The line the screen is saying now, so tests read what a screen reader reads. */
    internal val homeStatus: String get() = statusText.orEmpty()

    /**
     * Types a question into the home box and searches it, for the render tests that photograph
     * the screen. It takes the same path the box takes; nothing else changes.
     */
    internal fun searchAsTypedForTest(q: String) {
        query = q
        runSearch()
    }

    /** Runs the one search on the home page itself: nothing opens, the results come under the box. */
    private fun runSearch() {
        val q = query.trim()
        (getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(binding.homeContent.windowToken, 0)
        if (q.isEmpty()) {
            rows = emptyList()
            statusText = getString(R.string.smart_enter_query)
            return
        }
        val id = ++requestId
        searching = true
        statusText = getString(R.string.smart_searching)
        val ctx = applicationContext
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val defs = com.maat.legal.util.SearchIndex.definitions(ctx)
            val isDefinition = defs.isDefinitionQuestion(q)
            val answer = if (isDefinition) defs.find(q, 1) else emptyList()
            val hits = try {
                // The corpus is read back from SQLite and indexed once per visit, not once per
                // search. Reading all 4,799 articles on every press was the heaviest thing the
                // app did, and it threw away work it had already done.
                // الفهرس بيتعمل مرة واحدة في عمر العملية، فلفّة الشاشة مش بتعيد بناءه.
                // The index is built once per process, so a rotation does not rebuild it.
                com.maat.legal.util.SearchIndex.engine(ctx).search(q, 20)
            } catch (e: Exception) { null }
            // A law whose text is not in the app yet says so. It is checked on every search, not
            // only when nothing was found: articles of a similarly named law are not the answer to
            // a question about the law that is missing.
            val missing = try {
                com.maat.legal.util.LawPresence.missingTextLaw(q, com.maat.legal.data.Db.content(ctx).getAllLaws())
            } catch (e: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed || id != requestId) return@runOnUiThread
                searching = false
                showSearch(isDefinition, answer, hits, missing)
                syncBack()
            }
        }
    }

    /**
     * A definition question is answered from the teaching sections, and only a strong article
     * match is shown beside it. A definition the bundled content does not hold says so; the
     * unrelated statutes that used to fill the screen are not shown at all.
     */
    private fun showSearch(
        isDefinition: Boolean,
        answer: List<DefinitionSearch.Answer>,
        hits: List<SmartSearch.Hit>?,
        missingLaw: com.maat.legal.model.LawDocument? = null
    ) {
        if (missingLaw != null) {
            rows = listOf(
                HomeRow(
                    text = getString(R.string.law_text_missing, missingLaw.lawTitle, missingLaw.statusLine),
                    secondary = true
                )
            )
            statusText = getString(R.string.law_text_missing_count)
            return
        }
        if (!isDefinition) { showHits(hits, missingLaw); return }
        if (answer.isEmpty()) {
            // The doctor's decision: a question that reads like a term question is still answered
            // with the articles that govern it, never with "no definition" and an empty screen.
            val governing = hits?.filter { it.score > 0.0 }.orEmpty()
            if (governing.isNotEmpty()) {
                rows = governing.map { h -> articleRow(h.article) }
                statusText = getString(R.string.smart_no_definition_articles)
                return
            }
            showHits(hits, missingLaw)
            return
        }
        val a = answer.first()
        val list = ArrayList<HomeRow>()
        val defId = a.definitionId
        list += HomeRow(
            text = getString(R.string.smart_definition_row, a.heading, a.paragraphs.joinToString("\n")),
            description = getString(R.string.smart_definition_row_desc, a.heading, a.paragraphs.joinToString(" ")),
            onClick = {
                if (defId != null) {
                    startActivity(Intent(this, DefinitionActivity::class.java).putExtra(DefinitionActivity.EXTRA_ID, defId))
                } else {
                    startActivity(Intent(this, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, a.lessonId))
                }
            }
        )
        if (a.sourceLine.isNotBlank()) list += HomeRow(text =getString(R.string.defs_source_line, a.sourceLine), secondary = true)
        a.verificationNote?.let { list += HomeRow(text = it, secondary = true) }
        if (defId == null) list += HomeRow(text = getString(R.string.smart_definition_from, a.lessonTitle), secondary = true)
        // The definition first, then the articles that actually match, under their own heading.
        val related = hits?.filter { it.score > 0.0 }?.take(3).orEmpty()
        if (related.isNotEmpty()) {
            list += HomeRow(text = getString(R.string.smart_related_heading), header = true)
            related.forEach { h -> list += articleRow(h.article) }
        }
        rows = list
        statusText = getString(R.string.smart_definition_found)
    }

    private fun showHits(hits: List<SmartSearch.Hit>?, missingLaw:com.maat.legal.model.LawDocument? = null) {
        if (hits == null) {
            rows = emptyList()
            statusText = getString(R.string.smart_error)
            return
        }
        if (hits.isEmpty()) {
            if (missingLaw != null) {
                rows = listOf(
                    HomeRow(
                        text = getString(R.string.law_text_missing, missingLaw.lawTitle, missingLaw.statusLine),
                        secondary = true
                    )
                )
                statusText = getString(R.string.law_text_missing_count)
                return
            }
            rows = emptyList()
            statusText = getString(R.string.smart_none)
            return
        }
        rows = orderHits(hits, query).map { h -> articleRow(h.article) }
        statusText = getString(R.string.smart_count, hits.size.toArabicDigits())
    }

    /**
     * When the question names an article number, the articles with that number are put at the top
     * of the list, whatever the ranking said. The law name in the question decides which of them
     * comes first among those.
     */
    private fun orderHits(hits: List<SmartSearch.Hit>, q: String): List<SmartSearch.Hit> {
        val parsed = ArticleReference.parse(q) ?: return hits
        val n = parsed.number
        return hits.sortedByDescending { h ->
            val number = h.article.articleNumber.trimStart('0').ifEmpty { "0" }
            // )١٠ الرقم لازم يطابق نفسه، مش يكون جزء من رقم تاني (مادة ١ مش مادة.
            // The number must match exactly, not sit inside another (article 1 is not article 10).
            if (number == n) 1 else 0
        }
    }

    /** One sentence per result so TalkBack reads it as a single item. */
    private fun articleRow(a: LawArticle): HomeRow {
        val flat = (if (a.marker.isNotBlank()) "(${a.marker}) " else "").plus(a.bodyText).replace(Regex("\\s+"), " ").trim()
        val opening = if (flat.length > OPENING) flat.substring(0, flat.lastIndexOf(' ', OPENING).let { if (it < 40) OPENING else it }) + "…" else flat
        val sentence = getString(R.string.smart_row, a.lawTitle, a.displayNumber, opening)
        return HomeRow(text = sentence, description = sentence, onClick = { ArticleActions.showArticle(this, a) })
    }

    // نتيجة شاشة جوجل بترجع للنشاط، وبنمررها لشاشة الدخول اللي طلبتها.
    // Google's answer comes back to the activity, and it is handed to the sign-in screen that asked.
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        com.maat.legal.ui.AuthPrompt.onActivityResult(this, requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        // الحساب مطلوب دايمًا، مش بس أول ما يكون فيه اتصال: الشاشة بتظهر حتى والإنترنت مقطوع،
        // وهي اللي بتقول إن أول تسجيل دخول محتاج إنترنت.
        // The account is always required, not only while there is a connection: the screen shows even
        // offline, and it is the one that says the first sign-in needs the internet.
        if (com.maat.legal.lessons.SubmissionService.backend.currentUser() == null) {
            com.maat.legal.ui.AuthPrompt.require(this) { refreshMenu() }
        }
        buildMenu()
        com.maat.legal.lessons.Accounts.sync(applicationContext) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    buildMenu()
                    // الدور ممكن يوصل من السحابة بعد ما التاب اترسم (الدكتور بيوافق على معلم والتطبيق
                    // مفتوح)، فشاشة المنهج المفتوحة بتترسم تاني بدل ما تفضل بشكل طالب لحد ما يتفتح التاب
                    // من جديد.
                    // The role can arrive from the cloud after the tab was drawn (the doctor approves a
                    // teacher while the app is open), so the open curriculum screen is drawn again instead
                    // of staying in the student's shape until the tab is opened anew.
                    val open = supportFragmentManager.findFragmentByTag(tags.getOrNull(current) ?: "")
                    if (open is com.maat.legal.ui.LegalLanguageFragment) open.refreshRole()
                }
            }
        }
    }

    override fun onDestroy() {
        // الفهرس بيفضل عايش بعد الشاشة: مش بيتصفّر مع اللفّة، ولا بيتمسح مع الإغلاق.
        // The index outlives the screen: it is not dropped on a rotation and not cleared on close.
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CURRENT, current)
    }

    companion object {
        private const val KEY_CURRENT = "current_tab"
        /** The home tab has no fragment: it is the question and the one search box. */
        private const val HOME = 6
        private const val OPENING = 150
        const val EXTRA_GO_HOME = "maat_go_home"
        const val EXTRA_OPEN_MENU = "maat_open_menu"
    }
}
