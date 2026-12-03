package com.maat.legal.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.databinding.ActivitySettingsBinding
import com.maat.legal.lessons.failureCode
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateChecker
import com.maat.legal.update.UpdateDownloader
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.ThemeManager
import com.maat.legal.util.toArabicDigitsOf

class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private var pendingAnnounce: String? = null
    private var pendingRelease: ReleaseInfo? = null
    private var checking = false
    private var downloading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.settings_title)
        pendingAnnounce = savedInstanceState?.getString(KEY_ANNOUNCE)

        listOf(binding.settingsTitle, binding.fontHeading, binding.themeHeading, binding.updateHeading).forEach { AccessibilityHelper.markHeading(it) }

        buildThemeRadios()
        renderFont()

        binding.fontSmaller.setOnClickListener { changeStep(-1) }
        binding.fontLarger.setOnClickListener { changeStep(+1) }
        binding.settingsClose.setOnClickListener { finish() }
        binding.updateStatus.text = getString(R.string.update_current, toArabicDigitsOf(BuildConfig.VERSION_CODE))
        binding.updateInstall.visibility = View.GONE
        binding.updateCheck.setOnClickListener { checkForUpdate() }
        binding.updateInstall.setOnClickListener { startDownload() }

        pendingAnnounce?.let { msg ->
            binding.fontStatus.contentDescription = msg
            binding.fontStatus.post { binding.fontStatus.contentDescription = null }
            if (msg.isNotEmpty()) AccessibilityHelper.focusFor(binding.fontStatus)
        }
    }

    private fun renderFont() {
        val step = ThemeManager.fontStep(this)
        var line = getString(R.string.font_status, ThemeManager.percent(step))
        if (step == 0) line += ". " + getString(R.string.font_at_min)
        if (step == ThemeManager.fontSteps.size - 1) line += ". " + getString(R.string.font_at_max)
        binding.fontStatus.text = line
        // A button at its limit is still reachable, and says so; it just does nothing.
    }

    private fun changeStep(delta: Int) {
        val now = ThemeManager.fontStep(this)
        val next = (now + delta).coerceIn(0, ThemeManager.fontSteps.size - 1)
        if (next == now) {
            renderFont()
            binding.fontStatus.announceForAccessibility(binding.fontStatus.text)
            return
        }
        ThemeManager.setFontStep(this, next)
        var msg = getString(R.string.font_status, ThemeManager.percent(next))
        if (next == 0) msg += ". " + getString(R.string.font_at_min)
        if (next == ThemeManager.fontSteps.size - 1) msg += ". " + getString(R.string.font_at_max)
        pendingAnnounce = msg
        recreate()
    }

    private fun buildThemeRadios() {
        val group = binding.themeGroup
        val current = ThemeManager.themeKey(this)
        ThemeManager.themes.forEach { opt ->
            val rb = RadioButton(this)
            rb.id = View.generateViewId()
            rb.text = getString(opt.nameRes)
            rb.contentDescription = getString(opt.descRes)
            rb.textSize = 18f
            rb.minHeight = resources.getDimensionPixelSize(R.dimen.touch_min)
            rb.setPadding(16, 12, 16, 12)
            rb.setBackgroundResource(R.drawable.bg_card_ripple)
            rb.setTextColor(themeColor(R.attr.maatText))
            rb.isChecked = opt.key == current
            val lp = RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 6, 0, 6)
            group.addView(rb, lp)
            rb.setOnClickListener {
                if (ThemeManager.themeKey(this) == opt.key) return@setOnClickListener
                ThemeManager.setThemeKey(this, opt.key)
                pendingAnnounce = getString(R.string.theme_selected_announce, getString(opt.nameRes))
                recreate()
            }
        }
    }

    private fun themeColor(attr: Int): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }


    // ------------------------------------------------------------- app update

    private fun checkForUpdate() {
        if (checking || downloading) return
        checking = true
        pendingRelease = null
        binding.updateInstall.visibility = View.GONE
        binding.updateStatus.text = getString(R.string.update_checking)
        UpdateChecker.fetchLatest { r ->
            runOnUiThread {
                checking = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ info ->
                    if (UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE)) {
                        pendingRelease = info
                        val v = toArabicDigitsOf(info!!.versionCode)
                        binding.updateStatus.text = getString(R.string.update_available, v)
                        binding.updateInstall.text = getString(R.string.update_download, v)
                        binding.updateInstall.visibility = View.VISIBLE
                        AccessibilityHelper.focusFor(binding.updateStatus)
                    } else {
                        binding.updateStatus.text = getString(R.string.update_none, toArabicDigitsOf(BuildConfig.VERSION_CODE))
                    }
                }, { e ->
                    binding.updateStatus.text = getString(R.string.update_failed) + " (" + failureCode(e) + ")"
                })
            }
        }
    }

    private fun startDownload() {
        val info = pendingRelease ?: return
        if (downloading) return
        downloading = true
        binding.updateInstall.visibility = View.GONE
        binding.updateStatus.text = getString(R.string.update_downloading, toArabicDigitsOf(0))
        val dest = java.io.File(cacheDir, "updates/maat-${info.versionCode}.apk")
        UpdateDownloader.download(info.apkUrl, dest, { pct ->
            runOnUiThread {
                if (!isFinishing && !isDestroyed) binding.updateStatus.text = getString(R.string.update_downloading, toArabicDigitsOf(pct))
            }
        }, { r ->
            runOnUiThread {
                downloading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                r.fold({ file -> installApk(file, info.versionCode) }, { e ->
                    binding.updateStatus.text = getString(R.string.update_download_failed) + " (" + failureCode(e) + ")"
                })
            }
        })
    }

    private fun installApk(file: java.io.File, version: Int) {
        binding.updateStatus.text = getString(R.string.update_downloaded, toArabicDigitsOf(version))
        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            binding.updateStatus.text = getString(R.string.update_need_permission)
            try {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
            } catch (e: Throwable) {
                binding.updateStatus.text = getString(R.string.update_need_permission)
            }
            return
        }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val i = android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Throwable) {
            binding.updateStatus.text = getString(R.string.update_install_failed) + " (" + failureCode(e) + ")"
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_ANNOUNCE, pendingAnnounce)
    }

    private companion object { const val KEY_ANNOUNCE = "announce" }
}
