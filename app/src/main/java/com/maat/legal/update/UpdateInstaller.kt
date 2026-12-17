package com.maat.legal.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * فتح مثبّت النظام على ملف الـAPK اللي نزل.
 *
 * قبل الفتح بيتأكد من حاجتين: إن الملف موقّع بنفس توقيع التطبيق المستطّب (وإلا يبقى الملف مش من
 * عندنا)، وإن أندرويد سامح لماعت تثبّت تطبيقات. لو الإذن ناقص بيرجّع [Result.NeedsPermission]
 * والشاشة اللي فوق هي اللي بتشرح وتفتح إعداد النظام — الإذن مابيتفتحش من غير كلام قبله.
 *
 * Opening the system installer on the downloaded APK.
 *
 * Before it opens, two things are checked: the file is signed with the same certificate as the
 * installed app (otherwise it is not ours), and Android lets Ma'at install apps. A missing permission
 * comes back as [Result.NeedsPermission], and the screen above explains it in words before it opens
 * the system setting — the permission is never opened without that explanation first.
 */
object UpdateInstaller {

    /** نتيجة محاولة التثبيت. / The outcome of one install attempt. */
    sealed class Result {
        /** المثبّت اتفتح. / The installer was opened. */
        object Started : Result()

        /** أندرويد لسه مش سامح لماعت تثبّت تطبيقات. / Android has not allowed Ma'at to install apps yet. */
        object NeedsPermission : Result()

        /** الملف مش موقّع بتوقيع ماعت. / The file is not signed with Ma'at's certificate. */
        object BadSignature : Result()

        /** الملف مش موجود أو مش مقروء. / The file is missing or unreadable. */
        object MissingFile : Result()

        /** فشل تاني، والسبب بيتقال للمستخدم. / Another failure, with a reason to say. */
        data class Failed(val reason: String) : Result()
    }

    /** الاختبارات بتحطّ هنا؛ الإنتاج بيسيبه null. / Tests replace this; production leaves it null. */
    @Volatile var signatureCheckOverride: ((Context, File) -> Boolean)? = null

    /** الاختبارات بتحطّ هنا؛ الإنتاج بيسيبه null. / Tests replace this; production leaves it null. */
    @Volatile var canInstallOverride: ((Context) -> Boolean)? = null

    /**
     * الاختبارات بتحطّ هنا؛ الإنتاج بيسيبه null. مسار الملف للمثبّت بيمر على FileProvider في الإنتاج،
     * والاختبارات بتستبدله بمسار ثابت.
     *
     * Tests replace this; production leaves it null. The installer's file URI goes through
     * FileProvider in production, and the tests replace it with a fixed one.
     */
    @Volatile var uriOverride: ((Context, File) -> Uri)? = null

    /** هل أندرويد سامح لماعت تثبّت تطبيقات دلوقتي. / Whether Android lets Ma'at install apps now. */
    fun canInstall(context: Context): Boolean =
        canInstallOverride?.invoke(context)
            ?: (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls())

    /** شاشة إذن التثبيت لماعت نفسها، مش لقائمة التطبيقات كلها. / Ma'at's own install-permission screen. */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))

    /** سبب الفشل بكلام قصير يتقال. / The failure's reason, in a short phrase that can be said. */
    fun describe(e: Throwable): String =
        e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    fun install(context: Context, file: File): Result {
        if (!file.isFile || !file.canRead()) return Result.MissingFile
        val check = signatureCheckOverride ?: { c: Context, f: File -> signedLikeUs(c, f) }
        if (!check(context, file)) return Result.BadSignature
        if (!canInstall(context)) return Result.NeedsPermission
        return try {
            val uri = uriOverride?.invoke(context, file)
                ?: FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            Result.Started
        } catch (e: Throwable) {
            Result.Failed(describe(e))
        }
    }

    /** بيقارن توقيع ملف الـAPK اللي نزل بتوقيع التطبيق المستطّب. */
    @Suppress("DEPRECATION")
    fun signedLikeUs(context: Context, file: File): Boolean = try {
        val flags = android.content.pm.PackageManager.GET_SIGNATURES
        val mine = context.packageManager.getPackageInfo(context.packageName, flags).signatures
            ?.map { it.toCharsString() }?.toSet().orEmpty()
        val theirs = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)?.signatures
            ?.map { it.toCharsString() }?.toSet().orEmpty()
        mine.isNotEmpty() && theirs.isNotEmpty() && mine == theirs
    } catch (e: Throwable) {
        false
    }
}
