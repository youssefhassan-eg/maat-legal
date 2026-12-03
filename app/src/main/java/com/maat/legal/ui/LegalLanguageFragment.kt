package com.maat.legal.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.maat.legal.R
import com.maat.legal.databinding.FragmentLessonsBinding
import com.maat.legal.lessons.LessonRepository

/** The curriculum: unit headings, then one row per lesson. Lessons without content are not tappable. */
class LegalLanguageFragment : BaseFragment() {

    private var _binding: FragmentLessonsBinding? = null
    private val binding get() = _binding!!
    private val adapter = RowAdapter()

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentLessonsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        val ctx = requireContext()
        val rows = ArrayList<Row>()
        try {
            for (unit in LessonRepository.curriculum(ctx)) {
                rows.add(Row(text = unit.title, isHeader = true))
                for (l in unit.lessons) {
                    val status = getString(if (l.available) R.string.lesson_status_open else R.string.lesson_status_soon)
                    val id = l.lessonId
                    rows.add(Row(
                        text = "${l.label}: ${l.title}\n$status",
                        description = "${l.label}، ${l.title}، $status",
                        onClick = if (id != null) ({ startActivity(Intent(ctx, LessonActivity::class.java).putExtra(LessonActivity.EXTRA_LESSON_ID, id)) }) else null
                    ))
                }
            }
        } catch (e: Exception) { /* an unreadable curriculum shows an empty list, not a crash */ }
        adapter.submit(rows)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
