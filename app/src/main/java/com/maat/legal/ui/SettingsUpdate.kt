package com.maat.legal.ui

import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.lessons.failureCode
import com.maat.legal.update.UpdateCenter
import com.maat.legal.util.toArabicDigitsOf

/**
 * فحص التحديث وتنزيله وتثبيته: تحويل حالة UpdateCenter لكلام على الشاشة، والتثبيت مرة واحدة
 * لكل تنزيل، والتحقق من التوقيع قبل ما المثبّت يتفتح.
 *
 * The update check, download and install: turning an UpdateCenter stage into on-screen words,
 * installing once per download, and checking the signature before the installer opens.
 */

/** الشاشة بتترجم حالة التحديث لكلام مفهوم، وبتسيب التنزيل يكمل لو الشاشة اتعادت. */
/** The screen turns the update stage into plain words, and lets a download survive a recreate. */
internal fun SettingsActivity.renderUpdate(s: UpdateCenter.Stage) {
    state.updateInstallLabel = null
    when (s) {
        UpdateCenter.Stage.Idle ->
            state.updateStatus = getString(R.string.update_current, toArabicDigitsOf(BuildConfig.VERSION_CODE))
        UpdateCenter.Stage.Checking ->
            state.updateStatus = getString(R.string.update_checking)
        UpdateCenter.Stage.NoUpdate ->
            state.updateStatus = getString(R.string.update_none, toArabicDigitsOf(BuildConfig.VERSION_CODE))
        is UpdateCenter.Stage.Available -> {
            val v = toArabicDigitsOf(s.info.versionCode)
            state.updateStatus = getString(R.string.update_available, v)
            state.updateInstallLabel = getString(R.string.update_download, v)
            if (autoDownload) {
                autoDownload = false
                UpdateCenter.download(this, s.info)
            }
        }
        is UpdateCenter.Stage.Downloading ->
            state.updateStatus = getString(R.string.update_downloading, toArabicDigitsOf(s.percent))
        is UpdateCenter.Stage.Downloaded -> {
            state.updateStatus = getString(R.string.update_downloaded, toArabicDigitsOf(s.versionCode))
            installOnce(s.file, s.versionCode)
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

/** المثبّت بيتفتح مرة واحدة لكل تنزيل، مش مع كل شاشة بتتعاد. */
/** The installer opens once per download, not with every screen that is recreated. */
internal fun SettingsActivity.installOnce(file: java.io.File, version: Int) {
    if (UpdateCenter.installHandled) return
    UpdateCenter.markInstallHandled()
    installApk(file, version)
}

private fun SettingsActivity.installApk(file: java.io.File, version: Int) {
    state.updateStatus = getString(R.string.update_downloaded, toArabicDigitsOf(version))
    // البصمة قبل التثبيت: الملف لازم يكون موقّع بنفس توقيع التطبيق المستطّب. توقيع مختلف — أو
    // توقيع مش مقروء — معناه إن الملف مش من عندنا، فالتثبيت بيترفض ويبان السبب.
    // The fingerprint before installing: the file has to be signed with the same certificate as
    // the installed app. A different one — or one that cannot be read — means the file is not
    // ours, so the install is refused and the reason is shown.
    if (!signedLikeUs(file)) {
        state.updateStatus = getString(R.string.update_signature_failed)
        return
    }
    if (android.os.Build.VERSION.SDK_INT >= 26 &&!packageManager.canRequestPackageInstalls()) {
        state.updateStatus = getString(R.string.update_need_permission)
        try {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:$packageName")))
        } catch (e: Throwable) {
            state.updateStatus = getString(R.string.update_need_permission)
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
        state.updateStatus = getString(R.string.update_install_failed) + " (" + failureCode(e) + ")"
    }
}

/** بيقارن توقيع ملف الـAPK اللي نزل بتوقيع التطبيق المستطّب. */
/** Compares the downloaded APK's certificate with the installed app's. */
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
