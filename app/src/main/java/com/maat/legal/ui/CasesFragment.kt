package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import com.maat.legal.R
import com.maat.legal.util.toArabicDigits
import com.maat.legal.databinding.FragmentCasesBinding
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * The case law screen. Every entry is a real ruling of the Supreme Constitutional Court of Egypt,
 * copied verbatim from the court's official site; the ruling text is shown exactly as published,
 * and the explanation sits in its own labelled section so the two are never mixed.
 */
class CasesFragment : BaseFragment() {

    private var _binding: FragmentCasesBinding? = null
    private val binding get() = _binding!!
    /**
     * صفوف الشاشة الحالية؛ القائمة تُرسم بالكومبوز من هذه القيمة وحدها.
     * The rows on screen; the Compose list is drawn from this single value.
     */
    private val rows = androidx.compose.runtime.mutableStateOf<List<Row>>(emptyList())
    private val main = Handler(Looper.getMainLooper())
    /** One thread for this screen's lifetime. A new pool per load leaked a thread per visit.*/
    private val io = Executors.newSingleThreadExecutor()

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
        /** The ruling's page on the Knowledge and Memory Centre site, or empty when there is no link yet. */
        val mksegyptUrl: String
    )

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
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
        val ctx = requireContext().applicationContext
        io.execute {
            val cases = try { load(ctx) } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                rows.value = (
                    if (cases.isEmpty()) listOf(
                        Row(getString(R.string.cases_empty_title), kind = RowKind.SECONDARY),
                        Row(getString(R.string.cases_empty_body), kind = RowKind.SECONDARY)
                    ) else sorted(cases).map { c ->
                        // الأرقام عربية زي باقي الشاشات، و«قضائية دستورية» بتفضل كلمة واحدة فمبتنزلش لوحدها.
                        // The digits are Arabic like the rest of the app, and "قضائية دستورية" stays one
                        // unit so it never drops alone onto a line of its own.
                        val title = c.title.toArabicDigits().replace("قضائية دستورية", "قضائية\u00A0دستورية")
                        val line = "${c.court}، جلسة ${c.sessionDate}".toArabicDigits()
                        Row(
                            text = "$title\n$line",
                            description = getString(R.string.case_row_desc, title, c.court, c.sessionDate.toArabicDigits()),
                            kind = RowKind.NAV,
                            onClick = { show(c) }
                        )
                    }
                )
            }
        }
    }

    /**
     * الأحدث الأول: طالب الحقوق بيدخل السوابق عايز أحدث الأحكام، وبعدها بالأرقام لو نفس السنة.
     * Newest first: a law student opening the case law wants the latest rulings, then by number
     * within the same year.
     */
    private fun sorted(cases: List<Case>): List<Case> =
        cases.sortedWith(
            compareByDescending<Case> { it.year.toIntOrNull() ?: 0 }
                .thenByDescending { it.number.toIntOrNull() ?: 0 }
        )

    /**
     * نصوص الصفوف المعروضة الآن، بترتيبها. يستخدمها اختبار الرسم.
     * The row texts on screen, in order. Used by the render test.
     */
    fun rowTextsForTest(): List<String> = rows.value.map { it.text }

    /**
     * يضغط أول صف يحتوي على النص المطلوب. يستخدمه اختبار الرسم.
     * Clicks the first row whose text contains [text]. Used by the render test.
     */
    fun clickRowForTest(text: String): Boolean {
        val row = rows.value.firstOrNull { it.text.contains(text) } ?: return false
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

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
