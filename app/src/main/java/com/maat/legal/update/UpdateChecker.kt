package com.maat.legal.update

import android.os.Build
import org.json.JSONArray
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
    val sha256: String = "",
    /**
     * رقم النسخة اللي بيتقال للمستخدم، زي «1.2»، من اسم الإصدار على GitHub. فاضي لو الإصدار مش
     * ناشر اسم نسخة — ورقم البناء ([versionCode]) مابيتقالش للمستخدم أبدًا.
     *
     * The version name said to the user, such as "1.2", read from the release's own name on GitHub.
     * Empty when the release publishes no version name — and the build number ([versionCode]) is
     * never said to the user at all.
     */
    val displayVersion: String = ""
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
     */
    fun tagVersionCode(tag: String): Int? {
        val t = tag.trim().removePrefix("v").removePrefix("V").trim()
        return t.takeWhile { it.isDigit() }.toIntOrNull()
    }

    /**
     * زي [parse] بس بتقول ليه فشلت: رد مش JSON أو تاج مفيهوش رقم بيبقوا فشل واضح، مش «مفيش تحديث».
     * مش شرط إن فيه APK نازل: ده نجاح بـnull، لأن مفيش حاجة تتنزّل فعلًا.
     */
    /**
     * بصمة الأصل زي ما GitHub بيكتبها: "sha256:abc..." بتتحول لـ"abc..." بحروف صغيرة. أي صيغة
     * تانية (أو مفيش بصمة) بترجع فاضي، وساعتها البصمة بتتأكد من توقيع الـAPK قبل التثبيت.
     */
    fun digestOf(digest: String): String {
        val d = digest.trim()
        if (!d.startsWith("sha256:", ignoreCase = true)) return ""
        val hex = d.substring("sha256:".length).trim().lowercase()
        return if (hex.length == 64 && hex.all { it in "0123456789abcdef" }) hex else ""
    }

    /** Tests replace this; production reads the device's own list. */
    @Volatile var abisOverride: (() -> List<String>)? = null

    /** المعماريات اللي الجهاز بيدعمها، الأفضل الأول. / The ABIs this device supports, best first. */
    private fun deviceAbis(): List<String> = abisOverride?.invoke() ?: Build.SUPPORTED_ABIS.toList()

    /**
     * الأصل اللي يتركّب على الجهاز ده: أول أصل اسمه فيه واحدة من معماريات الجهاز، بالترتيب اللي
     * الجهاز بيقولها. لو الريلز مفيهاش الأصل ده، بيكمّل للي بعده؛ ولو مفيش أي تطابق خالص بيرجع
     * لأول .apk زي الأول، عشان التحديث ما يقفش على جهاز مش معروف.
     *
     * The asset that installs on this device: the first one whose name carries one of the device's
     * ABIs, in the order the device lists them. When the release lacks that asset it moves on to the
     * next one; with no match at all it falls back to the first .apk, so an unknown device is not
     * left without an update.
     */
    internal fun pickAsset(assets: JSONArray, abis: List<String>): JSONObject? {
        val apks = ArrayList<JSONObject>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            if (name.endsWith(".apk", true) && a.optString("browser_download_url", "").isNotBlank()) {
                apks.add(a)
            }
        }
        for (abi in abis) {
            if (abi.isBlank()) continue
            for (a in apks) {
                if (a.optString("name", "").contains(abi, ignoreCase = true)) return a
            }
        }
        return apks.firstOrNull()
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
                // الأصل اللي بيتنزّل لازم يكون بنفس معمارية الجهاز: الريلز فيها نسخة لكل معمارية،
                // وأول نسخة في الترتيب كانت بتوصل لكل حد، فالتليفون الـ٣٢ بت كان بياخد نسخة arm64
                // وأندرويد يرفضها («التطبيق غير متوافق مع هاتفك»).
                // The asset has to match the device's ABI: the release carries one APK per ABI, and
                // taking the first one in the list handed the arm64 build to every phone, so a
                // 32-bit phone refused it as incompatible.
                val assets = o.optJSONArray("assets")
                val asset = if (assets == null) null else pickAsset(assets, deviceAbis())
                val found = if (asset == null) {
                    null
                } else {
                    ReleaseInfo(
                        code, tag, asset.optString("browser_download_url", ""), o.optString("body", ""),
                        asset.optLong("size", 0L), digestOf(asset.optString("digest", "")),
                        displayVersionOf(o.optString("name", ""), tag)
                    )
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

/** رقم نسخة شكله «1.2» أو «1.1.1» جوه نص، مش رقم واحد على طوله. */
private val VERSION_IN_TEXT = Regex("""\d+(?:\.\d+)+""")

/**
 * رقم النسخة اللي بيتقال للمستخدم، من اسم الإصدار («ماعت 1.1.1 · Maat 1.1.1» → «1.1.1»).
 * التاج بيدخل البديل بس لو هو نفسه رقم نسخة زي «v1.2»؛ تاج زي «v48» رقم بناء، فبيرجع فاضي
 * عشان رقم البناء مايتقالش للمستخدم في أي حال.
 *
 * The version name said to the user, read from the release name ("Maat 1.1.1" → "1.1.1"). The tag
 * is only a fallback when it is itself a version name such as "v1.2"; a tag such as "v48" is a
 * build number, so it comes back empty and the build number is never said.
 */
internal fun displayVersionOf(name: String, tag: String): String {
    VERSION_IN_TEXT.find(name)?.let { return it.value }
    val inTag = VERSION_IN_TEXT.find(tag)?.value
    return if (inTag != null && inTag.contains('.')) inTag else ""
}
