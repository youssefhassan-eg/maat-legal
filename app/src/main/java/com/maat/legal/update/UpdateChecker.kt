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
    val sizeBytes: Long,
    /**
     * بصمة SHA-256 اللي GitHub بينشرها مع الأصل، بحروف صغيرة، أو فاضية لو الإصدار مش ناشرها.
     * The SHA-256 GitHub publishes for the asset, in lower case, or empty when the release has none.
     */
    val sha256: String = ""
)

/**
 * Checks the public GitHub Releases page for a newer APK.
 * The repository is public, so no token is sent and nothing about the student leaves the device
 * beyond the ordinary HTTPS request for a public URL.
 */
object UpdateChecker {
    /** The public repository the app reads releases from. Change here if the owner or the name changes. */
    const val OWNER = "youssefhassan-eg"
    const val REPO = "maat-legal"

    /** Tests replace this; production leaves it null. */
    @Volatile var sourceOverride: (() -> Result<ReleaseInfo?>)? = null

    fun isConfigured(): Boolean = OWNER.isNotBlank()

    fun latestUrl(): String = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /**
     * رقم الإصدار من اسم التاج: بياخد أول أرقام في التاج بعد حرف v، فـ«v29» و«29» و«29.1»
     * و«v30-beta» كلهم بيتقروا، والتاج اللي مفيهوش رقم خالص بيرجع null. قبل كده أي تاج فيه حروف
     * كان بيتقرا صفر تحديث من غير ما يقول حاجة.
     *
     * The version number inside a tag name: it takes the leading digits after an optional v, so
     * "v29", "29", "29.1" and "v30-beta" all read, and a tag with no number at all returns null.
     * Every tag with a letter used to read as "no update" without saying anything.
     */
    fun tagVersionCode(tag: String): Int? {
        val t = tag.trim().removePrefix("v").removePrefix("V").trim()
        return t.takeWhile { it.isDigit() }.toIntOrNull()
    }

    /**
     * زي [parse] بس بتقول ليه فشلت: رد مش JSON أو تاج مفيهوش رقم بيبقوا فشل واضح، مش «مفيش تحديث».
     * مش شرط إن فيه APK نازل: ده نجاح بـnull، لأن مفيش حاجة تتنزّل فعلًا.
     *
     * Like [parse] but it says why it failed: a non-JSON answer or a tag with no number is a clear
     * failure, never "no update". No APK asset is a success with null, because there is genuinely
     * nothing to install.
     */
    /**
     * بصمة الأصل زي ما GitHub بيكتبها: "sha256:abc..." بتتحول لـ"abc..." بحروف صغيرة. أي صيغة
     * تانية (أو مفيش بصمة) بترجع فاضي، وساعتها البصمة بتتأكد من توقيع الـAPK قبل التثبيت.
     *
     * The asset fingerprint as GitHub writes it: "sha256:abc..." becomes "abc..." in lower case. Any
     * other form, or no digest, gives empty, and the APK's signing certificate is then the check
     * before installing.
     */
    fun digestOf(digest: String): String {
        val d = digest.trim()
        if (!d.startsWith("sha256:", ignoreCase = true)) return ""
        val hex = d.substring("sha256:".length).trim().lowercase()
        return if (hex.length == 64 && hex.all { it in "0123456789abcdef" }) hex else ""
    }

    fun parseResult(json: String): Result<ReleaseInfo?> {
        return try {
            val o = JSONObject(json)
            val tag = o.optString("tag_name", "").trim()
            val code = tagVersionCode(tag)
            if (code == null) {
                // تاج مفيهوش رقم: فشل واضح بيتقال، مش «مفيش تحديث».
                // A tag with no number: a clear failure that is said, not "no update".
                Result.failure(IllegalArgumentException("tag has no version number: " + tag))
            } else {
                var found: ReleaseInfo? = null
                val assets = o.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name", "")
                        val url = a.optString("browser_download_url", "")
                        if (name.endsWith(".apk", true) && url.isNotBlank()) {
                            found = ReleaseInfo(
                                code, tag, url, o.optString("body", ""), a.optLong("size", 0L),
                                digestOf(a.optString("digest", ""))
                            )
                            break
                        }
                    }
                }
                Result.success(found)
            }
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /** Reads the release JSON. Null when there is no APK asset or the tag carries no version number. */
    fun parse(json: String): ReleaseInfo? = parseResult(json).getOrNull()

    fun isNewer(info: ReleaseInfo?, currentVersionCode: Int): Boolean = info != null &&info.versionCode > currentVersionCode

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
                    // نفس قراءة parse، بس سبب الفشل بيوصل للشاشة بدل ما يبقى «مفيش تحديث».
                    // The same read as parse, but the reason reaches the screen instead of "no update".
                    done(parseResult(body))
                } finally {
                    c.disconnect()
                }
            } catch (e: Throwable) {
                done(Result.failure(e))
            }
        }.start()
    }
}
