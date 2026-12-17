package com.maat.legal.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.maat.legal.R
import com.maat.legal.update.ReleaseInfo
import com.maat.legal.update.UpdateCenter
import com.maat.legal.update.UpdateInstaller
import com.maat.legal.update.UpdateProgress
import com.maat.legal.update.UpdateText
import com.maat.legal.ui.compose.UpdateActions
import com.maat.legal.ui.compose.UpdateScreen
import com.maat.legal.ui.compose.UpdateUi

/**
 * شاشة تنزيل التحديث اللي بتفتح بعد «تحديث» في سؤال الفتحة.
 *
 * المسار الطبيعي كله هنا: عدّاد تنزيل واضح، وقارئ الشاشة بيسمع النسبة على خطوات، ولما التنزيل يخلص
 * سؤال صريح «هل تريد تثبيت النسخة؟». مفيش رحلة للإعدادات في المسار ده. الاستثناء الوحيد: أول مرة،
 * لو أندرويد لسه مش سامح لماعت تثبّت تطبيقات، بتظهر شاشة شرح بالكلام قبل ما إعداد النظام يتفتح،
 * وبعد التفعيل المسار بيكمل طبيعي ومش بيتكرر.
 *
 * The update download screen that opens after "update" on the launch question.
 *
 * The whole normal path lives here: a clear download counter, the screen reader hears the percentage
 * on steps, and when the download completes there is the explicit question "do you want to install
 * the version?". There is no trip to the settings screen on this path. The one exception: the first
 * time, when Android has not yet allowed Ma'at to install apps, an explanation in words comes before
 * the system setting opens, and after it is enabled the path continues normally and never repeats.
 */
class UpdateActivity : BaseActivity() {

    /** الحالة اللي الشاشة بترسمها. / The state the screen draws. */
    internal var ui by mutableStateOf(
        UpdateUi(
            heading = "",
            versionText = "",
            statusText = "",
            percent = null,
            percentText = "",
            progressDescription = "",
            installQuestion = null,
            explainer = null,
            explainerAction = null,
            error = null,
            retryLabel = null
        )
    )
        private set

    /** الإصدار اللي الشاشة بتشتغل عليه. / The release this screen works on. */
    internal var info: ReleaseInfo? = null
        private set

    /** آخر خطوة اتعلنت لقارئ الشاشة. / The last step announced to the screen reader. */
    private var announced = 0

    /** مستنيين المستخدم يفعّل إذن التثبيت ويرجع. / Waiting for the user to enable the install permission and come back. */
    private var waitingForPermission = false

    private val actions = object : UpdateActions {
        override fun onRetry() {
            announced = 0
            val i = info
            if (i == null) {
                ui = ui.copy(error = null, retryLabel = null, statusText = getString(R.string.update_checking))
                UpdateCenter.check()
            } else {
                startDownload(i)
            }
        }

        override fun onOpenPermission() = openPermissionSetting()

        override fun onInstallYes() = installNow()

        override fun onInstallNo() = declineInstall()
    }

