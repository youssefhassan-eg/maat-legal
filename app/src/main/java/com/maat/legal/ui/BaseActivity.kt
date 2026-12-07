package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.maat.legal.R
import com.maat.legal.util.ThemeManager

/**
 * Every screen applies the chosen theme and text size, and rebuilds itself when they change.
 * Every screen except the home screen also gets the same top bar: a back arrow that is always
 * there, and the screen's name as a large title. The arrow does what the phone's back button does.
 */
open class BaseActivity : AppCompatActivity() {
    private var appliedSignature = ""
    private var topTitle: TextView? = null

    /** عنوان الشاشة وهي على المضيف الواحد. / The screen title while it is on the single host. */
    private val hostTitle = mutableStateOf<CharSequence>("")

    /** The home screen draws its own header. */
    protected open val showTopBar: Boolean = true

    /** A screen that must not be left by the "come back after a while" rule (the recorder).*/
    protected open val resetsToHome: Boolean = true

    override fun attachBaseContext(newBase: Context) {
        // اللغة الأول، وبعدها حجم الخط، فالنصوص بتتقري من ملف اللغة الصح بالحجم المختار.
        // Language first, then text size, so the words come from the right language file at the
        // chosen size.

        // النوع بعد اللغة، فالنص المختار من ملف اللغة الصح بيتحوّل لصيغة المؤنث لو المستخدمة أنثى.
        // Gender after language, so the text picked from the right language file is turned into the
        // feminine form when the user is female.
        super.attachBaseContext(
            com.maat.legal.util.GenderText.gendered(
                ThemeManager.wrap(com.maat.legal.util.AppLanguage.wrap(newBase))
            )
        )
    }

