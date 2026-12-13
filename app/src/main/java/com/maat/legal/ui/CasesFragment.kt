package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.maat.legal.R
import com.maat.legal.data.Db
import com.maat.legal.databinding.FragmentCasesBinding
import com.maat.legal.model.CassationRuling
import com.maat.legal.model.CassationSummary
import com.maat.legal.util.AppExecutors
import com.maat.legal.util.toArabicDigits
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * شاشة السوابق القضائية: بحث في أحكام محكمة النقض (١١٣٥ حكم) برقم الطعن والسنة والتصنيف وكلمة في
 * النص، وفتح الحكم بنصه الكامل، وتحتها أحكام المحكمة الدستورية العليا اللي كانت في الشاشة.
 *
 * The case-law screen: a search over the 1135 Court of Cassation rulings by appeal number, year,
 * classification and a word in the text, opening a ruling with its full text, with the Supreme
 * Constitutional Court rulings the screen already had underneath.
 */
class CasesFragment : BaseFragment() {

    private var _binding: FragmentCasesBinding? = null
    private val binding get() = _binding!!

    /** صفوف الشاشة الحالية؛ القائمة تُرسم بالكومبوز من هذه القيمة وحدها. */
    /** The rows on screen; the Compose list is drawn from this single value. */
    private val rows = androidx.compose.runtime.mutableStateOf<List<Row>>(emptyList())
    private val main = Handler(Looper.getMainLooper())
    /** One thread for this screen's lifetime. A new pool per load leaked a thread per visit.*/
    private val io = Executors.newSingleThreadExecutor()

    /** آخر بحث اتكتب، عشان الرد اللي بييجي متأخر ما يستبدلش نتيجة أحدث منه. */
    /** The last search typed, so a late answer never replaces a newer result. */
    @Volatile private var lastQuery = ""

    /** أحكام المحكمة الدستورية العليا، زي ما الشاشة كانت بتحملها. */
    /** The Supreme Constitutional Court rulings, as the screen already loaded them. */
    private var landmarks: List<Case> = emptyList()

    private val searchDelay = Runnable { runSearch(binding.rulingsSearch.text.toString()) }

    private data class Case(
        val id: String,
        val title: String,
        val court: String,
        val number: String,
        val year: String,
        val sessionDate: String,
        val ruling: String,
        val correction: String?,
        val explanation: String?,
        val sourceUrl: String,
        val sourceLabel: String,
        /** صفحة الحكم على موقع مركز الذاكرة والمعرفة، أو نص فاضي لما لسه مفيش رابط. */
        val mksegyptUrl: String
    )

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentCasesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.setContent {
            com.maat.legal.ui.compose.MaatTheme {
                com.maat.legal.ui.compose.CaseCards(rows.value)
            }
        }

