package com.maat.legal.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.maat.legal.R
import java.util.Locale

/**
 * فتح رابط مصدر في المتصفح، من مكان واحد بدل ما كل شاشة تكرره.
 *
 * الرابط بيتبني من ملفات المحتوى، مش من المستخدم، فبنتحقق منه قبل الفتح: الفاضي مش بيتفتح،
 * والبروتوكول لازم يكون http أو https. رابط ببروتوكول تاني (`file:`، `content:`، `intent:`)
 * بيقدر يوصل لملفات الجهاز أو يفتح تطبيق تاني، ومحتوى قانون منسوخ من PDF مش مكان ثقة لده.
 * ولو الجهاز مالوش متصفح، المستخدم بيقولوا له بدل ما التطبيق يقع.
 *
 * Opens a source link in the browser, in one place instead of once per screen.
 *
 * The link comes from content files, not from the user, so it is checked before opening: an empty
 * one is not opened, and the scheme has to be http or https. A link with another scheme (`file:`,
 * `content:`, `intent:`) can reach files on the device or start another app, and text copied out of
 * a PDF is not a place to trust with that. When the device has no browser, the person is told
 * instead of the app crashing.
 */
internal object ExternalLink {

    /** البروتوكولات اللي بيتفتحوا. / The schemes that are opened. */
    private val WEB_SCHEMES = setOf("http", "https")

    /** بيفتح [url] ويرجّع true، أو بيرجّع false من غير ما يفتح حاجة. / Opens [url]; false when nothing opened. */
    fun open(activity: Activity, url: String): Boolean {
        val raw = url.trim()
        if (raw.isEmpty()) return false
        val uri = try { Uri.parse(raw) } catch (e: Exception) { return false }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme !in WEB_SCHEMES) return false
        return try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.link_failed, Toast.LENGTH_SHORT).show()
            false
        }
    }
}
