package com.maat.legal.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.FragmentCasesBinding
import com.maat.legal.model.LegalCase
import java.util.concurrent.Executors

class CasesFragment : BaseFragment() {

    private var _binding: FragmentCasesBinding? = null
    private val binding get() = _binding!!
    private val adapter = RowAdapter()
    private val main = Handler(Looper.getMainLooper())

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentCasesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        val ctx = requireContext().applicationContext
        Executors.newSingleThreadExecutor().execute {
            val cases = try { LegalDatabaseHelper.getInstance(ctx).getCases(null, null) } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                adapter.submit(cases.map { c ->
                    Row(text = "${c.title}\n${c.court} - ${c.year}", onClick = { show(c) })
                })
            }
        }
    }

    private fun show(c: LegalCase) {
        val body = getString(R.string.case_court, c.court) + "\n" +
            getString(R.string.case_year, c.year) + "\n\n" +
            getString(R.string.case_facts) + ":\n" + c.facts + "\n\n" +
            getString(R.string.case_defenses) + ":\n" + c.defenses + "\n\n" +
            getString(R.string.case_basis) + ":\n" + c.legalBasis + "\n\n" +
            getString(R.string.case_ruling) + ":\n" + c.ruling
        AlertDialog.Builder(requireContext())
            .setTitle(c.title)
            .setMessage(body)
            .setNegativeButton(R.string.close, null)
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
