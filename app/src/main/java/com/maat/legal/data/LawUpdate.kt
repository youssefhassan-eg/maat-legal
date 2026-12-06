package com.maat.legal.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * A correction to the bundled law text, published as one Firestore document
 * (`lawUpdates/current`) so the text can be fixed without shipping a new APK.
 *
 * Nothing here may ever make the app worse: every failure (no network, no
 * Firestore, a malformed document, a version that is not newer) leaves the
 * bundled text exactly as it is and stays silent.
 */
object LawUpdate {

    private const val TAG = "LawUpdate"
    private const val COLLECTION = "lawUpdates"
    private const val DOCUMENT = "current"

    /** One corrected or added article. [chapter] is needed only when the article is new. */
    data class Item(
        val lawId: String,
        val articleNumber: String,
        val text: String,
        val chapter: String = "",
        val sortOrder: Int = -1
    )

    data class Payload(val version: Int, val items: List<Item>)

    /** A sanity ceiling so one bad document cannot fill the phone. */
    const val MAX_ITEMS = 4000
    const val MAX_TOTAL_CHARS = 3_000_000

    /** Tests replace this; production leaves it null. */
    @Volatile
    var sourceOverride: (() -> Result<Payload?>)? = null

    /**
     * Reads the document. Null when the version is missing, there is no article
     * list, or anything about the shape is wrong.
     */
    fun parse(json: String): Payload? = try {
        parse(JSONObject(json))
    } catch (e: Throwable) {
        Log.w(TAG, "Law update document is not JSON", e)
        null
    }

    fun parse(o: JSONObject): Payload? {
        return try {
            val version = o.optInt("version", 0)
            if (version <= 0) return null
            val array: JSONArray = o.optJSONArray("articles") ?: return null
            if (array.length() == 0 || array.length() > MAX_ITEMS) return null
            val items = ArrayList<Item>(array.length())
            var chars = 0
            for (i in 0 until array.length()) {
                val a = array.optJSONObject(i) ?: continue
                val lawId = a.optString("lawId", "").trim()
                val number = a.optString("articleNumber", "").trim()
                val text = a.optString("text", "")
                if (lawId.isEmpty() || number.isEmpty() || text.isBlank()) continue
                chars += text.length
                if (chars > MAX_TOTAL_CHARS) return null
                items.add(
                    Item(
                        lawId = lawId,
                        articleNumber = number,
                        text = text,
                        chapter = a.optString("chapter", ""),
                        sortOrder = a.optInt("sortOrder", -1)
                    )
                )
            }
            if (items.isEmpty()) null else Payload(version, items)
        } catch (e: Throwable) {
            Log.w(TAG, "Law update document has the wrong shape", e)
            null
        }
    }

    /** Never throws. Any failure is reported as a failure and the caller keeps the bundled text. */
    fun fetch(done: (Result<Payload?>) -> Unit) {
        sourceOverride?.let { done(it()); return }
        val db = try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
        } catch (e: Throwable) {
            done(Result.success(null))
            return
        }
        try {
            db.collection(COLLECTION).document(DOCUMENT).get()
                .addOnSuccessListener { snap ->
                    if (!snap.exists()) { done(Result.success(null)); return@addOnSuccessListener }
                    val data = snap.data
                    val payload = if (data == null) null else parse(JSONObject(data))
                    done(Result.success(payload))
                }
                .addOnFailureListener { e -> done(Result.failure(e)) }
        } catch (e: Throwable) {
            done(Result.failure(e))
        }
    }

    /**
     * Applies a payload only when its version is newer than the one already applied.
     * @return the number of articles changed (0 means nothing changed)
     */
    fun applyIfNewer(context: Context, payload: Payload?): Int {
        if (payload == null) return 0
        val prefs = PreferencesManager(context)
        if (payload.version <= prefs.lawUpdateVersion) return 0
        return try {
            val applied =LegalDatabaseHelper.getInstance(context).applyLawUpdate(payload.version, payload.items)
            if (applied > 0) prefs.lawUpdateVersion = payload.version
            applied
        } catch (e: Throwable) {
            Log.w(TAG, "Could not apply the law update, bundled text kept", e)
            com.maat.legal.util.ErrorLog.record(context, "law_update", e)
            0
        }
    }

    /** Called once per launch on a background thread. Silent on every failure. */
    fun sync(context: Context) {
        val app = context.applicationContext
        try {
            fetch { r ->
                val payload = r.getOrNull()
                if (payload == null) return@fetch
                if (payload.version <= PreferencesManager(app).lawUpdateVersion) return@fetch
                com.maat.legal.util.AppExecutors.networkIO.execute {
                    try {
                        applyIfNewer(app, payload)
                    } catch (e: Throwable) {
                        Log.w(TAG, "Law update sync failed", e)
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Law update sync could not start", e)
        }
    }
}