    /**
     * «لا» على سؤال التثبيت: الشاشة كلها بتقفل والمستخدم بيرجع للتطبيق في مكانه، ومفيش أي توجيه
     * للإعدادات. الملف اللي نزل بيفضل في الكاش وحالته في [UpdateCenter] فاضلة «نزل» — فزر التثبيت
     * في شاشة الإعدادات يفضل شغال زي ما هو لو المستخدم رجع له.
     *
     * "No" on the install question: the whole screen closes and the user is back where they were in
     * the app, with no direction to the settings screen at all. The downloaded file stays in the cache
     * and its state in [UpdateCenter] stays "downloaded" — so the install button on the settings
     * screen keeps working if the user goes back to it.
     */
    internal fun declineInstall() {
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.update_screen_title)
        info = infoFrom(intent)
        ui = ui.copy(heading = getString(R.string.update_download_heading))
        setScreenContent { UpdateScreen(ui, actions) }
        UpdateCenter.observe { onStage(it) }
        if (UpdateCenter.stage is UpdateCenter.Stage.Idle) {
            val i = info
            if (i == null) showError(getString(R.string.update_failed)) else startDownload(i)
        }
    }

    override fun onResume() {
        super.onResume()
        // رجع من إعداد إذن التثبيت: لو الإذن اتفعّل، السؤال بيتعرض على طول. الشرح مابيتكررش.
        // Back from the install-permission setting: when the permission is on, the question appears
        // straight away. The explanation is not repeated.
        if (waitingForPermission && UpdateInstaller.canInstall(this)) {
            waitingForPermission = false
            (UpdateCenter.stage as? UpdateCenter.Stage.Downloaded)?.let { ready() }
        }
    }

    override fun onDestroy() {
        // الشاشة بطلت تسمع: من غير كده المستمع بيفضل شايل شاشة مقفولة.
        // The screen stops listening: otherwise the listener keeps holding a closed screen.
        UpdateCenter.stopObserving()
        super.onDestroy()
    }

    /** بداية التنزيل، والعدّاد بيرجع من الأول. / Starts the download, with the counter back at the start. */
    internal fun startDownload(i: ReleaseInfo) {
        announced = 0
        ui = ui.copy(
            versionText = UpdateText.versionLine(this, i),
            statusText = getString(R.string.update_downloading_start),
            percent = 0,
            percentText = UpdateText.percent(this, 0),
            progressDescription = UpdateText.progressDescription(this, 0),
            installQuestion = null,
            explainer = null,
            explainerAction = null,
            error = null,
            retryLabel = null
        )
        UpdateCenter.download(this, i)
    }

    private fun onStage(stage: UpdateCenter.Stage) {
        when (stage) {
            is UpdateCenter.Stage.Downloading -> {
                UpdateProgress.milestone(stage.percent, announced)?.let { announced = it }
                ui = ui.copy(
                    percent = stage.percent,
                    percentText = UpdateText.percent(this, stage.percent),
                    progressDescription = UpdateText.progressDescription(this, stage.percent),
                    // الحالة بتتغير على الخطوات بس، فاللي بيتعلن مش مع كل نسبة.
                    // The status changes on steps only, so what is announced is not every percentage.
                    statusText = if (announced > 0) UpdateText.downloading(this, announced)
                    else getString(R.string.update_downloading_start)
                )
            }

            is UpdateCenter.Stage.Downloaded -> ready()

            is UpdateCenter.Stage.Failed -> showError(
                if (stage.duringDownload) getString(R.string.update_download_failed) + " (" + stage.code + ")"
                else getString(R.string.update_failed) + " (" + stage.code + ")"
            )

            is UpdateCenter.Stage.Available -> info?.let { startDownload(it) }

            UpdateCenter.Stage.Checking -> ui = ui.copy(statusText = getString(R.string.update_checking))

            UpdateCenter.Stage.NoUpdate -> ui = ui.copy(
                statusText = getString(R.string.update_none, com.maat.legal.BuildConfig.VERSION_NAME)
            )

            UpdateCenter.Stage.Idle -> Unit
        }
    }

    /**
     * التنزيل خلص: سؤال التثبيت. ولو الإذن ناقص، الشرح الأول وبعده إعداد النظام — والسؤال بعد كده.
     *
     * The download is complete: the install question. When the permission is missing, the
     * explanation comes first and then the system setting — and the question after that.
     */
    private fun ready() {
        val canInstall = UpdateInstaller.canInstall(this)
        ui = ui.copy(
            percent = null,
            percentText = "",
            progressDescription = "",
            statusText = UpdateText.downloaded(this, info?.displayVersion.orEmpty()),
            installQuestion = if (canInstall) getString(R.string.update_install_question) else null,
            explainer = if (canInstall) null else getString(R.string.update_permission_explainer),
            explainerAction = if (canInstall) null else getString(R.string.update_open_permission),
            error = null,
            retryLabel = null
        )
        waitingForPermission = !canInstall
    }

    /** «نعم» على سؤال التثبيت: مثبّت النظام بيتفتح، أو يتقال السبب. */
    internal fun installNow() {
        val file = (UpdateCenter.stage as? UpdateCenter.Stage.Downloaded)?.file ?: return
        when (val r = UpdateInstaller.install(this, file)) {
            UpdateInstaller.Result.Started -> ui = ui.copy(installQuestion = null)
            UpdateInstaller.Result.NeedsPermission -> {
                waitingForPermission = true
                ui = ui.copy(
                    installQuestion = null,
                    explainer = getString(R.string.update_permission_explainer),
                    explainerAction = getString(R.string.update_open_permission)
                )
            }
            UpdateInstaller.Result.BadSignature -> showError(getString(R.string.update_signature_failed))
            UpdateInstaller.Result.MissingFile -> showError(getString(R.string.update_file_missing))
            is UpdateInstaller.Result.Failed -> showError(getString(R.string.update_install_failed, r.reason))
        }
    }

    /** زرار الشرح: إعداد النظام لماعت نفسها، والسبب بيتقال لو الشاشة ماتفتحتش. */
    internal fun openPermissionSetting() {
        try {
            startActivity(UpdateInstaller.permissionIntent(this))
        } catch (e: Throwable) {
            showError(getString(R.string.update_permission_settings_failed, UpdateInstaller.describe(e)))
        }
    }

    private fun showError(text: String) {
        ui = ui.copy(
            percent = null,
            percentText = "",
            progressDescription = "",
            installQuestion = null,
            error = text,
            retryLabel = getString(R.string.update_retry)
        )
    }

    companion object {
        // رقم البناء الداخلي بيتنقل في الـIntent للمقارنة بس، ومابيتعرضش على الشاشة في أي حال.
        // The internal build number travels in the intent for comparison only, and is never shown on
        // the screen at all.
        private const val EXTRA_CODE = "code"
        private const val EXTRA_TAG = "tag"
        private const val EXTRA_URL = "url"
        private const val EXTRA_SHA = "sha"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_VERSION = "version"

        fun intent(context: Context, info: ReleaseInfo): Intent =
            Intent(context, UpdateActivity::class.java)
                .putExtra(EXTRA_CODE, info.versionCode)
                .putExtra(EXTRA_TAG, info.tag)
                .putExtra(EXTRA_URL, info.apkUrl)
                .putExtra(EXTRA_SHA, info.sha256)
                .putExtra(EXTRA_SIZE, info.sizeBytes)
                .putExtra(EXTRA_VERSION, info.displayVersion)

        /** الإصدار اللي جاي مع الشاشة، أو null لو الشاشة اتفتحت من غير إصدار. */
        internal fun infoFrom(intent: Intent): ReleaseInfo? {
            val url = intent.getStringExtra(EXTRA_URL)?.takeIf { it.isNotBlank() } ?: return null
            return ReleaseInfo(
                versionCode = intent.getIntExtra(EXTRA_CODE, 0),
                tag = intent.getStringExtra(EXTRA_TAG).orEmpty(),
                apkUrl = url,
                notes = "",
                sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
                sha256 = intent.getStringExtra(EXTRA_SHA).orEmpty(),
                displayVersion = intent.getStringExtra(EXTRA_VERSION).orEmpty()
            )
        }
    }
}
