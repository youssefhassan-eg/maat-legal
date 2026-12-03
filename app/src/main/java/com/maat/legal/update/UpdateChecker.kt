package com.maat.legal.update

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One published release that carries an installable APK. */
data class ReleaseInfo(
    val versionCode: Int,
    val tag: String,
    val apkUrl: String,
    val notes: String,
    val sizeBytes: Long
)

/**
 * Checks the public GitHub Releases page for a newer APK.
 * The repository is public, so no token is sent and nothing about the student leaves the device
 * beyond the ordinary HTTPS request for a public URL.
 */
object UpdateChecker {
    /** Filled in when the public repository is confirmed. While it is blank the check reports no update and makes no request. */
    const val OWNER = ""
    const val REPO = "maat-legal"

    /** Tests replace this; production leaves it null. */
    @Volatile var sourceOverride: (() -> Result<ReleaseInfo?>)? = null

    fun isConfigured(): Boolean = OWNER.isNotBlank()

    fun latestUrl(): String = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /** Reads the release JSON. Null when there is no APK asset or the tag carries no version number. */
    fun parse(json: String): ReleaseInfo? = try {
        val o = JSONObject(json)
        val tag = o.optString("tag_name", "").trim()
        val code = tag.removePrefix("v").removePrefix("V").toIntOrNull()
        val assets = o.optJSONArray("assets")
        var found: ReleaseInfo? = null
        if (code != null && assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                val url = a.optString("browser_download_url", "")
                if (name.endsWith(".apk", true) && url.isNotBlank()) {
                    found = ReleaseInfo(code, tag, url, o.optString("body", ""), a.optLong("size", 0L))
                    break
                }
            }
        }
        found
    } catch (e: Throwable) {
        null
    }

    fun isNewer(info: ReleaseInfo?, currentVersionCode: Int): Boolean = info != null && info.versionCode > currentVersionCode

    /** Never throws. A failed check comes back as a failure with the reason, so the screen can say it. */
    fun fetchLatest(done: (Result<ReleaseInfo?>) -> Unit) {
        sourceOverride?.let { done(it()); return }
        if (!isConfigured()) { done(Result.success(null)); return }
        Thread {
            try {
                val c = URL(latestUrl()).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 15000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "maat-android")
                try {
                    val code = c.responseCode
                    if (code != 200) {
                        done(Result.failure(IllegalStateException("HTTP $code")))
                        return@Thread
                    }
                    val body = c.inputStream.bufferedReader().use { it.readText() }
                    done(Result.success(parse(body)))
                } finally {
                    c.disconnect()
                }
            } catch (e: Throwable) {
                done(Result.failure(e))
            }
        }.start()
    }
}
