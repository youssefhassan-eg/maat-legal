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
import androidx.recyclerview.widget.LinearLayoutManager
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.FragmentSearchBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.model.LawDocument
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.ArabicTextNormalizer
import com.maat.legal.util.toArabicDigits
import java.util.concurrent.Executors

/**
 * Encyclopedia: browse section -> law -> article, or type in the box to search
 * every law at once. Typing always wins over browsing; clearing the box returns
 * to the browse level the user was on.
 */
class SearchFragment : BaseFragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!
    private val adapter = RowAdapter()
    private val io = Executors.newSingleThreadExecutor()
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

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = scheduleRefresh()
        })
        binding.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { refresh(); true } else false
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
        io.execute {
            val db = LegalDatabaseHelper.getInstance(ctx)
            val result: () -> Unit = try {
                when {
                    query.isNotBlank() -> {
                        val found = db.searchArticles(query, null)
                        ({ showSearch(query, found) })
                    }
                    sec == null -> {
                        val sections = db.getSections()
                        ({ showSections(sections) })
                    }
                    lw == null -> {
                        val laws = db.getLawsInSection(sec)
                        ({ showLaws(sec, laws) })
                    }
                    else -> {
                        val arts = db.searchArticles(null, lw.lawId, 100000)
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
                if (moveFocus && !searching) AccessibilityHelper.focusFor(binding.heading)
            }
        }
    }

    private fun backRow(textRes: Int) =
        Row(text = getString(textRes), onClick = { goBack() })

    private fun showSections(sections: List<com.maat.legal.model.LawSection>) {
        binding.heading.setText(R.string.heading_sections)
        adapter.submit(sections.map { s ->
            Row(
                text = getString(R.string.section_row, s.title, getString(R.string.section_laws_count, s.lawCount.toArabicDigits())),
                onClick = { section = s.title; law = null; binding.searchInput.setText(""); refresh(moveFocus = true) }
            )
        })
        binding.resultCount.text = getString(R.string.sections_count, sections.size.toArabicDigits())
    }

    private fun coverage(l: LawDocument): String = when {
        l.articleCount == 0 -> getString(R.string.coverage_none)
        l.totalArticles > l.articleCount ->
            getString(R.string.coverage_partial, l.articleCount.toArabicDigits(), l.totalArticles.toArabicDigits())
        l.totalArticles == 0 ->
            getString(R.string.coverage_unknown, l.articleCount.toArabicDigits())
        else -> getString(R.string.coverage_full, l.articleCount.toArabicDigits(), l.totalArticles.toArabicDigits())
    }

    private fun showLaws(sec: String, laws: List<LawDocument>) {
        binding.heading.text = getString(R.string.heading_laws, sec)
        val rows = ArrayList<Row>()
        rows += backRow(R.string.back_to_sections)
        laws.forEach { l ->
            val name = if (l.instrument.isNotBlank()) "${l.lawTitle}، ${l.instrument}" else l.lawTitle
            val head = if (l.statusWarn) "[لم يبدأ سريانه] $name" else name
            val ver = if (l.verification.isNotBlank()) "\nحالة التحقق: ${l.verification}" else ""
            rows += Row(text = "$head\n${coverage(l)}$ver", onClick = { law = l; refresh(moveFocus = true) })
        }
        adapter.submit(rows)
        binding.resultCount.text = getString(R.string.laws_count, laws.size.toArabicDigits())
    }

    private fun showArticles(l: LawDocument, arts: List<LawArticle>) {
        binding.heading.text = if (l.instrument.isNotBlank()) "${l.lawTitle}، ${l.instrument}" else l.lawTitle
        val rows = ArrayList<Row>()
        rows += backRow(R.string.back_to_laws)
        // Status first, then where the text came from and how far it is verified.
        if (l.statusLine.isNotBlank()) rows += Row(text = l.statusLine, isHeader = l.statusWarn)
        val src = when (l.sourceOfficial) { 1 -> "المصدر رسمي"; 0 -> "المصدر غير رسمي"; else -> "المصدر غير محدد" }
        val head = StringBuilder(src)
        if (l.verification.isNotBlank()) head.append("، حالة التحقق: ").append(l.verification)
        if (l.lastVerifiedAt.isNotBlank()) head.append("، آخر تحقق: ").append(l.lastVerifiedAt)
        head.append(".")
        if (l.notices.isNotBlank()) head.append("\n").append(l.notices)
        rows += Row(text = head.toString())
        arts.forEach { a -> rows += articleRow(a, withLaw = false) }
        adapter.submit(rows)
        binding.resultCount.text = coverage(l)
    }

    private fun articleRow(a: LawArticle, withLaw: Boolean): Row {
        val preview = a.text.take(140) + if (a.text.length > 140) "…" else ""
        val title = (if (withLaw) "${a.lawTitle} - ${a.displayNumber}" else a.displayNumber) +
            (if (a.marker.isNotBlank()) " [${a.marker}]" else "")
        val shown = if (a.text.isBlank()) a.bodyText.take(140) else preview
        return Row(text = "$title\n$shown", onClick = { ArticleActions.showArticle(requireContext(), a) })
    }

    private fun showSearch(query: String, results: List<LawArticle>) {
        binding.heading.setText(R.string.heading_encyclopedia)
        adapter.submit(results.map { articleRow(it, withLaw = true) })
        val numberLookup = ArabicTextNormalizer.looksLikeArticleNumber(query)
        val key = ArabicTextNormalizer.articleNumberSearchKey(query)
        val exact = results.any { ArabicTextNormalizer.articleNumberSearchKey(it.articleNumber) == key }
        binding.resultCount.text = when {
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
