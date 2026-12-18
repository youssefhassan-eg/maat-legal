package com.maat.legal.ui

import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateInstaller
import com.maat.legal.update.UpdateText

/**
 * فحص التحديث من شاشة الإعدادات، وتثبيت النسخة اللي نزلت خلاص: تحويل حالة UpdateCenter لكلام على
 * الشاشة، والتثبيت مرة واحدة لكل تنزيل، والتحقق من التوقيع قبل ما المثبّت يتفتح.
 *
 * الإعدادات مابتعدّش تنزيل: لما الفحص يلاقي نسخة أحدث، شاشة التحديث الكاملة ([UpdateActivity])
 * بتفتح بنفسها بالعداد وسؤال التثبيت، زي ما بتفتح بعد «تحديث» في سؤال الفتحة بالظبط، والإعدادات
 * بتقول بس إن التنزيل شغال.
 *
 * Checking for an update from the settings screen, and installing one that is already downloaded:
 * turning the UpdateCenter state into words on screen, installing once per download, and checking the
 * signature before the installer opens.
 *
 * The settings screen never counts a download. When the check finds a newer version, the full update
 * screen ([UpdateActivity]) opens by itself with its counter and its install question, exactly as it
 * does after "update" on the launch question; the settings only say that the download is running.
 */

/** الشاشة بتترجم حالة التحديث لكلام مفهوم، وبتفتح شاشة التحديث لما تلاقي نسخة أحدث. */
internal fun SettingsActivity.renderUpdate(s: UpdateCenter.Stage) {
    state.updateInstallLabel = null
    when (s) {
        UpdateCenter.Stage.Idle -> {
            openedUpdateVersion = 0
            state.updateStatus = getString(R.string.update_current, BuildConfig.VERSION_NAME)
        }
        UpdateCenter.Stage.Checking ->
            state.updateStatus = getString(R.string.update_checking)
        UpdateCenter.Stage.NoUpdate -> {
            openedUpdateVersion = 0
            state.updateStatus = getString(R.string.update_none, BuildConfig.VERSION_NAME)
        }
        // نسخة أحدث: شاشة التحديث الكاملة بتفتح بنفسها بالعداد وسؤال التثبيت، والعداد مش هنا.
        // A newer version: the full update screen opens by itself with its counter and install
        // question, and the counter is not here.
        is UpdateCenter.Stage.Available -> {
            state.updateStatus = UpdateText.available(this, s.info)
            openUpdateScreen(s.info)
        }
        // التنزيل شغال في شاشة التحديث: الإعدادات بتقول كده بجملة ثابتة، بلا نسبة ولا عدّاد بيتحرك.
        // The download runs on the update screen: the settings say so in one steady line, with no
        // percentage and no moving counter.
        is UpdateCenter.Stage.Downloading ->
            state.updateStatus = getString(R.string.update_downloading_start)
        is UpdateCenter.Stage.Downloaded ->
            renderDownloaded(s.file, s.version)
        is UpdateCenter.Stage.Failed -> {
            openedUpdateVersion = 0
            // كود NO_DIGEST ليه جملة بتقول السبب للدكتور، مش «تعذّر التحديث» وبس.
            // The NO_DIGEST code gets a line that says the reason, not just "could not update".
            state.updateStatus = when (s.code) {
                "NO_DIGEST" -> getString(R.string.update_no_digest) + " (" + s.code + ")"
                else -> if (s.duringDownload) getString(R.string.update_download_failed) + " (" + s.code + ")"
                    else getString(R.string.update_failed) + " (" + s.code + ")"
            }
        }
    }
}

/**
 * فتح شاشة التحديث الكاملة على إصدار، مرة واحدة لكل إصدار في الشاشة دي.
 *
 * التكرار مقصود منعه: حالة [UpdateCenter] بتوصل للمستمع أكتر من مرة (عند الفحص وعند الرجوع للشاشة)،
 * ومن غير الحارس ده الشاشة كانت هتفتح مرتين على نفس الإصدار.
 *
 * Opening the full update screen on a release, once per release on this screen.
 *
 * The repeat is deliberate to block: the [UpdateCenter] state reaches the listener more than once
 * (on the check and again when the screen comes back), and without this guard the screen would open
 * twice on the same release.
 */
internal fun SettingsActivity.openUpdateScreen(info: ReleaseInfo) {
    if (openedUpdateVersion == info.versionCode) return
    openedUpdateVersion = info.versionCode
    startActivity(UpdateActivity.intent(this, info))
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
