package com.maat.legal.update

import android.content.Context
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.util.toArabicDigits

/**
 * كلام التحديث اللي المستخدم بيقراه.
 *
 * رقم البناء الداخلي (versionCode) مابيتقالش للمستخدم في أي جملة من المسار ده: اللي بيتقال هو رقم
 * النسخة اللي صاحب التطبيق ناشرها، زي ١.٢. الإصدار اللي مش ناشر اسم نسخة بيتوصف من غير رقم خالص،
 * أحسن ما يظهر رقم بناء مش مفهوم أو غلط.
 *
 * The words of the update path.
 *
 * The internal build number (versionCode) is never said to the user in any sentence of this path:
 * what is said is the version name the release publishes, such as 1.2. A release that publishes no
 * version name is described without any number at all, rather than showing a build number nobody
 * understands or trusts.
 */
object UpdateText {

    /** رقم النسخة للعرض بأرقام الواجهة، أو فاضي لو الإصدار مش ناشر اسم نسخة. */
    fun version(info: ReleaseInfo): String = info.displayVersion.trim().toArabicDigits()

    /** سطر رقم النسخة تحت عنوان الشاشة، أو فاضي لما مفيش رقم نعرضه. */
    fun versionLine(context: Context, info: ReleaseInfo): String {
        val v = version(info)
        return if (v.isEmpty()) "" else context.getString(R.string.update_version_line, v)
    }

    fun available(context: Context, info: ReleaseInfo): String {
        val v = version(info)
        return if (v.isEmpty()) context.getString(R.string.update_available_unnamed)
        else context.getString(R.string.update_available, v)
    }

    fun downloadLabel(context: Context, info: ReleaseInfo): String {
        val v = version(info)
        return if (v.isEmpty()) context.getString(R.string.update_download_unnamed)
        else context.getString(R.string.update_download, v)
    }

    /** سؤال الفتحة: «توجد نسخة أحدث من ماعت: ١.٢. نسختك الحالية ١.١.١. هل تريد التحديث الآن؟» */
    fun question(context: Context, info: ReleaseInfo): String {
        val v = version(info)
        return if (v.isEmpty()) context.getString(R.string.update_dialog_message_unnamed, BuildConfig.VERSION_NAME)
        else context.getString(R.string.update_dialog_message, v, BuildConfig.VERSION_NAME)
    }

    /** النسبة اللي بتتعلن: بتنادي عليها الشاشة على خطوات، مش مع كل نسبة. */
    fun downloading(context: Context, percent: Int): String =
        context.getString(R.string.update_downloading, percent.coerceIn(0, 100).toArabicDigits())

    /** العدّاد الظاهر على الشاشة: النسبة الحالية نفسها. */
    fun percent(context: Context, percent: Int): String =
        context.getString(R.string.update_percent, percent.coerceIn(0, 100).toArabicDigits())

    /** وصف شريط التقدم لقارئ الشاشة. */
    fun progressDescription(context: Context, percent: Int): String =
        context.getString(R.string.update_progress_desc, percent.coerceIn(0, 100).toArabicDigits())

    fun downloaded(context: Context, version: String): String =
        if (version.isBlank()) context.getString(R.string.update_downloaded_unnamed)
        else context.getString(R.string.update_downloaded, version.toArabicDigits())

    fun installLabel(context: Context, version: String): String =
        if (version.isBlank()) context.getString(R.string.update_install_unnamed)
        else context.getString(R.string.update_install, version.toArabicDigits())
}
