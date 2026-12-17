package com.maat.legal.ui

import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateInstaller
import com.maat.legal.update.UpdateText

/**
 * فحص التحديث وتنزيله وتثبيته من شاشة الإعدادات: تحويل حالة UpdateCenter لكلام على الشاشة، والتثبيت
 * مرة واحدة لكل تنزيل، والتحقق من التوقيع قبل ما المثبّت يتفتح.
 *
 * الشاشة دي هي المكان اليدوي الوحيد للتحديث. المسار الطبيعي بعد سؤال الفتحة بقى في شاشة التنزيل
 * ([UpdateActivity]) من غير أي رحلة للإعدادات.
 *
 * Checking, downloading and installing an update from the settings screen: turning the UpdateCenter
 * state into words on screen, installing once per download, and checking the signature before the
 * installer opens.
 *
 * This screen is the one manual place for updates. The normal path after the launch question now
 * lives on the download screen ([UpdateActivity]), with no trip to the settings screen.
 */

/** الشاشة بتترجم حالة التحديث لكلام مفهوم، وبتسيب التنزيل يكمل لو الشاشة اتعادت. */
internal fun SettingsActivity.renderUpdate(s: UpdateCenter.Stage) {
    state.updateInstallLabel = null
    when (s) {
        UpdateCenter.Stage.Idle ->
            state.updateStatus = getString(R.string.update_current, BuildConfig.VERSION_NAME)
        UpdateCenter.Stage.Checking ->
            state.updateStatus = getString(R.string.update_checking)
        UpdateCenter.Stage.NoUpdate ->
            state.updateStatus = getString(R.string.update_none, BuildConfig.VERSION_NAME)
        is UpdateCenter.Stage.Available -> {
            state.updateStatus = UpdateText.available(this, s.info)
            state.updateInstallLabel = UpdateText.downloadLabel(this, s.info)
        }
        is UpdateCenter.Stage.Downloading ->
            state.updateStatus = UpdateText.downloading(this, s.percent)
        is UpdateCenter.Stage.Downloaded ->
            renderDownloaded(s.file, s.version)
        is UpdateCenter.Stage.Failed ->
            // كود NO_DIGEST ليه جملة بتقول السبب للدكتور، مش «تعذّر التحديث» وبس.
            // The NO_DIGEST code gets a line that says the reason, not just "could not update".
            state.updateStatus = when (s.code) {
                "NO_DIGEST" -> getString(R.string.update_no_digest) + " (" + s.code + ")"
                else -> if (s.duringDownload) getString(R.string.update_download_failed) + " (" + s.code + ")"
                    else getString(R.string.update_failed) + " (" + s.code + ")"
            }
    }
}

/** الملف الجاهز من شاشة الإعدادات: زر يدوي واضح يقول اللي بعده. */
private fun SettingsActivity.renderDownloaded(file: java.io.File, version: String) {
    when {
        !file.isFile || !file.canRead() -> {
            state.updateStatus = getString(R.string.update_file_missing)
            state.updateInstallLabel = getString(R.string.update_redownload)
        }
        !UpdateInstaller.canInstall(this) -> {
            state.updateStatus = getString(R.string.update_need_permission)
            state.updateInstallLabel = getString(R.string.update_open_permission)
        }
        else -> {
            state.updateStatus = UpdateText.downloaded(this, version)
            state.updateInstallLabel = UpdateText.installLabel(this, version)
        }
    }
}

/** ضغطة المستخدم على «تثبيت النسخة»: مثبّت النظام، أو سبب رفضه. */
internal fun SettingsActivity.installOnce(file: java.io.File) {
    when (val r = UpdateInstaller.install(this, file)) {
        UpdateInstaller.Result.Started -> Unit
        UpdateInstaller.Result.NeedsPermission -> openInstallPermissionSettings()
        UpdateInstaller.Result.BadSignature -> state.updateStatus = getString(R.string.update_signature_failed)
        UpdateInstaller.Result.MissingFile -> {
            state.updateStatus = getString(R.string.update_file_missing)
            state.updateInstallLabel = getString(R.string.update_redownload)
        }
        is UpdateInstaller.Result.Failed ->
            state.updateStatus = getString(R.string.update_install_failed, r.reason)
    }
}

internal fun SettingsActivity.handleDownloadedUpdate(file: java.io.File) {
    when {
        !file.isFile || !file.canRead() -> {
            state.updateStatus = getString(R.string.update_file_missing)
            state.updateInstallLabel = getString(R.string.update_redownload)
            UpdateCenter.check()
        }
        !UpdateInstaller.canInstall(this) -> openInstallPermissionSettings()
        else -> installOnce(file)
    }
}

internal fun SettingsActivity.openInstallPermissionSettings() {
    state.updateStatus = getString(R.string.update_need_permission)
    state.updateInstallLabel = getString(R.string.update_open_permission)
    try {
        startActivity(UpdateInstaller.permissionIntent(this))
    } catch (e: Throwable) {
        state.updateStatus = getString(R.string.update_permission_settings_failed, UpdateInstaller.describe(e))
    }
}
