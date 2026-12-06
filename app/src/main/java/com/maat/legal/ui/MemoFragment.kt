package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.FragmentMemoBinding
import com.maat.legal.model.MemoTemplate
import java.util.concurrent.Executors

/** Phase 3 skeleton: lists the bundled templates. The real builder comes in Phase 5. */
class MemoFragment : BaseFragment() {

    private var _binding: FragmentMemoBinding? = null
    private val binding get() = _binding!!
    /**
     * صفوف الشاشة الحالية؛ القائمة تُرسم بالكومبوز من هذه القيمة وحدها.
     * The rows on screen; the Compose list is drawn from this single value.
     */
    private val rows = androidx.compose.runtime.mutableStateOf<List<Row>>(emptyList())
    private val main = Handler(Looper.getMainLooper())
    /** One thread for this screen's lifetime. A new pool per load leaked a thread per visit.*/
    private val io = Executors.newSingleThreadExecutor()

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
        _binding = FragmentMemoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.setContent {
            com.maat.legal.ui.compose.MaatTheme {
                com.maat.legal.ui.compose.BrowseList(rows.value)
            }
        }
        val ctx = requireContext().applicationContext
        io.execute {
            val templates = try { LegalDatabaseHelper.getInstance(ctx).getTemplates(null) } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                // The section name on top, then big rectangular tiles for its templates.
                val rows = ArrayList<Row>()
                var last: String? = null
                templates.forEach { t ->
                    if (t.category != last) { rows += Row(text = t.category, isHeader = true); last = t.category }
                    rows += Row(
                        text = t.title,
                        description = "${t.title}\n${t.category}",
                        kind = RowKind.TILE,
                        tone = 1,
                        icon = R.drawable.ic_note,
                        onClick = { show(t) }
                    )
                }
                this@MemoFragment.rows.value = rows
            }
        }
    }

    private fun show(t: MemoTemplate) {
        startActivity(MemoEditorActivity.intent(requireContext(), t.templateId))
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