        // البحث بيمشي بعد آخر حرف بشوية، مش مع كل حرف: الفهرس بيتسأل مرة واحدة.
        // The search runs a moment after the last letter, not on every letter: one index query.
        binding.rulingsSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                main.removeCallbacks(searchDelay)
                main.postDelayed(searchDelay, SEARCH_DELAY_MS)
            }
        })
        binding.rulingsSearch.setOnEditorActionListener { _, _, _ ->
            main.removeCallbacks(searchDelay)
            runSearch(binding.rulingsSearch.text.toString())
            true
        }

        val ctx = requireContext().applicationContext
        val store = Db.rulings(ctx)
        // تقدّم الاستيراد بيوصل من الاستيراد اللي الشاشة دي بتبدأه تحت، ومن أي استيراد شغال بالفعل.
        // Import progress arrives from the import this screen starts below, and from any import
        // already running.
        store.progressListener = { done, total ->
            main.post {
                if (_binding == null) return@post
                showProgress(done, total)
                // آخر حكم: القائمة بتتحدّث لوحدها بدل ما المستخدم يقفل الشاشة ويفتحها.
                // The last ruling: the list refreshes itself instead of the person closing and reopening.
                if (total > 0 && done >= total) runSearch(binding.rulingsSearch.text.toString())
            }
        }

        io.execute {
            landmarks = try { load(ctx) } catch (e: Exception) { emptyList() }
            val ready = store.isImported()
            main.post { if (_binding != null) onLandmarksLoaded(ready) }
        }
        // الاستيراد بيبدأ أول ما الشاشة تتفتح، مش مع بداية التطبيق: ١١٣٥ حكم مش شغل البداية،
        // وباقي الشاشات مش بتستناه. لو المستخدم قفل الشاشة في النص، الشغل بيكمل على diskIO
        // والفتحة الجاية بتلاقيه خلص.
        // The import starts the first time this screen opens, not at app start: 1135 rulings are not
        // startup work, and no other screen waits for them. Closing the screen mid-import leaves the
        // work running on diskIO, and the next open finds it done.
        if (store.autoImportOnOpen && !store.isImported() && !store.importRunning) {
            showProgress(0, 0)
            AppExecutors.diskIO.execute {
                try {
                    store.importIfNeeded()
                } catch (e: Exception) {
                    com.maat.legal.util.ErrorLog.record(ctx, "rulings-import", e)
                    main.post { if (_binding != null) onImportFailed() }
                }
            }
        }
    }

    /**
     * الشاشة بترسم اللي عندها على طول: أحكام الدستورية بتظهر حتى لو استيراد النقض لسه ماخلصش.
     * The screen draws what it has at once: the constitutional rulings show even while the Cassation
     * import has not finished.
     */
    private fun onLandmarksLoaded(ready: Boolean) {
        binding.rulingsProgress.visibility =
            if (ready || !Db.rulings(requireContext().applicationContext).importRunning) View.GONE else View.VISIBLE
        runSearch(binding.rulingsSearch.text.toString())
    }

    /** لو الأصل نفسه مش مقروء: الشاشة بتقول كده، وأحكام الدستورية تفضل معروضة. */
    /** When the asset itself cannot be read: the screen says so, and the constitutional rulings stay. */
    private fun onImportFailed() {
        if (_binding == null) return
        binding.rulingsProgress.visibility = View.VISIBLE
        binding.rulingsProgressText.setText(R.string.rulings_import_failed)
        binding.rulingsBar.isIndeterminate = false
        binding.rulingsBar.progress = 0
    }

    /** شريط التقدّم: النسبة، ونص بيتقري بلغة مفهومة، ومش بيتكلم مع كل حكم. */
    /** The progress bar: a percentage and a spoken line, and it does not talk on every ruling. */
    private fun showProgress(done: Int, total: Int) {
        if (_binding == null) return
        binding.rulingsProgress.visibility = View.VISIBLE
        if (total <= 0) {
            binding.rulingsBar.isIndeterminate = true
            binding.rulingsProgressText.setText(R.string.rulings_importing)
            return
        }
        val percent = (done.toLong() * 100 / total).toInt().coerceIn(0, 100)
        binding.rulingsBar.isIndeterminate = false
        binding.rulingsBar.progress = percent
        binding.rulingsProgressText.text = getString(R.string.rulings_import_progress, percent.toArabicDigits())
    }

    /**
     * البحث في الأحكام، ولو الخانة فاضية الأحدث الأول وتحتها أحكام الدستورية.
     * Search the rulings; a blank box shows the newest first with the constitutional rulings under them.
     */
    private fun runSearch(query: String) {
        lastQuery = query
        val ctx = requireContext().applicationContext
        val store = Db.rulings(ctx)
        val localLandmarks = landmarks
        io.execute {
            val results = try { store.search(query) } catch (e: Exception) { emptyList<CassationSummary>() }
            main.post {
                if (_binding == null || lastQuery != query) return@post
                binding.rulingsProgress.visibility =
                    if (store.isImported() || !store.importRunning) View.GONE else View.VISIBLE
                rows.value = buildRows(results, localLandmarks, query.isBlank())
                binding.resultCount.text = getString(R.string.rulings_count, results.size.toArabicDigits())
            }
        }
    }

    /**
     * صفوف الشاشة: نتائج البحث الأول، وتحتها قسم أحكام الدستورية. مفيش عنوان فوق النتائج، لأن سطر
     * العدد بيقول كام حكم؛ وسطر «مفيش نتيجة» بيظهر لما يكون فيه سؤال متكتب ومفيش رد.
     *
     * The screen rows: the search results first, then the constitutional section. No title above the
     * results, because the count line already says how many; the "nothing matched" line shows only
     * when a question was typed and nothing answered it.
     */
    private fun buildRows(
        results: List<CassationSummary>,
        landmarks: List<Case>,
        showLandmarks: Boolean
    ): List<Row> {
        val out = ArrayList<Row>(results.size + landmarks.size + 2)
        if (results.isEmpty() && !showLandmarks) {
            out.add(Row(getString(R.string.rulings_empty), kind = RowKind.SECONDARY))
        }
        results.forEach { r ->
            val classification = if (r.classifications.isEmpty()) {
                getString(R.string.ruling_no_classification)
            } else {
                r.classifications.joinToString("، ")
            }
            val joint = if (r.jointGroup != null) " · " + getString(R.string.ruling_joint_line) else ""
            val title = r.title.toArabicDigits()
            val meta = classification + joint + " · " + getString(R.string.ruling_sheet_date, r.issueDate.toArabicDigits())
            out.add(
                Row(
                    text = "$title\n$meta",
                    description = getString(R.string.ruling_row_desc, title, meta),
                    kind = RowKind.NAV,
                    onClick = { open(r.id) }
                )
            )
        }
        if (showLandmarks && landmarks.isNotEmpty()) {
            out.add(Row(getString(R.string.rulings_landmark_h), kind = RowKind.HEADER))
            sorted(landmarks).forEach { c ->
                val title = c.title.toArabicDigits().replace("قضائية دستورية", "قضائية\u00A0دستورية")
                val line = "${c.court}، جلسة ${c.sessionDate}".toArabicDigits()
                out.add(
                    Row(
                        text = "$title\n$line",
                        description = getString(R.string.case_row_desc, title, c.court, c.sessionDate.toArabicDigits()),
                        kind = RowKind.NAV,
                        onClick = { show(c) }
                    )
                )
            }
        }
        return out
    }

    /** الأحدث الأول: طالب الحقوق بيدخل السوابق عايز أحدث الأحكام، وبعدها بالأرقام لو نفس السنة. */
    /** Newest first: a law student opening the case law wants the latest rulings, then by number. */
    private fun sorted(cases: List<Case>): List<Case> =
        cases.sortedWith(
            compareByDescending<Case> { it.year.toIntOrNull() ?: 0 }
                .thenByDescending { it.number.toIntOrNull() ?: 0 }
        )

    /** نصوص الصفوف المعروضة الآن، بترتيبها. يستخدمها اختبار الرسم. */
    /** The row texts on screen, in order. Used by the render test. */
    fun rowTextsForTest(): List<String> = rows.value.map { it.text }

    /** يضغط أول صف يحتوي على النص المطلوب. يستخدمه اختبار الرسم. */
    /** Clicks the first row whose text contains [text]. Used by the render test. */
    fun clickRowForTest(text: String): Boolean {
        // أول صف بيتضغط فعلًا: عنوان القسم مش زرار، فالنقر بيتخطاه للصف اللي بعده.
        // The first row that actually opens: a section title is not a button, so a click skips it.
        val row = rows.value.firstOrNull { it.text.contains(text) && it.onClick != null } ?: return false
        row.onClick?.invoke() ?: return false
        return true
    }

    private fun load(ctx: android.content.Context): List<Case> {
        val json = ctx.assets.open("cases/landmark_cases.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(json).optJSONArray("cases") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Case(
                id = o.optString("case_id"),
                title = o.optString("title"),
                court = o.optString("court"),
                number = o.optString("case_number"),
                year = o.optString("judicial_year"),
                sessionDate = o.optString("session_date"),
                ruling = o.optString("ruling"),
                correction = o.optString("correction_note").takeIf { it.isNotBlank() },
                explanation = o.optString("explanation").takeIf { it.isNotBlank() },
                sourceUrl = o.optString("source_url"),
                sourceLabel = o.optString("source_label"),
                mksegyptUrl = o.optString("mksegypt_url")
            )
        }
    }

    private fun show(c: Case) {
        CaseSheet.show(requireContext(), CaseSheet.Data(
            c.title, c.court, c.number, c.year, c.sessionDate, c.ruling, c.correction, c.explanation, c.sourceUrl, c.sourceLabel, c.mksegyptUrl
        ))
    }

    /** فتح الحكم بنصه الكامل: النص بيتقري من الجدول وقت الفتح، مش بيتحفظ في القائمة. */
    /** Open a ruling with its full text: the text is read from the table on open, not kept in the list. */
    private fun open(id: Long) {
        val ctx = requireContext().applicationContext
        val store = Db.rulings(ctx)
        io.execute {
            val ruling = try { store.byId(id) } catch (e: Exception) { null } ?: return@execute
            val siblings = try { store.siblingsOf(id, ruling.jointGroup ?: "") } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                CassationSheet.show(requireContext(), ruling, siblings)
            }
        }
    }

    override fun onDestroyView() {
        main.removeCallbacks(searchDelay)
        Db.rulings(requireContext().applicationContext).progressListener = null
        _binding = null
        super.onDestroyView()
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val SEARCH_DELAY_MS = 250L
    }
}
