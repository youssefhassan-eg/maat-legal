package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.maat.legal.R
import com.maat.legal.databinding.FragmentDefinitionsBinding
import com.maat.legal.lessons.DefinitionRepository
import com.maat.legal.util.toArabicDigitsOf
import java.util.concurrent.Executors

/**
 * «التعريفات»: every legal definition the app holds, grouped by the part of the first-year course
 * it belongs to. Each entry opens full screen with its definition and the exact source it was
 * copied from, and an entry that was only read by OCR says so instead of pretending it was checked.
 */
class DefinitionsFragment : BaseFragment(), Resettable {

    private var _binding: FragmentDefinitionsBinding? = null
    private val binding get() = _binding!!
    /**
     * صفوف الشاشة الحالية؛ القائمة تُرسم بالكومبوز من هذه القيمة وحدها.
     * The rows on screen; the Compose list is drawn from this single value.
     */
    private val rows = androidx.compose.runtime.mutableStateOf<List<Row>>(emptyList())
    private val main = Handler(Looper.getMainLooper())

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
        _binding = FragmentDefinitionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.setContent {
            com.maat.legal.ui.compose.MaatTheme {
                com.maat.legal.ui.compose.BrowseList(rows.value)
            }
        }
        load()
    }

    override fun resetToRoot() { load() }

    /** خيط واحد للتحميل بيتقفل مع الشاشة، بدل خيط جديد في كل مرة. */
    /** One loading thread, closed with the screen, instead of a new thread on every call. */
    private val worker = Executors.newSingleThreadExecutor()

    private fun load() {
        if (worker.isShutdown) return
        val ctx = requireContext().applicationContext
        worker.execute {
            val grouped = DefinitionRepository.bySection(ctx)
            val total = grouped.sumOf { it.second.size }
            main.post {
                if (_binding == null) return@post
                if (total == 0) {
                    binding.resultCount.setText(R.string.defs_empty)
                    rows.value = emptyList()
                    return@post
                }
                val rows = ArrayList<Row>()
                for ((section, entries) in grouped) {
                    rows.add(Row(text = section, isHeader = true))
                    for (e in entries) {
                        rows.add(
                            Row(
                                text = e.term,
                                description = getString(R.string.defs_row_desc, e.term, e.definition),
                                onClick = {
                                    startActivity(
                                        Intent(requireContext(), DefinitionActivity::class.java)
                                            .putExtra(DefinitionActivity.EXTRA_ID, e.id)
                                    )
                                }
                            )
                        )
                    }
                }
                this@DefinitionsFragment.rows.value = rows
                binding.resultCount.text = getString(R.string.defs_count, toArabicDigitsOf(total), toArabicDigitsOf(grouped.size))
            }
        }
    }
    override fun onDestroyView() {
        worker.shutdownNow()
        _binding = null
        super.onDestroyView()
    }
}
