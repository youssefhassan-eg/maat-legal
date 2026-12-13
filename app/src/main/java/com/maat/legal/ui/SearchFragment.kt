package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import com.maat.legal.R
import com.maat.legal.databinding.FragmentSearchBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.model.LawDocument
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.ArabicTextNormalizer
import com.maat.legal.util.toArabicDigits
import com.maat.legal.model.LawBadge

/**
 * Encyclopedia: browse section -> law -> article, or type in the box to search
 * every law at once. Typing always wins over browsing; clearing the box returns
 * to the browse level the user was on.
 */
class SearchFragment : BaseFragment(), Resettable {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!
    /** The rows the screen is showing. The list is drawn in Compose from this one value. */
    private val rows = androidx.compose.runtime.mutableStateOf<List<Row>>(emptyList())
    // البحث بيمشي على مشغّل التطبيق المشترك، مش على مشغّل خاص بالشاشة: مشغّل جوه شاشة بيفضل
    // بره الطابور المشترك، وترتيبه مع باقي الشغل على الجهاز بيبقى مش معروف.
    // The search runs on the app's shared executor instead of a pool of the screen's own: a pool
    // inside a screen sits outside the shared queue, and its place among the device's work is
    // unknown.
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var requestId = 0

    private var section: String? = null
    private var law: LawDocument? = null
    private var lastShownLevel = -1

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = goBack()
    }

    override val headingView: View? get() = _binding?.heading
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.setContent {
            com.maat.legal.ui.compose.MaatTheme {
                com.maat.legal.ui.compose.BrowseList(rows.value)
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        // الكلام في الخانة بيتغيّر حسب النوع من طبقة النصوص الواحدة: «ابحث» و«ابحثي».
        // The wording in the box follows the person's gender from the one text layer: "ابحث" and "ابحثي".
        binding.searchInput.hint = com.maat.legal.util.GenderText.pick(
            requireContext(),
            com.maat.legal.lessons.SubmissionService.backend.currentUser()?.uid,
            R.string.search_hint,
            R.string.search_hint_female
        )
        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = scheduleRefresh()
        })
        binding.searchInput.setOnEditorActionListener { _, actionId, event ->
            val enter = event != null && event.keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH || enter) { refresh(); true } else false
        }
        binding.searchInput.setOnKeyListener { _, keyCode, ev ->
            if (keyCode == android.view.KeyEvent.KEYCODE_ENTER && ev.action ==android.view.KeyEvent.ACTION_UP) { refresh(); true }
            else keyCode == android.view.KeyEvent.KEYCODE_ENTER
        }
        refresh()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        updateBack()
    }
    private val searching: Boolean
        get() = binding.searchInput.text?.toString()?.isNotBlank() == true

    private fun level(): Int = when {
        section == null -> 0
        law == null -> 1
        else -> 2
    }

    private fun updateBack() {
        backCallback.isEnabled = _binding != null && !isHidden && !searching && level() > 0
    }

    override fun resetToRoot() {
        section = null
        law = null
        _binding?.searchInput?.setText("")
        refresh()
    }

    /** Steps one level up (law to laws, laws to sections). True when it did, so the activity does not also leave the tab. */
    fun consumeBack(): Boolean {
        if (_binding == null || isHidden || searching || level() == 0) return false
        goBack()
        return true
    }

    private fun goBack() {
        if (law != null) law = null else section = null
        refresh(moveFocus = true)
    }

    private fun scheduleRefresh() {
        pending?.let { main.removeCallbacks(it) }
        pending = Runnable { refresh() }.also { main.postDelayed(it, 350) }
    }

    private fun refresh(moveFocus: Boolean = false) {
        val b = _binding ?: return
        val query = b.searchInput.text?.toString().orEmpty()
        val id = ++requestId
        val ctx = requireContext().applicationContext
        val sec = section
        val lw = law
        com.maat.legal.util.AppExecutors.diskIO.execute {
            val content = com.maat.legal.data.Db.content(ctx)
            val search = com.maat.legal.data.Db.search(ctx)
            val result: () -> Unit = try {
                when {
                    query.isNotBlank() -> {
                        val found = search.searchArticles(query, null)
                        // A law whose text is not in the app yet says so, and other laws' articles
                        // are not offered as if they were its text.
                        val missing = com.maat.legal.util.LawPresence.missingTextLaw(query, content.getAllLaws())
                        ({ showSearch(query, found, missing) })
                    }
                    sec == null -> {
                        val sections = content.getSections()
                        ({ showSections(sections) })
                    }
                    lw == null -> {
                        val laws = content.getLawsInSection(sec)
                        ({ showLaws(sec, laws) })
                    }
                    else -> {
                        val arts = search.searchArticles(null, lw.lawId, 100000)
                        ({ showArticles(lw, arts) })
                    }
                }
            } catch (e: Exception) {
                ({ showSearch(query, emptyList()) })
            }
            main.post {
                if (_binding == null || id != requestId) return@post
                result()
                updateBack()
                if (moveFocus && !searching) AccessibilityHelper.focusFor(binding.heading.titleView)
            }
        }
    }

    private fun backRow(textRes: Int) =
        Row(text = getString(textRes), onClick = { goBack() })

    private fun showSections(sections: List<com.maat.legal.model.LawSection>) {
        binding.heading.setText(R.string.heading_sections)
        // No count next to a section: a number of laws reads as a claim about the section itself.
        publish(sections.map { s ->
            Row(
                text = s.title,
                kind = RowKind.NAV,
                onClick = { section = s.title; law = null; binding.searchInput.setText(""); refresh(moveFocus = true) }
            )
        })
        binding.resultCount.text = getString(R.string.sections_count, sections.size.toArabicDigits())
    }

    /** The texts of the rows on screen right now, in order. Used by the render test. */
    fun rowTextsForTest(): List<String> = rows.value.map { it.text }

    /** Clicks the first row whose text contains [text]. Used by the render test. */
    fun clickRowForTest(text: String): Boolean {
        val row = rows.value.firstOrNull { it.text.contains(text) } ?: return false
        row.onClick?.invoke() ?: return false
        return true
    }

    /** Hands the built rows to the Compose list. */
    private fun publish(list: List<Row>) {
        rows.value = list
    }

    private fun coverage(l: LawDocument): String = when {
        l.articleCount == 0 -> getString(R.string.coverage_none)
        l.totalArticles > l.articleCount ->
            getString(R.string.coverage_partial, l.articleCount.toArabicDigits(), l.totalArticles.toArabicDigits())
        l.totalArticles == 0 ->
            getString(R.string.coverage_unknown, l.articleCount.toArabicDigits())
        else -> getString(R.string.coverage_full, l.articleCount.toArabicDigits(), l.totalArticles.toArabicDigits())
    }

    /** The law's own verification line, or a plain statement that none is recorded, then the advice. */
    private fun verificationLine(l: LawDocument): String =
        (if (l.verification.isNotBlank()) l.verification.trim().trimEnd('.', ' ') + ". "
         else getString(R.string.verification_unrecorded) + ". ") +getString(R.string.review_advice)

    private fun showLaws(sec: String, laws: List<LawDocument>) {
        // A section name may already start with "القوانين"; "القوانين: القوانين الضريبية" reads clumsy.
        binding.heading.text = if (sec.trim().startsWith(getString(R.string.heading_laws_prefix))) sec.trim()
        else getString(R.string.heading_laws, sec)
        val rows = ArrayList<Row>()
        laws.forEach { l ->
            val name = if (l.instrument.isNotBlank()) "${l.lawTitle}، ${l.instrument}" else l.lawTitle
            // اللافتة من حالة القانون نفسه: «لم يبدأ سريانه» للقانون اللي لسه ما بدأش، و«نص غير
            // مقابَل» للساري اللي نصه ما اتقابلش. الاتنين مش حاجة واحدة.
            // The badge comes from the law's own state: "not yet in force" for a law that has not
            // started, "text not compared" for an in-force law whose text was never checked.
            val head = LawBadge.prefix(l.inForce, l.statusWarn) + name
            // The list carries only the count; the law's verification line (what was actually
            // compared, and the advice to check the gazette) appears once, on the law screen, so no
            // flat "not reviewed" claim can contradict a law whose text really was compared.
            // A law with no text in the app carries its own recorded notice in the list, so it can
            // never be mistaken for a law that is simply short.
            val empty = if (l.articleCount == 0 && l.notices.isNotBlank()) "\n${l.notices}" else ""
            rows += Row(text = "$head\n${coverage(l)}$empty", kind = RowKind.NAV, onClick = { law = l; refresh(moveFocus = true) })
        }
        publish(rows)
        binding.resultCount.text = getString(R.string.laws_count, laws.size.toArabicDigits())
    }

    private fun showArticles(l: LawDocument, arts: List<LawArticle>) {
        binding.heading.text = if (l.instrument.isNotBlank()) "${l.lawTitle}، ${l.instrument}" else l.lawTitle
        val rows = ArrayList<Row>()
        // Status first, then where the text came from and how far it is verified.
        if (l.statusLine.isNotBlank()) rows += Row(text = l.statusLine, isHeader =l.statusWarn)
        val src = when (l.sourceOfficial) { 1 -> "المصدر رسمي"; 0 -> "المصدر غير رسمي"; else -> "المصدر غير محدد" }
        val head = StringBuilder(src).append("، ").append(verificationLine(l))
        if (l.lastVerifiedAt.isNotBlank()) head.append("، آخر مطابقة: ").append(l.lastVerifiedAt)
        if (l.notices.isNotBlank()) head.append("\n").append(l.notices)
        rows += Row(text = head.toString())
        arts.forEach { a -> rows += articleRow(a, withLaw = false) }
        publish(rows)
        binding.resultCount.text = coverage(l)
    }

    private fun articleRow(a: LawArticle, withLaw: Boolean): Row {
        val preview = a.text.take(140) + if (a.text.length > 140) "…" else ""
        val title = LawBadge.prefix(a.lawInForce, a.lawWarning.isNotBlank()) +
            (if (withLaw) "${a.lawTitle} - ${a.displayNumber}" else a.displayNumber) +
            (if (a.marker.isNotBlank()) " [${a.marker}]" else "")
        val shown = if (a.text.isBlank()) a.bodyText.take(140) else preview
        return Row(text = "$title\n$shown", onClick = { ArticleActions.showArticle(requireContext(), a) })
    }

    private fun showSearch(query: String, results: List<LawArticle>, missing:com.maat.legal.model.LawDocument? = null) {
        binding.heading.setText(R.string.heading_encyclopedia)
        val rows = ArrayList<Row>()
        if (missing != null) {
            // The question named a law with no text in the app: say so and stop there.
            rows += Row(text = getString(R.string.law_text_missing, missing.lawTitle, missing.statusLine))
            publish(rows)
            binding.resultCount.text = getString(R.string.law_text_missing_count)
            return
        }
        rows += results.map { articleRow(it, withLaw = true) }
        publish(rows)
        val numberLookup = ArabicTextNormalizer.looksLikeArticleNumber(query)
        val key = ArabicTextNormalizer.articleNumberSearchKey(query)
        val exact = results.any { ArabicTextNormalizer.articleNumberSearchKey(it.articleNumber) == key }
        binding.resultCount.text = when {
            missing != null -> getString(R.string.law_text_missing_count)
            numberLookup && !exact && results.isEmpty() ->
                getString(R.string.article_missing, query.trim().toArabicDigits())
            numberLookup && !exact ->
                getString(R.string.article_missing_with_results, query.trim().toArabicDigits(), results.size.toArabicDigits())
            results.isEmpty() && query.isNotBlank() -> getString(R.string.search_no_results)
            else -> getString(R.string.search_count, results.size)
        }
    }

    override fun onDestroyView() {
        pending?.let { main.removeCallbacks(it) }
        backCallback.isEnabled = false
        _binding = null
        super.onDestroyView()
    }

}
