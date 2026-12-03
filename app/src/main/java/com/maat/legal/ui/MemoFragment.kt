package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.FragmentMemoBinding
import com.maat.legal.model.MemoTemplate
import java.util.concurrent.Executors

/** Phase 3 skeleton: lists the bundled templates. The real builder comes in Phase 5. */
class MemoFragment : BaseFragment() {

    private var _binding: FragmentMemoBinding? = null
    private val binding get() = _binding!!
    private val adapter = RowAdapter()
    private val main = Handler(Looper.getMainLooper())

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentMemoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        val ctx = requireContext().applicationContext
        Executors.newSingleThreadExecutor().execute {
            val templates = try { LegalDatabaseHelper.getInstance(ctx).getTemplates(null) } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                adapter.submit(templates.map { t ->
                    Row(text = "${t.title}\n${t.category}", onClick = { show(t) })
                })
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
}