    /** اللغة اللي الشاشة اتفتحت بيها، عشان نعرف لو اتغيرت وهي في الخلفية. */
    /** The language this screen opened in, so a change made while it was away is noticed. */
    private var openedLanguage = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeManager.theme(this).style)
        // الخط المختار بيتطبق قبل أي رسم، وإلا الشاشة هتبني بالخط القديم.
        // The chosen font is applied before anything draws, or the screen builds with the old one.
        ThemeManager.applyFontOverlay(this)
        appliedSignature = ThemeManager.signature(this)
        openedLanguage = com.maat.legal.util.AppLanguage.current(this)
        super.onCreate(savedInstanceState)
        // شريط التنقل السفلي بياخد لون خلفية التطبيق بدل الرمادي الافتراضي، والشاشة بتمتد تحت
        // أشرطة النظام (edge-to-edge) زي ما الملف بيطلب؛ الهوامش بتيجي من مستمع الـinsets اللي
        // في كل شاشة.
        // The bottom navigation bar takes the app's background colour instead of the default grey,
        // and the screen runs under the system bars (edge-to-edge) as the file asks; the margins come
        // from the insets listener every screen already installs.
        applyWindowChrome()
    }

    /**
     * شريط التنقل السفلي: لون خلفية التطبيق، وبلا طبقة رمادية فوقه، وأيقونات على حسب الوضع،
     * والواجهة بتمتد تحت أشرطة النظام. بيتنادى عند الفتح وعند كل رجوع للشاشة، لأن النظام بيرجّع
     * إعداداته الافتراضية في حالات (إعادة بناء الشاشة، تغيير الوضع، رجوع من شاشة تانية).
     *
     * The bottom navigation bar: the app's background colour, no grey scrim over it, icons that suit
     * the mode, and the screen running under the system bars. It is applied on open and on every
     * return to the screen, because the platform restores its defaults in some cases (a rebuild, a
     * mode change, coming back from another screen).
     */
    private fun applyWindowChrome() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = Tiles.color(this, R.attr.maatBg)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            // بلا طبقة رمادية فوق اللون في الأندرويد الحديث. / No grey scrim over the colour on newer Android.
            window.isNavigationBarContrastEnforced = false
        }
        // أيقونات الشريط غامقة على الخلفية الفاتحة وفاتحة على الداكنة، عشان تبان.
        // The bar's icons are dark on the light background and light on the dark one, so they show.
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightNavigationBars = !ThemeManager.isDark(this)
    }

    override fun onStart() {
        super.onStart()
        if (SessionGuard.consumeHomeRequest() && resetsToHome && this !is com.maat.legal.MainActivity) {
            startActivity(
                Intent(this, com.maat.legal.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(com.maat.legal.MainActivity.EXTRA_GO_HOME, true)
            )
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        applyWindowChrome()
        if (appliedSignature != ThemeManager.signature(this)) return recreate()
        // لو اللغة اتغيرت والشاشة دي رجعت للمقدمة، بتتعاد باللغة الجديدة.
        // When the language changed and this screen is back in front, it reopens in the new one.
        val languageNow = com.maat.legal.util.AppLanguage.current(this)
        if (openedLanguage.isNotEmpty() && openedLanguage != languageNow) {
            openedLanguage = languageNow
            recreate()
        }
    }

    // ---------------------------------------------------------------- top bar

    override fun setContentView(layoutResID: Int) {
        setContentView(layoutInflater.inflate(layoutResID, null))
    }

    override fun setContentView(view: View?) {
        // كل شاشة بتقعد على تدرّج الصفحة، سواء كان ليها شريط علوي أو لأ.
        // Every screen sits on the page gradient, with a top bar or without one.
        super.setContentView(if (view != null) com.maat.legal.ui.compose.maatPage(this, if (showTopBar) wrap(view) else view) else view)
    }
    override fun setContentView(view: View?, params: ViewGroup.LayoutParams?) {
        setContentView(view)
    }

    override fun onTitleChanged(title: CharSequence?, color: Int) {
        super.onTitleChanged(title, color)
        topTitle?.text = title
        hostTitle.value = title ?: ""
    }

    // ------------------------------------------------------------ one Compose host

    /**
     * شاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد بدل فيوز فوق فيوز فوق
     * كومبوز. الشاشات اللي بتستخدم دي مابتدفعش تلات حسابات قياس، وقارئ الشاشة بيقرا طبقة واحدة.
     *
     * A screen on one Compose host: the backdrop, the bar and the content in a single composition
     * instead of Views over Views over Compose. A screen that uses this pays one measure pass, and
     * the screen reader reads one layer.
     */
    protected fun setScreenContent(titleTag: String? = null, content: @Composable () -> Unit) {
        hostTitle.value = title ?: ""
        val host = ComposeView(this).apply {
            setContent {
                com.maat.legal.ui.compose.MaatTheme {
                    com.maat.legal.ui.compose.MaatScreenShell(
                        title = hostTitle.value,
                        showTopBar = showTopBar,
                        onBack = { onBackPressedDispatcher.onBackPressed() },
                        onMenu = { openMenuFromAnyScreen() },
                        titleTag = titleTag
                    ) { content() }
                }
            }
        }
        super.setContentView(host)
    }

    /**
     * زر القائمة بيفتح قائمة الرئيسية، ومن أي شاشة تانية بيفتح الرئيسية على القائمة — نفس اللي
     * ScreenBar كان بيعمله بالحرف.
     *
     * The menu button opens the home screen's menu, and from any other screen it opens the home
     * screen with the menu showing — exactly what ScreenBar did.
     */
    private fun openMenuFromAnyScreen() {
        val main = this as? com.maat.legal.MainActivity
        if (main != null) {
            main.openMenu()
        } else {
            startActivity(
                Intent(this, com.maat.legal.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(com.maat.legal.MainActivity.EXTRA_OPEN_MENU, true)
            )
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun wrap(content: View): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.id = R.id.screenRoot
        val bar = ScreenBar(this)
        bar.text = title
        topTitle = bar.titleView
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }
        return root
    }
}
