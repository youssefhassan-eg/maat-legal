package com.maat.legal.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * The once-a-day background check. It makes one small HTTPS request to the public releases page and
 * posts nothing unless a newer version exists. No network or a failed request is silent: the next
 * day's run tries again, and nothing is retried aggressively in between.
 */
class UpdateWorker(appContext: Context, params: WorkerParameters) :CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val current = try {
            applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).let {
                @Suppress("DEPRECATION")
                it.versionCode
            }
        } catch (e: Throwable) {
            return Result.success()
        }
        val result = suspendCancellableCoroutine<kotlin.Result<ReleaseInfo?>> { cont ->
            UpdateChecker.fetchLatest { r -> cont.resume(r) }
        }
        val info = result.getOrNull() ?: return Result.success()
        if (!UpdateChecker.isNewer(info, current)) return Result.success()
        UpdateNotifier.notifyIfNew(applicationContext, info)
        return Result.success()
    }
}
