package com.maat.legal.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Registers the daily update check. The work is unique, so opening the app a hundred times still
 * leaves exactly one scheduled check, and it only runs when the phone has a network.
 */
object UpdateScheduler {
    private const val WORK_NAME = "maat_update_check"

    fun schedule(c: Context) {
        try {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)

.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(c)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } catch (e: Throwable) {
            // No WorkManager on this device (or in a test): the launch check and the manual button
            // still work, so nothing is lost.
        }
    }
}
