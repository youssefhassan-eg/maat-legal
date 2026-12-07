package com.maat.legal.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.maat.legal.R
import com.maat.legal.ui.compose.SourceRow
import com.maat.legal.ui.compose.SourcesScreen
import org.json.JSONArray

/**
 * صفحة المصادر: بتقرا قايمة المصادر من `assets/sources/content_sources.json` اللي اتولد من
 * `CONTENT_SOURCES.md`، فمفيش مصدر مكتوب بالإيد ولا رابط مخترع.
 *
 * The sources page: it reads the source list from `assets/sources/content_sources.json`, which is
 * generated from `CONTENT_SOURCES.md`, so no source is typed by hand and no link is invented.
 */
class SourcesActivity : BaseActivity() {

    /** الصفوف زي ما اتحمّلت، عشان الاختبار يقرا اللي الشاشة بتقراه. */
    /** The rows as they loaded, so the test reads what the screen reads. */
    val renderedRows: List<SourceRow> get() = rows

    private var rows: List<SourceRow> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.sources_title)
        rows = loadRows()
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { SourcesScreen(rows, ::open) }
    }

    /** المصادر زي ما هي في الملف، ولو الملف مش موجود الشاشة بتفضل فاضية مش بتقع. */
    /** The sources as the file has them; when the file is missing the screen stays empty, never crashes. */
    private fun loadRows(): List<SourceRow> {
        val text = runCatching {
            assets.open("sources/content_sources.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("source").trim()
            if (!url.startsWith("http")) return@mapNotNull null
            SourceRow(
                title = o.optString("title").trim(),
                tool = o.optString("tool").trim(),
                articles = o.optString("articles").trim(),
                sourceUrl = url,
                // «1» أو أي رقم موجب معناه مصدر رسمي، والصفر وغير المعروف غير رسمي.
                // "1" or any positive number means an official source; zero or unknown is not official.
                official = o.optString("official").trim().toIntOrNull()?.let { it > 0 } ?: false,
                checked = o.optString("checked").trim()
            )
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.link_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
