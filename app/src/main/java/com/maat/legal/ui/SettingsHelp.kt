package com.maat.legal.ui

import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper

/**
 * نوافذ الشاشة: نافذة اختيار واحد، ومراسلة المطوّر، وسجل الأخطاء.
 * دي نفس النوافذ اللي كانت جوه SettingsActivity، مكانها اتغيّر وبس.
 *
 * The screen's dialogs: the single-choice picker, the message to the developer, and the error log.
 * These are the same dialogs that lived inside SettingsActivity; only their home changed.
 */

/** نافذة اختيار واحد: قارئ الشاشة بيقرا الاختيارات واحد واحد وبيعلن المختار. */
/** A single-choice picker: a screen reader reads the options one by one and announces the pick. */
internal fun SettingsActivity.pick(title: String, options: List<String>, current: String, onChosen: (String) -> Unit) {
    if (options.isEmpty()) return
    val checked = options.indexOf(current).coerceAtLeast(0)
    androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(getString(R.string.settings_pick_title, title))
        .setSingleChoiceItems(options.toTypedArray(), checked) { d, which ->
            d.dismiss()
            onChosen(options[which])
        }
        .setNegativeButton(R.string.settings_close, null)
        .show()
}

/** A message to the developer: the phone's mail app opens with the address and a subject.*/
internal fun SettingsActivity.contactDeveloper() {
    // جوه apply الـthis هو الـIntent مش النشاط، فبناخد مرجع النشاط في متغير قبله.
    // Inside apply the this is the Intent, not the activity, so the activity is held first.
    val ctx: android.content.Context = this
    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
        data = android.net.Uri.parse("mailto:" +android.net.Uri.encode(com.maat.legal.util.ErrorLog.contactEmail(ctx)))
        putExtra(android.content.Intent.EXTRA_SUBJECT, ctx.getString(R.string.dev_contact_subject))
    }
    try {
        startActivity(intent)
    } catch (e: Throwable) {
        com.maat.legal.util.ErrorLog.record(this, "dev_contact", e)
        android.widget.Toast.makeText(this, R.string.err_no_mail_app, android.widget.Toast.LENGTH_LONG).show()
    }
}

/** What went wrong, on this device only, with two ways to send it to the teacher. */
internal fun SettingsActivity.showErrorLog() {
    val lines = com.maat.legal.util.ErrorLog.recent(this)
    val text = if (lines.isEmpty()) getString(R.string.err_empty) else com.maat.legal.util.ErrorLog.reportText(this)
    val dp = resources.displayMetrics.density
    val box = android.widget.LinearLayout(this).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0)
    }
    val view = android.widget.TextView(this).apply {
        setTextAppearance(R.style.Maat_Body)
        this.text = text
        tag = "err_text"
        isFocusable = true
        minHeight = (56 * dp).toInt()
        gravity = android.view.Gravity.CENTER_VERTICAL
    }
    val scroll = android.widget.ScrollView(this).apply { addView(view) }
    box.addView(scroll, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, (240 * dp).toInt()))
    val status = android.widget.TextView(this).apply {
        setTextAppearance(R.style.Maat_Body)
        tag = "err_status"
        isFocusable = true
        minHeight = (56 * dp).toInt()
        accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    box.addView(status, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))

    val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle(R.string.err_dialog_title)
        .setView(box)
        .setPositiveButton(R.string.err_send_mail) { _, _ ->
            try {
                startActivity(com.maat.legal.util.ErrorLog.mailIntent(this))
            } catch (e: Throwable) {
                com.maat.legal.util.ErrorLog.record(this, "error_mail", e)
                android.widget.Toast.makeText(this, R.string.err_no_mail_app, android.widget.Toast.LENGTH_LONG).show()
            }
        }
        .setNeutralButton(R.string.err_send_report, null)
        .setNegativeButton(R.string.err_clear) { _, _ ->
            com.maat.legal.util.ErrorLog.clear(this)
            android.widget.Toast.makeText(this, R.string.err_cleared, android.widget.Toast.LENGTH_SHORT).show()
        }
        .create()
    dialog.setOnShowListener {
        AccessibilityHelper.focusFor(view)

        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            if (lines.isEmpty()) {
                status.text = getString(R.string.err_empty)
                return@setOnClickListener
            }
            status.text = getString(R.string.loading)
            com.maat.legal.util.ErrorLog.upload(this, "manual", lines.last()) { r ->
                runOnUiThread {
                    status.text = when {
                        r.isSuccess -> getString(R.string.err_sent)
                        r.exceptionOrNull()?.message == "LIMIT" -> getString(R.string.err_limit)
                        else -> getString(R.string.err_send_failed)
                    }
                }
            }
        }
    }
    dialog.show()
}
