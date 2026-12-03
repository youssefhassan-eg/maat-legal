package com.maat.legal.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.maat.legal.ui.BaseActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.maat.legal.R
import com.maat.legal.data.LegalDatabaseHelper
import com.maat.legal.databinding.ActivitySmartSearchBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.util.SmartSearch
import com.maat.legal.util.toArabicDigits
import java.util.concurrent.Executors

/** Plain-Arabic question in, ranked real articles out. Text is shown verbatim from the corpus. */
class SmartSearchActivity : BaseActivity() {

    private lateinit var binding: ActivitySmartSearchBinding
    private val adapter = RowAdapter()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var engine: SmartSearch? = null
    private var engineCount = -1
    private var requestId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySmartSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.smart_title)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter

        binding.searchButton.setOnClickListener { runSearch() }
        binding.queryInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { runSearch(); true } else false
        }

        val speech = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        if (speech.resolveActivity(packageManager) == null) {
            binding.voiceButton.visibility = android.view.View.GONE
        } else {
            binding.voiceButton.setOnClickListener {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.smart_voice_prompt))
                }
                try { startActivityForResult(i, REQ_VOICE) } catch (e: Exception) {
                    binding.statusText.setText(R.string.smart_voice_unavailable)
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == Activity.RESULT_OK) {
            val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!said.isNullOrBlank()) {
                binding.queryInput.setText(said)
                binding.queryInput.setSelection(said.length)
                runSearch()
            } else binding.statusText.setText(R.string.smart_voice_empty)
        }
    }

    private fun runSearch() {
        val q = binding.queryInput.text?.toString().orEmpty().trim()
        (getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(binding.queryInput.windowToken, 0)
        if (q.isEmpty()) {
            adapter.submit(emptyList())
            binding.statusText.setText(R.string.smart_enter_query)
            return
        }
        val id = ++requestId
        binding.statusText.setText(R.string.smart_searching)
        val ctx = applicationContext
        io.execute {
            val hits = try {
                val db = LegalDatabaseHelper.getInstance(ctx)
                val all = db.searchArticles(null, null, 100000)
                if (engine == null || engineCount != all.size) { engine = SmartSearch(all, com.maat.legal.util.SynonymExpander.get(ctx)); engineCount = all.size }
                engine!!.search(q, 20)
            } catch (e: Exception) { null }
            main.post {
                if (isFinishing || isDestroyed || id != requestId) return@post
                show(hits)
            }
        }
    }

    private fun show(hits: List<SmartSearch.Hit>?) {
        if (hits == null) {
            adapter.submit(emptyList())
            binding.statusText.setText(R.string.smart_error)
            return
        }
        if (hits.isEmpty()) {
            adapter.submit(emptyList())
            binding.statusText.setText(R.string.smart_none)
            return
        }
        adapter.submit(hits.map { h -> row(h.article) })
        binding.statusText.text = getString(R.string.smart_count, hits.size.toArabicDigits())
    }

    /** One sentence per result so TalkBack reads it as a single item. */
    private fun row(a: LawArticle): Row {
        val flat = (if (a.marker.isNotBlank()) "(${a.marker}) " else "") .plus(a.bodyText).replace(Regex("\\s+"), " ").trim()
        val opening = if (flat.length > OPENING) flat.substring(0, flat.lastIndexOf(' ', OPENING).let { if (it < 40) OPENING else it }) + "…" else flat
        val sentence = getString(R.string.smart_row, a.lawTitle, a.displayNumber, opening)
        return Row(text = sentence, description = sentence, onClick = { ArticleActions.showArticle(this, a) })
    }

    private companion object {
        const val REQ_VOICE = 41
        const val OPENING = 150
    }
}
