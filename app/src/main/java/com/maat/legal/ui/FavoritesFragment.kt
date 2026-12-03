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
import com.maat.legal.databinding.FragmentFavoritesBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.util.toArabicDigits
import java.util.concurrent.Executors

class FavoritesFragment : BaseFragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!
    private val adapter = RowAdapter()
    private val main = Handler(Looper.getMainLooper())

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = FragmentFavoritesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        reload()
    }

    override fun onShown() = reload()

    private fun reload() {
        val ctx = requireContext().applicationContext
        Executors.newSingleThreadExecutor().execute {
            val db = LegalDatabaseHelper.getInstance(ctx)
            val favs = try { db.getFavorites() } catch (e: Exception) { emptyList() }
            val totalRows = try { db.countFavoriteRows() } catch (e: Exception) { 0 }
            val memos = try { db.getMemos() } catch (e: Exception) { emptyList() }
            main.post {
                if (_binding == null) return@post
                val rows = ArrayList<Row>()
                rows += Row(getString(R.string.section_favorites), isHeader = true)
                if (favs.isEmpty()) rows += Row(getString(R.string.favorites_empty))
                val hidden = totalRows - favs.size
                if (hidden > 0) rows += Row(getString(R.string.favorites_hidden, hidden.toArabicDigits()))
                favs.forEach { a -> rows += Row("${a.lawTitle} - ${a.displayNumber}\n${a.text.take(120)}", onClick = { open(a) }) }
                rows += Row(getString(R.string.section_memos), isHeader = true)
                if (memos.isEmpty()) rows += Row(getString(R.string.memos_empty))
                memos.forEach { m -> rows += Row(m.title, onClick = {
                    AlertDialog.Builder(requireContext()).setTitle(m.title)
                        .setMessage(m.fullRenderedText).setNegativeButton(R.string.close, null).show()
                }) }
                adapter.submit(rows)
            }
        }
    }

    private fun open(a: LawArticle) {
        ArticleActions.showArticle(requireContext(), a) { reload() }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
