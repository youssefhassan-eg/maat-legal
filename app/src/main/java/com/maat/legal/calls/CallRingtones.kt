package com.maat.legal.calls

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.maat.legal.R
import com.maat.legal.data.SettingsStore

/**
 * رنة المكالمات زي ما الطالب اختارها: رنة التطبيق نفسها، أو أي رنة على التليفون، ومعاها الفايبرشن.
 *
 * The call ringtone as the student chose it: the app's own ring, or any ring on the phone, and the
 * vibration that goes with it.
 *
 * الاختيار بيتخزن على الجهاز بس (زي الظهور في الدليل)، لأنه بتاع التليفون ده مش بتاع الحساب.
 * The choice is stored on the device only (like the directory setting), because it belongs to this
 * phone and not to the account.
 */
object CallRingtones {

    /** رنة التطبيق نفسها، ولها اسم ثابت في الإعدادات. / The app's own ring, with a fixed name in settings. */
    private fun defaultUri(context: Context): Uri =
        Uri.parse("android.resource://" + context.packageName + "/" + R.raw.maat_ring)

    /**
     * الرنة اللي هترن دلوقتي: اللي اختارها الطالب لو موجودة، وإلا رنة التطبيق.
     * The ring to play now: the one the student chose when it is there, otherwise the app's own.
     */
    fun uri(context: Context): Uri {
        val chosen = SettingsStore.callRingtone(context)
        if (chosen.isBlank()) return defaultUri(context)
        return try {
            Uri.parse(chosen)
        } catch (e: Throwable) {
            defaultUri(context)
        }
    }

    /** اسم الرنة اللي معروض في الإعدادات. / The name of the ring shown in settings. */
    fun label(context: Context): String {
        val chosen = SettingsStore.callRingtoneName(context)
        if (chosen.isNotBlank()) return chosen
        return context.getString(R.string.settings_call_ringtone_default)
    }

    /** بيسجّل اختيار الطالب. `uri` فاضي معناه رجوع لرنة التطبيق. / Records the choice; an empty uri is the app's own ring. */
    fun set(context: Context, uri: String?, label: String?) {
        SettingsStore.setCallRingtone(context, uri.orEmpty(), label.orEmpty())
    }

    /**
     * الفايبرشن بيهزّ؟ لازم يكون المفتاح شغال، والتليفون مش في وضع الصامت: الصامت معناه مفيش رنة
     * ولا هزّ، زي أي مكالمة على التليفون.
     *
     * Does the vibration run? The switch has to be on and the phone must not be in silent mode:
     * silent means no ring and no shake, like any call on the phone.
     */
    fun shouldVibrate(context: Context): Boolean {
        if (!SettingsStore.callVibrate(context)) return false
        val audio = try {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (e: Throwable) {
            null
        }
        return audio?.ringerMode != AudioManager.RINGER_MODE_SILENT
    }

    /** نمط الهزّ: هزّة ٧٠٠ ملّي وبعدها ٨٠٠ سكون، وبيتكرر. / The pattern: 700ms shake, 800ms quiet, repeated. */
    private val PATTERN = longArrayOf(0L, 700L, 800L)

    private var vibrating: Vibrator? = null

    /**
     * بيبدأ الهزّ المتكرر طول ما المكالمة بترن. آمن لو اتنده أكتر من مرة.
     * Starts the repeated shake for as long as the call rings. Safe to call more than once.
     */
    fun startVibration(context: Context) {
        if (vibrating != null) return
        if (!shouldVibrate(context)) return
        val device = vibrator(context) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(VibrationEffect.createWaveform(PATTERN, 0))
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(PATTERN, 0)
            }
            vibrating = device
        } catch (e: Throwable) {
            vibrating = null
        }
    }

    /** بيوقف الهزّ. آمن لو مفيش هزّ شغال. / Stops the shake. Safe when nothing is shaking. */
    fun stopVibration() {
        val device = vibrating
        vibrating = null
        if (device == null) return
        try {
            device.cancel()
        } catch (e: Throwable) {
            // إيقاف الهزّ: لو كان واقف خلاص مفيش حاجة تتوقف.
            // Stopping the vibration: already stopped means nothing left to stop.
        }
    }

    private fun vibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (e: Throwable) {
        null
    }
}
