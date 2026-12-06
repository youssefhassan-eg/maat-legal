package com.maat.legal.util

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.maat.legal.R

/**
 * )إذن الميكروفون: بيتطلب وقت الاستخدام (أول ما المستخدم يدوس بحث بالصوت أو يبدأ تسجيل،
 * ولما يترفض نهائي مفيش نافذة إذن تانية، فالحل إعدادات التطبيق.
 *
 * The microphone permission: asked at use time (the moment voice search is pressed or a recording
 * starts). After a permanent refusal there is no permission window left, so app settings is the way.
 */
object MicPermission {

    fun granted(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) ==PackageManager.PERMISSION_GRANTED

    /**
     * للفحوص بس: تثبيت إجابة «رفض نهائي» بدل ما نستنى نافذة النظام.
     * Tests only: pins the "permanent refusal" answer instead of waiting for the system window.
     */
    var permanentlyDeniedOverride: Boolean? = null

    /** الرفض النهائي: الإذن مش ممنوح ومفيش سبب يتبعت للمستخدم. / Permanent refusal: not granted and no rationale left. */
    fun permanentlyDenied(a: Activity): Boolean =
        permanentlyDeniedOverride ?: (!granted(a) &&!ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.RECORD_AUDIO))

    fun settingsIntent(c: Context): Intent =Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.fromParts("package", c.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    /**
     * يسأل المستخدم يفتح إعدادات التطبيق، ويوديه لو قال نعم.
     * Asks whether to open the app's settings, and takes them there if they say yes.
     */
    fun askForSettings(a: Activity, onDecline: (() -> Unit)? = null) {
        AlertDialog.Builder(a)
            .setMessage(R.string.mic_open_settings_ask)
            .setPositiveButton(R.string.mic_open_settings_yes) { _, _ ->
                try { a.startActivity(settingsIntent(a)) } catch (e: Exception) { }
            }
            .setNegativeButton(R.string.mic_open_settings_no) { _, _ -> onDecline?.invoke() }
            .show()
    }
}
