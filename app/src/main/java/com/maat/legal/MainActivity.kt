package com.maat.legal

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box as ComposeBox
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.fragment.app.Fragment
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.databinding.ActivityMainBinding
import com.maat.legal.ui.BaseActivity
import com.maat.legal.ui.CasesFragment
import com.maat.legal.ui.FavoritesFragment
import com.maat.legal.ui.MemoFragment
import com.maat.legal.ui.SearchFragment
import com.maat.legal.ui.SessionGuard
import com.maat.legal.ui.compose.HomeActions
import com.maat.legal.ui.compose.HomeRow
import com.maat.legal.ui.compose.HomeScreen
import com.maat.legal.ui.compose.HomeState
import com.maat.legal.ui.compose.MaatTheme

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
    /** حشوة أسفل القائمة الأصلية من التخطيط، وحافة شريط التنقل بتتضاف عليها. */
    /** The drawer's own bottom padding from the layout, with the navigation bar's edge added. */
    private var drawerPadBottom = 0

    // The home screen's state. Compose reads these, so a change here redraws the screen.
    internal var query by mutableStateOf("")
    internal var searching by mutableStateOf(false)
    internal var statusText by mutableStateOf<String?>(null)
    internal var rows by mutableStateOf<List<HomeRow>>(emptyList())
    private var padTop by mutableStateOf(0)
    private var padBottom by mutableStateOf(0)
    /** عدّ اد طلب البحث الذكي: بينقله لخانة البحث في الرئيسية. / The smart-search request counter that moves to the home box. */
    private var searchFocus by mutableStateOf(0)

    internal var requestId = 0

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
            onGuided = { select(3) },
            onSmart = { openSmartSearch() },
            // كرة «المحفوظات» بتفتح تاب المحفوظات، والصورة الرمزية بتفتح الملف الشخصي.
            // The saved chip opens the saved tab; the avatar opens the profile.
            onSaved = { select(4) },
            onProfile = { requireAccount { startActivity(Intent(this, com.maat.legal.ui.ProfileActivity::class.java)) } }
        )
    }

    /**
     * نوع صاحب الحساب، وبيتاخد من طبقة النصوص الواحدة. المذكر هو الاحتياطي.
     * The account holder's gender, taken from the one text layer. Masculine is the fallback.
     */
    private fun isFemale(): Boolean =
        com.maat.legal.util.GenderText.isFemale(this, com.maat.legal.lessons.SubmissionService.backend.currentUser()?.uid)

    /** تحية الصفحة: كلمة مرحبا واسم صاحب الحساب، وفاضية لما مفيش حساب مسجل. */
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

    internal lateinit var binding: ActivityMainBinding
    private val tags = listOf("search", "memo", "cases", "lessons", "favorites", "defs")
    internal var current = HOME
    /** هل «باقي القائمة» مفتوح؟ بيتقفل مع كل فتح أو قفل للقائمة. / Is "the rest of the list" open? Reset on every open and close. */
    internal var menuExpanded = false
    /** الشل اتأجل لحد ما النشاط يرجع؟ / Is the shell waiting for the activity to come back? */
    internal var shellPending = false
    /** هل التجهيز اللي اتأجل كان فاشل؟ / Did the deferred preparation fail? */
    internal var shellPendingSeedFailed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.app_name)
        // توكن الجهاز: الـWorker بيبعت المكالمة الجاية للجهاز ده بالظبط، فبيتكتب كل مرة التطبيق يفتح.
        // The device token: the Worker rings this exact phone, so it is written every time the app opens.
        com.maat.legal.calls.DeviceTokens.sync(applicationContext)
        // Every launch and every return opens on the home question, never where the person left off.
        current = HOME
        // الخلفية: تدرّج الصفحة من السمة، مرة واحدة لكل الشاشات اللي جوه التطبيق.
        // The backdrop: the page gradient from the theme, once for every screen inside the app.
        binding.pageBackdrop.setContent {
            com.maat.legal.ui.compose.MaatTheme { com.maat.legal.ui.compose.PageBackdrop() }
        }

        binding.homeContent.setContent {
            MaatTheme {
                // على التابلت الرئيسية ما بتتمدّدش على العرض كله: المحتوى بيتحدّد بأقصى عرض للمقاس
                // (values / values-sw600dp / values-sw720dp) وبيتوسّط في النص. على الموبايل الحد
                // أوسع من الشاشة نفسها، فالشكل ما بيتغيّرش ولا نقطة.
                // On a tablet the home page does not stretch across the whole width: the content is
                // capped at the size class's max width (values / values-sw600dp / values-sw720dp) and
                // centred. On a phone the cap is wider than the screen itself, so the look does not
                // change by a dp.
                val maxWidth = with(LocalDensity.current) {
                    this@MainActivity.resources.getDimension(R.dimen.content_max_width).toDp()
                }
                ComposeBox(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    ComposeBox(Modifier.fillMaxHeight().widthIn(max = maxWidth)) {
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
            }
        }

        onBackPressedDispatcher.addCallback(this, backCallback)
        drawerPadBottom = binding.drawerPanel.paddingBottom
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val b = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            insetTop = b.top
            insetBottom = maxOf(b.bottom, ime.bottom)
            applyInsets()
            // قاع القائمة بياخد حافة شريط التنقل، فـ«حول التطبيق» ما يبقاش مغطي (سميرة، الجولة
            // التانية، البند ٤). الحشوة الأصلية محفوظة، فإعادة الحساب ما بتكدّسش الزيادة.
            // The foot of the menu takes the navigation bar's edge so "About" is never covered
            // (Samira, round two, item 4). The layout's own padding is kept, so a recompute never
            // stacks the extra space.
            binding.drawerPanel.setPadding(
                binding.drawerPanel.paddingLeft,
                binding.drawerPanel.paddingTop,
                binding.drawerPanel.paddingRight,
                drawerPadBottom + b.bottom
            )
            insets
        }
        binding.drawerAccount.setOnClickListener {
            closeDrawer()
            requireAccount { startActivity(Intent(this, com.maat.legal.ui.ProfileActivity::class.java)) }
        }
        com.maat.legal.util.ErrorLog.install(applicationContext)
        // الجولة أولًا، ثم سؤال التحديث، فلا يقطع السؤال الجولة في أول دقيقة. والاستثناء: داخل من
        // إشعار تحديث، فالسؤال أولًا والجولة في الفتحة اللي بعدها.
        // The tour first, then the update question, so the question never cuts the tour short. The
        // exception is a launch from the update notification: the question first, the tour next time.
        val fromUpdate = intent?.getBooleanExtra(EXTRA_FROM_UPDATE, false) == true
        if (intent != null) intent.removeExtra(EXTRA_FROM_UPDATE)
        if (savedInstanceState == null && (fromUpdate || !showTourIfFirstRun())) offerUpdateIfNewer()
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

    /**
     * الميزات اللي محتاجة حساب: بتفتح شاشة الدخول المشتركة اللي في التطبيق كله، وبعد الدخول بتنفّذ
     * اللي اتطلب وبتعيد بناء القائمة. اللي مش محتاج حساب — الموسوعة والبحث والملاحظات والمحفوظات
     * والتعريفات — مابيعديش من هنا خالص.
     *
     * The features that need an account: the shared sign-in screen the whole app uses opens, and after
     * signing in the request runs and the menu is rebuilt. What needs no account — the encyclopedia,
     * search, notes, saved articles and definitions — never passes through here.
     */
    internal fun requireAccount(then: () -> Unit) {
        com.maat.legal.ui.AuthPrompt.require(this) { refreshMenu(); then() }
    }

    /** هل فيه حساب مسجل دلوقتي. / Whether an account is signed in right now. */
    internal fun signedIn(): Boolean =
        com.maat.legal.lessons.SubmissionService.backend.currentUser() != null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_GO_HOME, false)) {
            history.clear()
            if (::binding.isInitialized && supportFragmentManager.findFragmentByTag(tags[0]) != null) select(HOME, announce = false, record = false) else current = HOME
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_MENU, false)) binding.root.post { openDrawer() }
        // سؤال جاي من شاشة تانية (بنك الأسئلة): الرئيسية بتفتح والسؤال بيتدور عليه على طول.
        // A question coming from another screen (the question bank): the home page opens and the
        // question runs at once.
        val asked = intent.getStringExtra(EXTRA_SEARCH_QUERY).orEmpty().trim()
        if (asked.isNotEmpty()) {
            select(HOME, announce = false)
            query = asked
            runSearch()
        }
        intent.removeExtra(EXTRA_GO_HOME); intent.removeExtra(EXTRA_OPEN_MENU); intent.removeExtra(EXTRA_SEARCH_QUERY)
    }

    override fun onStart() {
        super.onStart()
        // اللي اتأجل من الفتحة الأولى: المحتوى جهز والحالة كانت متحفظة، فالشل بيتفتح دلوقتي.
        // What waited from the first launch: the content was ready while the state was saved, so
        // the shell opens now.
        if (shellPending) {
            shellPending = false
            attachShellWhenPossible(shellPendingSeedFailed)
        }
        // Back after a long absence: the home screen, and a fresh trail of screens.
        if (SessionGuard.consumeHomeRequest()) {
            history.clear()
            closeDrawer()
            if (current != HOME && supportFragmentManager.findFragmentByTag(tags[0]) != null) select(HOME, announce = false, record = false)
        }
    }

    /**
     * سؤال التحديث عند الفتح: شاشة كاملة ([com.maat.legal.ui.UpdatePromptActivity]) بتعرض الجديد
     * والإصلاحات قبل «نعم» و«لا»، وبتظهر مرة واحدة في الفتحة. «لا» بتقفلها لباقي الفتحة، والفتحة
     * الجديدة بتسأل تاني زي الأول.
     *
     * The update question on launch: a full screen ([com.maat.legal.ui.UpdatePromptActivity]) that
     * shows what is new and what was fixed before "yes" and "no", and comes once per run. "No"
     * shuts it for the rest of the run, and the next launch asks again as before.
     */
    internal fun offerUpdateIfNewer() {
        if (com.maat.legal.update.UpdateCenter.promptDeclined) return
        com.maat.legal.update.UpdateScheduler.schedule(this)
        com.maat.legal.update.UpdateChecker.fetchLatest { r ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val info = r.getOrNull() ?: return@runOnUiThread
                if (!com.maat.legal.update.UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE)) return@runOnUiThread
                // ممكن يكون المستخدم ضغط «لا» والرد وصل بعده.
                // The user may have pressed "no" while this answer was on its way.
                if (com.maat.legal.update.UpdateCenter.promptDeclined) return@runOnUiThread
                startActivity(com.maat.legal.ui.UpdatePromptActivity.intent(this, info))
            }
        }
    }

    /**
     * هل الفتحة دي فتحت الجولة. الفحص بيقراه بدل ما يخمّن ترتيب النشاطات المفتوحة، لأن الشاشة
     * بتفتح أكتر من intent عند الفتح (طلب إذن الإشعارات منها)، وترتيبهم في محاكي الفحص مش مضمون.
     *
     * Whether this launch opened the tour. The test reads it instead of guessing the order of the
     * started activities, because the screen starts more than one intent on open - the notifications
     * permission request among them - and their order in the test's shadow is not guaranteed.
     */
    @Volatile internal var tourOpened = false

    /** سؤال التحديث مؤجل لحد ما الجولة تقفل. / The update question waits until the tour closes. */
    private var offerUpdateAfterTour = false

    /** هل الجولة لسه ما اتعرضتش في النسخة دي. / Whether the tour has not been shown for this version yet. */
    private fun tourIsNew(): Boolean =
        com.maat.legal.guide.GuideCatalog.VERSION >
            com.maat.legal.data.PreferencesManager(this).guideSeenVersion

    /**
     * الجولة تُفتح مرة واحدة بعد أول فتح، وقبل أي مطالبة بحساب، لأنها تعرض ما يمكن عمله الآن.
     * ترجع صحيح لما تفتح، فيأتي حوار التحديث بعدها لا قبلها.
     *
     * The tour opens once after the first launch and before any account prompt, because it shows what
     * can be done now. It returns true when it opens, so the update dialog comes after it, not before.
     */
    private fun showTourIfFirstRun(): Boolean {
        if (!tourIsNew()) return false
        tourOpened = true
        offerUpdateAfterTour = true
        tourLauncher.launch(Intent(this, com.maat.legal.ui.GuideTourActivity::class.java))
        return true
    }

    /**
     * لما الجولة تقفل يرجع هنا، فيُعرض سؤال التحديث بعدها. الربط بالنتيجة أضمن من `onResume`، لأن
     * `onResume` بتشتغل مرة قبل ما شاشة الجولة تفتح أصلًا.
     *
     * When the tour closes, control comes back here and the update question follows. Binding to the
     * result is safer than `onResume`, which fires once before the tour screen has even opened.
     */
    private val tourLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        if (offerUpdateAfterTour) {
            offerUpdateAfterTour = false
            offerUpdateIfNewer()
        }
    }

    /** Joins the "updates" topic so a published release can notify this phone. Silent when Firebase is unavailable. */
    private fun subscribeToUpdates() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 72)
            }

