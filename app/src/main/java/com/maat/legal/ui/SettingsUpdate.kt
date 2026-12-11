package com.maat.legal.ui

import android.os.Build
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.update.UpdateCenter
import com.maat.legal.util.toArabicDigits

/**
 * فحص التحديث وتنزيله وتثبيته: تحويل حالة UpdateCenter لكلام على الشاشة، والتثبيت مرة واحدة
 * لكل تنزيل، والتحقق من التوقيع قبل ما المثبّت يتفتح.
 */

/** الشاشة بتترجم حالة التحديث لكلام مفهوم، وبتسيب التنزيل يكمل لو الشاشة اتعادت. */
internal fun SettingsActivity.renderUpdate(s: UpdateCenter.Stage) {
    state.updateInstallLabel = null
    when (s) {
        UpdateCenter.Stage.Idle ->
            state.updateStatus = getString(R.string.update_current, BuildConfig.VERSION_CODE.toArabicDigits())
        UpdateCenter.Stage.Checking ->
            state.updateStatus = getString(R.string.update_checking)
        UpdateCenter.Stage.NoUpdate ->
            state.updateStatus = getString(R.string.update_none, BuildConfig.VERSION_CODE.toArabicDigits())
        is UpdateCenter.Stage.Available -> {
            val v = s.info.versionCode.toArabicDigits()
            state.updateStatus = getString(R.string.update_available, v)
            state.updateInstallLabel = getString(R.string.update_download, v)
            if (autoDownload) {
                autoDownload = false
                UpdateCenter.download(this, s.info)
            }
        }
        is UpdateCenter.Stage.Downloading ->
            state.updateStatus = getString(R.string.update_downloading, s.percent.toArabicDigits())
        is UpdateCenter.Stage.Downloaded -> {
            if (autoInstallAfterDownload) {
                autoInstallAfterDownload = false
                handleDownloadedUpdate(s.file, s.versionCode)
            } else {
                renderDownloaded(s.file, s.versionCode)
            }
        }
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

/** بعد قبول حوار التحديث، يبدأ التنزيل ثم التثبيت؛ ومن شاشة الإعدادات يظهر زر يدوي واضح. */
private fun SettingsActivity.renderDownloaded(file: java.io.File, version: Int) {
    when {
        !file.isFile || !file.canRead() -> {
            state.updateStatus = getString(R.string.update_file_missing)
            state.updateInstallLabel = getString(R.string.update_redownload)
        }
        Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls() -> {
            state.updateStatus = getString(R.string.update_need_permission)
            state.updateInstallLabel = getString(R.string.update_open_permission)
        }
        else -> {
            state.updateStatus = getString(R.string.update_downloaded, version.toArabicDigits())
            state.updateInstallLabel = getString(R.string.update_install, version.toArabicDigits())
        }
    }
}

/** ضغطة المستخدم تعيد المحاولة حتى لو فشلت محاولة سابقة. */
internal fun SettingsActivity.installOnce(file: java.io.File, version: Int) = installApk(file, version)

internal fun SettingsActivity.handleDownloadedUpdate(file: java.io.File, version: Int) {
    when {
        !file.isFile || !file.canRead() -> {
            state.updateStatus = getString(R.string.update_file_missing)
            state.updateInstallLabel = getString(R.string.update_redownload)
            autoDownload = true
            UpdateCenter.check()
        }
        Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls() -> openInstallPermissionSettings()
        else -> installOnce(file, version)
    }
}

internal fun SettingsActivity.openInstallPermissionSettings() {
    state.updateStatus = getString(R.string.update_need_permission)
    state.updateInstallLabel = getString(R.string.update_open_permission)
    try {
        startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
    } catch (e: Throwable) {
        state.updateStatus = getString(R.string.update_permission_settings_failed, describeInstallError(e))
    }
}

private fun describeInstallError(e: Throwable): String =
    e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

private fun SettingsActivity.installApk(file: java.io.File, version: Int) {
    if (!file.isFile || !file.canRead()) {
        state.updateStatus = getString(R.string.update_file_missing)
        state.updateInstallLabel = getString(R.string.update_redownload)
        return
    }
    state.updateStatus = getString(R.string.update_downloaded, version.toArabicDigits())
    // البصمة قبل التثبيت: الملف لازم يكون موقّع بنفس توقيع التطبيق المستطّب. توقيع مختلف — أو
    // توقيع مش مقروء — معناه إن الملف مش من عندنا، فالتثبيت بيترفض ويبان السبب.
    // The fingerprint before installing: the file has to be signed with the same certificate as
    // the installed app. A different one — or one that cannot be read — means the file is not
    // ours, so the install is refused and the reason is shown.
    if (!signedLikeUs(file)) {
        state.updateStatus = getString(R.string.update_signature_failed)
        return
    }
    if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
        openInstallPermissionSettings()
        return
    }
    try {
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    } catch (e: Throwable) {
        state.updateStatus = getString(R.string.update_install_failed, describeInstallError(e))
        state.updateInstallLabel = getString(R.string.update_install, version.toArabicDigits())
    }
}

/** بيقارن توقيع ملف الـAPK اللي نزل بتوقيع التطبيق المستطّب. */
@Suppress("DEPRECATION")
private fun SettingsActivity.signedLikeUs(file: java.io.File): Boolean = try {
    val flags = android.content.pm.PackageManager.GET_SIGNATURES
    val mine = packageManager.getPackageInfo(packageName, flags).signatures
        ?.map { it.toCharsString() }?.toSet().orEmpty()
    val theirs = packageManager.getPackageArchiveInfo(file.absolutePath, flags)?.signatures
        ?.map { it.toCharsString() }?.toSet().orEmpty()
    mine.isNotEmpty() && theirs.isNotEmpty() && mine == theirs
} catch (e: Throwable) {
    false
}
