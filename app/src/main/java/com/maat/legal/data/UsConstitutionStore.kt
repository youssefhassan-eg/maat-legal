package com.maat.legal.data

import android.content.Context
import com.maat.legal.update.UpdateDownloader
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * دساتير الولايات: مش بتتشحن جوه الـAPK. النص بيتنزّل أول مرة عند الطلب، ويتحفظ في `filesDir`،
 * وبعد كده بيتقري من الجهاز من غير نت. السبب إن الخمسين دستور مع بعض حوالي ١٩ ميجا، وده مش منطقي
 * يتشحن في تطبيق حد ممكن ما يفتحش القسم أصلًا. الدستور الفيدرالي وحده (٥١ كيلوبايت) مضمّن في التطبيق
 * وبيشتغل من غير نت من أول فتحة.
 *
 * State constitutions do not ship inside the APK. A text is downloaded on demand the first time,
 * kept in `filesDir`, and read from the device afterwards with no network. The fifty together are
 * about 19 MB, which has no business riding inside an app that most people will never open this
 * section in. The federal text alone (51 KB) is bundled and works offline from the first launch.
 *
 * التنزيل بيمشي على [UpdateDownloader] نفسه اللي بينزّل تحديث التطبيق: بيكمّل من النص لو النت قطع،
 * وبيتأكد من البصمة قبل ما يسلّم الملف.
 *
 * The download rides on the same [UpdateDownloader] the app update uses: it resumes after a dropped
 * connection and checks the checksum before handing the file over.
 */
object UsConstitutionStore {

    /** حالة تنزيل دستور واحد. / One constitution's download state. */
    data class DownloadState(val running: Boolean = false, val percent: Int = 0, val failed: Boolean = false)

    private val busy = ConcurrentHashMap<String, Boolean>()

    /**
     * حالة كل دستور، في مكان بيعيش أطول من الشاشة: التنزيل بيكمل لو الشاشة اتعادت، والشاشة الجديدة
     * بتقرا الحالة دي وتلاقي التنزيل شغال بنسبته، أو فشل، أو خلص.
     *
     * Every constitution's state, in a place that outlives the screen: the download carries on when
     * the screen is rebuilt, and the new screen reads this state and finds it running with its
     * percentage, or failed, or done.
     */
    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())

    /** حالة التنزيلات الحالية، وكل تغيير فيها بيوصل لأي حد بيسمع. / The downloads now, for anyone listening. */
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    /**
     * للاختبارات: بيدل التنزيل الحقيقي ببديل من غير نت، والتست بيشيله بعد ما يخلص.
     * For tests: swaps the real download for a stand-in with no network; the test clears it after.
     */
    @Volatile
    var downloadOverride: ((Context, ConstitutionDoc, (Int) -> Unit, (Boolean) -> Unit) -> Unit)? = null

    /** مجلد النصوص المنزّلة. / The folder the downloaded texts live in. */
    fun dir(context: Context): File = File(context.filesDir, "foreign/us")

    /** ملف دستور على الجهاز. / A constitution's file on the device. */
    fun file(context: Context, doc: ConstitutionDoc): File = File(dir(context), doc.file)

    /** حالة تنزيل دستور: فاضية لو مفيش تنزيل جرى له. / A constitution's download state, empty when none ran. */
    fun stateOf(code: String): DownloadState = _states.value[code] ?: DownloadState()

    /**
     * النص جاهز للقراءة؟ الفيدرالي جاهز على طول لأنه في أصول التطبيق، والولاية جاهزة لما ملفها يبقى
     * على الجهاز بنفس الحجم المكتوب في الفهرس (الحجم فحص سريع عند كل فتح، والبصمة اتأكدت وقت التنزيل).
     *
     * Is the text ready to read? The federal one always is, because it sits in the app's assets; a
     * state's is ready when its file is on the device at the size the index records (the size is the
     * quick check on every open; the checksum was checked at download time).
     */
    fun isReady(context: Context, doc: ConstitutionDoc): Boolean {
        if (doc.federal) return federalBundled(context)
        val f = file(context, doc)
        return f.isFile && f.length() == doc.bytes
    }

    /** نص دستور كامل، أو null لو مش جاهز. / A constitution's whole text, or null when it is not ready. */
    fun text(context: Context, doc: ConstitutionDoc): String? = runCatching {
        if (doc.federal) {
            context.assets.open(ForeignConstitutionIndex.FEDERAL_ASSET).bufferedReader().use { it.readText() }
        } else {
            file(context, doc).bufferedReader().use { it.readText() }
        }
    }.getOrNull()

    /**
     * بيتأكد إن الدستور على الجهاز، ولو مش موجود بينزّله من عنوانه الثابت. [onProgress] بتتنادى بنسبة
     * مئوية، و[onDone] مرة واحدة: true لما النص يبقى جاهز للقراءة.
     *
     * Makes sure the constitution is on the device, downloading it from its fixed address when it is
     * not. [onProgress] is called with a percentage and [onDone] once: true when the text can be read.
     */
    fun ensure(
        context: Context,
        index: ForeignConstitutionIndex,
        doc: ConstitutionDoc,
        onProgress: (Int) -> Unit = { },
        onDone: (Boolean) -> Unit = { }
    ) {
        val app = context.applicationContext
        if (doc.federal || isReady(app, doc)) {
            // الملف موجود، فأي «فشل» قديم في الحالة ما بقاش صح.
            // The file is there, so an old "failed" in the state is no longer true.
            if (stateOf(doc.code).failed) _states.value = _states.value + (doc.code to DownloadState())
            onDone(true)
            return
        }
        // تنزيل واحد بس لكل دستور في نفس الوقت: الشاشة ممكن تتفتح تاني والتنزيل لسه شغال.
        // One download per constitution at a time: the screen can open again while it is running.
        if (busy.putIfAbsent(doc.code, true) != null) {
            onDone(isReady(app, doc))
            return
        }
        _states.value = _states.value + (doc.code to DownloadState(running = true))
        val progress: (Int) -> Unit = { pct ->
            _states.value = _states.value + (doc.code to DownloadState(running = true, percent = pct.coerceIn(0, 100)))
            onProgress(pct)
        }
        val finish: (Boolean) -> Unit = { ok ->
            busy.remove(doc.code)
            val ready = ok && isReady(app, doc)
            // النسبة المية معناها «خلص»، فبتتحط لما التنزيل ينجح بس؛ الفشل بيسيبها صفر.
            // A hundred percent means "finished", so it is set only when the download succeeded;
            // a failure leaves it at zero.
            _states.value = _states.value + (doc.code to DownloadState(running = false, percent = if (ready) 100 else 0, failed = !ready))
            onDone(ready)
        }
        val stub = downloadOverride
        if (stub != null) {
            stub(app, doc, progress, finish)
            return
        }
        UpdateDownloader.download(index.downloadUrl(doc), file(app, doc), doc.sha256, progress) { r -> finish(r.isSuccess) }
    }

    /** للاختبارات: بيرجّع علامات «فيه تنزيل شغال» والحالة لأولها. / For tests: back to the starting state. */
    fun resetForTest() {
        busy.clear()
        _states.value = emptyMap()
        downloadOverride = null
    }

    private fun federalBundled(context: Context): Boolean = runCatching {
        context.assets.open(ForeignConstitutionIndex.FEDERAL_ASSET).close()
        true
    }.getOrDefault(false)
}