com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("updates")
        } catch (e: Throwable) {
            com.maat.legal.util.ErrorLog.record(this, "updates_topic", e)
        }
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
            runOnUiThread { attachShellWhenPossible(seedFailed = !ok) }
        }
    }

    /**
     * الشل بيتفتح على طول، أو بيستنى لحد ما النشاط يرجع لو الحالة اتحفظت والمحتوى لسه بيجهّز.
     * الكوميت بعد `onSaveInstanceState` بيرمي `IllegalStateException` وبيوقّع العملية كلها، وده اللي
     * كان بيحصل لما حد يخرج من التطبيق وهو بيفتح أول مرة.
     *
     * The shell opens now, or waits until the activity comes back if the state was saved while the
     * content was still being prepared. Committing after `onSaveInstanceState` throws
     * `IllegalStateException` and takes the whole process down, which is what happened when someone
     * left the app during its first launch.
     */
    internal fun attachShellWhenPossible(seedFailed: Boolean) {
        if (isFinishing || isDestroyed) return
        if (supportFragmentManager.isStateSaved) {
            shellPending = true
            shellPendingSeedFailed = seedFailed
            return
        }
        attachShell(seedFailed)
    }

    /** شاشات الشل مرة واحدة، وبعدها الواجهة. / The shell's screens once, then the interface. */
    private fun attachShell(seedFailed: Boolean) {
        val fm = supportFragmentManager
        if (fm.findFragmentByTag(tags[0]) == null) {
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
        }
        showShell()
        if (seedFailed) {
            // Seeding is one transaction, so on failure the previous content is
            // still there. Keep the app usable and say what happened.
            statusText = getString(R.string.load_failed)
        }
    }

    private fun showShell() {
        statusText = null
        buildMenu()
        select(current, announce = false)
        // شاشة جاية بسؤال جاهز (بنك الأسئلة بيفتح البحث في المواد): الرئيسية بتفتح والسؤال بيتدور
        // عليه على طول، فالنتيجة هي اللي بتظهر مش صفحة فاضية.
        // A screen that arrives with a ready question (the question bank opens the article search):
        // the home page opens and the question runs at once, so the results show instead of a blank page.
        val asked = intent?.getStringExtra(EXTRA_SEARCH_QUERY).orEmpty().trim()
        if (asked.isNotEmpty()) {
            intent.removeExtra(EXTRA_SEARCH_QUERY)
            select(HOME, announce = false)
            query = asked
            runSearch()
        }
    }

    internal fun select(index: Int, announce: Boolean = true, record: Boolean = true) {
        // الحالة اتحفظت (النشاط في الخلفية): أي كوميت هنا بيرمي وبيوقّع التطبيق، والشاشة هتترسم
        // لما النشاط يرجع. / The state is saved (the activity is in the background): any commit here
        // throws and takes the app down, and the screen is drawn when the activity comes back.
        if (supportFragmentManager.isStateSaved) return
        // الدروس والامتحانات محتاجة حساب: التاب بيتقفل قبل ما يترسم، وشاشة الدرس نفسها بتحرس
        // الدروس كمان لأي طريق تاني بيوصلها.
        // Lessons and exercises need an account: the tab is gated before it is drawn, and the lesson
        // screen guards itself too for any other way in.
        if (index == LESSONS && !signedIn()) {
            requireAccount { select(index, announce, record) }
            return
        }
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

    internal fun syncBack() {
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
    internal val homeStatus: String get() = statusText.orEmpty()

    /**
     * Types a question into the home box and searches it, for the render tests that photograph
     * the screen. It takes the same path the box takes; nothing else changes.
     */
    internal fun searchAsTypedForTest(q: String) {
        query = q
        runSearch()
    }

    // نتيجة شاشة جوجل بترجع للنشاط، وبنمررها لشاشة الدخول اللي طلبتها.
    // Google's answer comes back to the activity, and it is handed to the sign-in screen that asked.
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        com.maat.legal.ui.AuthPrompt.onActivityResult(this, requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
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
        internal const val HOME = 6
        /** تاب الدروس في [tags]: دروس وامتحانات، ومحتاج حساب. / The lessons tab in [tags]; it needs an account. */
        internal const val LESSONS = 3
        internal const val OPENING = 150
        const val EXTRA_GO_HOME = "maat_go_home"
        /** سؤال جاي من شاشة تانية يتدور عليه في المواد. / A question from another screen, searched in the articles. */
        const val EXTRA_SEARCH_QUERY = "maat_search_query"
        const val EXTRA_OPEN_MENU = "maat_open_menu"
        /** فتحة جاية من إشعار تحديث: الحوار قبل الجولة. / A launch from the update notification: dialog before the tour. */
        const val EXTRA_FROM_UPDATE = "maat_from_update"
    }
}
