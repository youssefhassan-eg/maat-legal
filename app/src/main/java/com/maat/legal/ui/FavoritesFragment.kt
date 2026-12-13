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
import com.maat.legal.databinding.FragmentFavoritesBinding
import com.maat.legal.model.LawArticle
import com.maat.legal.util.toArabicDigits
import java.util.concurrent.Executors

class FavoritesFragment : BaseFragment() {

    private var _binding: FragmentFavoritesBinding? = null
    private val binding get() = _binding!!
    /**
     * صفوف الشاشة الحالية؛ الشبكة تُرسم بالكومبوز من هذه القيمة وحدها.
     * The rows on screen; the Compose grid is drawn from this single value.
     */
    /** الشريط اللي فوق والبطاقات التلاتة، زي ملف التصميم. / The bar on top and the three cards, as the design file has them. */
    private val lastReadText = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val cards =androidx.compose.runtime.mutableStateOf<List<com.maat.legal.ui.compose.FavCard>>(emptyList())
    private var lastReadArticle: LawArticle? = null
    private val main = Handler(Looper.getMainLooper())
    /** One thread for this screen's lifetime. A new pool per reload and per PDF leaked a thread per use. */
    private val io = Executors.newSingleThreadExecutor()

    override val headingView: View? get() = _binding?.heading

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state:Bundle?): View {
        _binding = FragmentFavoritesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.list.setContent {
            com.maat.legal.ui.compose.MaatTheme {
                com.maat.legal.ui.compose.FavoritesScreen(
                    lastRead = lastReadText.value,
                    onLastRead = { lastReadArticle?.let { open(it) } },
                    cards = cards.value
                )
            }
        }
        reload()
    }

    override fun onShown() = reload()

    private fun reload() {
        val ctx = requireContext().applicationContext
        io.execute {
            val db = com.maat.legal.data.Db.user(ctx)
            val favs = try { db.getFavorites() } catch (e: Exception) { emptyList() }
            val totalRows = try { db.countFavoriteRows() } catch (e: Exception) { 0 }
            val memos = try { db.getMemos() } catch (e: Exception) { emptyList() }
            val notes = try { db.getNotedArticles() } catch (e: Exception) { emptyList() }
            val lr = com.maat.legal.data.PreferencesManager(ctx).lastRead.split("|")
            val noteTexts = notes.associate { (it.lawId + "|" + it.articleNumber) to db.getNote(it.lawId, it.articleNumber) }
            val last = if (lr.size == 2) try { com.maat.legal.data.Db.content(ctx).getArticleByNumber(lr[0], lr[1]) } catch (e:Exception) { null } else null
            main.post {
                if (_binding == null) return@post
                lastReadArticle = last
                lastReadText.value = last?.let { a -> getString(R.string.last_read_row, a.lawTitle, a.displayNumber) }
                val hidden = totalRows - favs.size
                cards.value = listOf(
                    com.maat.legal.ui.compose.FavCard(
                        title = getString(R.string.section_favorites),
                        helper = getString(R.string.favorites_helper),
                        icon = R.drawable.ic_bookmark,
                        count = favs.size,
                        empty = getString(R.string.favorites_empty),
                        items = favs.map { a ->
                            com.maat.legal.ui.compose.FavItem(
                                title = com.maat.legal.model.LawBadge.prefix(a.lawInForce, a.lawWarning.isNotBlank()) +
                                    "${a.lawTitle} - ${a.displayNumber}",
                                subtitle = a.text.take(90),
                                onClick = { open(a) }
                            )
                        },
                        extra = if (favs.isEmpty()) null else com.maat.legal.ui.compose.FavItem(
                            title = getString(R.string.pdf_export_row, favs.size.toArabicDigits()),
                            onClick = { exportPdf(favs) }
                        ),
                        note = if (hidden > 0) getString(R.string.favorites_hidden, hidden.toArabicDigits()) else null
                    ),
                    com.maat.legal.ui.compose.FavCard(
                        title = getString(R.string.section_notes),
                        helper = getString(R.string.notes_helper),
                        icon = R.drawable.ic_note,
                        count = notes.size,
                        empty = getString(R.string.notes_empty),
                        // الملاحظات في شبكة مربعات ملوّنة، مش صفوف — طلب الدكتور في ٢٩.
                        // The notes sit in a grid of coloured squares, not rows: the doctor's v29 request.
                        tiles = true,
                        items = notes.map { a ->
                            com.maat.legal.ui.compose.FavItem(
                                title = com.maat.legal.model.LawBadge.prefix(a.lawInForce, a.lawWarning.isNotBlank()) +
                                    "${a.lawTitle} - ${a.displayNumber}",
                                subtitle = (noteTexts[a.lawId + "|" + a.articleNumber] ?:"").take(90),
                                onClick = { open(a) }
                            )
                        }
                    ),
                    com.maat.legal.ui.compose.FavCard(
                        title = getString(R.string.section_memos),
                        helper = getString(R.string.memos_helper),
                        // المذكرات ليها ورقة مطوية، والملاحظات سايبة أيقونتها.
                        // Memos get a folded sheet; notes keep their own mark.
                        icon = R.drawable.ic_file,
                        count = memos.size,
                        empty = getString(R.string.memos_empty),
                        items = memos.map { m ->
                            com.maat.legal.ui.compose.FavItem(
                                title = m.title,
                                onClick = {
                                    AlertDialog.Builder(requireContext()).setTitle(m.title)

.setMessage(m.fullRenderedText).setNegativeButton(R.string.close, null).show()
                                }
                            )
                        }
                    )
                )
            }
        }
    }

    /** Writes the favorite articles to one PDF and opens the share sheet for it. */
    private fun exportPdf(favs: List<LawArticle>) {
        val ctx = requireContext().applicationContext
        io.execute {
            val result = try {
                val dir = java.io.File(ctx.cacheDir, "pdf").apply { mkdirs() }
                val f = java.io.File(dir, "maat-articles.pdf")
                val pages =com.maat.legal.util.PdfExport.write(com.maat.legal.util.PdfExport.entries(ctx, favs), f, ctx.getString(R.string.pdf_heading))
                f to pages
            } catch (e: Throwable) { null }
            main.post {
                if (_binding == null) return@post
                if (result == null) { android.widget.Toast.makeText(requireContext(), R.string.pdf_failed, android.widget.Toast.LENGTH_LONG).show(); return@post }
                android.widget.Toast.makeText(requireContext(), getString(R.string.pdf_ready, result.second.toArabicDigits()), android.widget.Toast.LENGTH_SHORT).show()
                val uri = androidx.core.content.FileProvider.getUriForFile(requireContext(), requireContext().packageName + ".fileprovider", result.first)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/pdf"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(android.content.Intent.createChooser(send, getString(R.string.pdf_chooser)))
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

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }
}
