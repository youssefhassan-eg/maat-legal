package com.maat.legal.record

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserDpdfNetModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiserConfig
import java.io.File

/**
 * The audio work of one pass: a recording in, a cleaned copy out.
 *
 * الفصل ده هو اللي بيخلي التتابع (مين بيستنى مين) يتجرّب لوحده من غير موديل ولا كوديك: الاختبار
 * بيحط محرك بطيء ويتأكد إن التسجيل التاني بيستنى دوره وبعدين بيتنقّى فعلًا.
 *
 * This split is what lets the turn-taking be tested on its own, with no model and no codec: a test
 * puts in a slow engine and checks that the second recording waits its turn and is then really
 * cleaned.
 */
interface DenoiseEngine {
    /**
     * Cleans [raw] into [output]. Returns null when it finished, or a short error code for the log and
     * the screen when it could not. [progress] takes 0..100, and [beat] is a sign of life for the
     * watchdog. A file at [output] is left behind only when this returns null, and it is never empty:
     * a pass that wrote no samples at all is a failure, not a finished pass.
     */
    fun process(raw: File, output: File, attenuationLimitDb: Float, progress: (Int) -> Unit, beat: () -> Unit): String?
}

/**
 * وش نهاية العملية: خطأ، ولا null لما يكون فيه ملف سليم. الصفر عيّنات مكتوبة فشل مش نجاح، حتى لو
 * الإنكودر كتب ترويسة ملف طولها أكبر من صفر.
 *
 * What a finished pass is worth: an error, or null when there is a usable file. Zero written samples
 * is a failure, not a success, even when the encoder wrote a file header longer than zero bytes.
 */
internal fun passError(decodedFrames: Long, writtenSamples: Long): String? = when {
    decodedFrames == 0L -> "DECODE_FAILED"
    writtenSamples == 0L -> "NO_AUDIO"
    else -> null
}

/**
 * The model itself: DPDFNet2 at 48 kHz (high resolution), run through sherpa-onnx on the phone.
 * Nothing leaves the device and nothing is uploaded.
 *
 * المسار كله تدفّق واحد: قراءة من التسجيل، تنقية فريم فريم، وكتابة في الملف المضغوط. مفيش ملف صوت
 * خام في الكاش، والصوت اللي الموديل بيشوفه هو نفسه بالظبط: نفس التحويل لـ16-bit ونفس الدمج لمونو.
 *
 * The whole path is one stream: read from the recording, clean frame by frame, write into the
 * compressed file. There is no raw audio file in the cache, and the samples the model sees are
 * exactly the same ones as before: the same 16-bit conversion and the same mono downmix.
 */
class SherpaDenoiseEngine(private val context: Context) : DenoiseEngine {

    override fun process(
        raw: File,
        output: File,
        attenuationLimitDb: Float,
        progress: (Int) -> Unit,
        beat: () -> Unit
    ): String? {
        var denoiser: OnlineSpeechDenoiser? = null
        var reader: AudioCodec.Reader? = null
        var writer: AudioCodec.Writer? = null
        var finished = false
        try {
            progress(0)
            // النموذج بيتنزّل عند الطلب (DenoiseModel)، فلو مش موجود التنقية بتقول إنها فشلت
            // والتسجيل الأصل بيفضل زي ما هو.
            // The model is downloaded on demand (DenoiseModel), so when it is missing the pass
            // reports a failure and the raw recording stays exactly as it was.
            if (!DenoiseModel.isReady(context)) return "MODEL_MISSING"
            val config = OnlineSpeechDenoiserConfig(
                model = OfflineSpeechDenoiserModelConfig(
                    dpdfnet = OfflineSpeechDenoiserDpdfNetModelConfig(
                        model = DenoiseModel.file(context).absolutePath,
                        attenuationLimitDb = attenuationLimitDb
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
            )
            // assetManager = null: sherpa بيقرا النموذج من المسار اللي في الكونفيج بدل الأصول.
            // assetManager = null: sherpa reads the model from the path in the config, not assets.
            val d = OnlineSpeechDenoiser(null, config)
            denoiser = d
            val source = AudioCodec.Reader(raw, beat)
            reader = source
            val sink = AudioCodec.Writer(output, source.sampleRate, beat)
            writer = sink
            val frame = if (d.frameShiftInSamples > 0) d.frameShiftInSamples else 512
            var done = 0L
            var lastPct = 0
            while (true) {
                val chunk = source.read(frame) ?: break
                beat()
                val piece = d.run(chunk, source.sampleRate)
                beat()
                if (piece.samples.isNotEmpty()) sink.write(piece.samples, piece.samples.size)
                done += chunk.size
                // النسبة من طول التسجيل اللي في الكونتينر؛ لو مش مذكور تفضل غير محددة زي الأول.
                // The percentage comes from the length the container declares; when it does not say,
                // the bar stays indeterminate exactly as before.
                if (source.totalFrames > 0L) {
                    val pct = ((done * 100L) / source.totalFrames).toInt().coerceIn(0, 99)
                    if (pct >= lastPct + 10) { lastPct = pct; progress(pct) }
                }
            }
            val tail = d.flush()
            if (tail.samples.isNotEmpty()) sink.write(tail.samples, tail.samples.size)
            // عدد العيّنات اللي اتكتبت فعلًا في الإنكودر، مش عدد اللي اتقريت: موديل بيرجّع صفر عيّنات
            // مش تسجيل منقّى، والمستخدم ما ينفعش يتقال له «خلصت» على ملف فاضي.
            // The samples actually handed to the encoder, not the ones read: a model that returns no
            // samples is not a cleaned recording, and the user must not hear "done" for an empty file.
            passError(done, sink.samplesWritten)?.let { return it }
            if (!sink.finish()) return "ENCODE_FAILED"
            writer = null
            progress(100)
            finished = true
            return null
        } catch (e: Throwable) {
            return e.javaClass.simpleName + ": " + (e.message ?: "")
        } finally {
            try { writer?.close() } catch (e: Throwable) { }
            try { reader?.close() } catch (e: Throwable) { }
            try { denoiser?.release() } catch (e: Throwable) { }
            // نص ملف مضغوط مش تسجيل: لو العملية ما كملتش، الملف الناقص بيتشال مش بيفضل حوالين التسجيل.
            // Half a compressed file is not a recording: when the work did not finish, the partial
            // file is removed instead of sitting next to the raw one.
            if (!finished) try { output.delete() } catch (e: Throwable) { }
        }
    }
}
