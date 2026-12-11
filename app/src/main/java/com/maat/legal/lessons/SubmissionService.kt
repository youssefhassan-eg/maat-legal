package com.maat.legal.lessons

import android.content.Context
import android.net.ConnectivityManager

object SubmissionService {
    @Volatile var backend: SubmissionBackend = FirebaseSubmissionBackend()

    /** Tests replace this; production leaves it null. */
    @Volatile var onlineOverride: Boolean? = null

    fun isOnline(context: Context): Boolean = onlineOverride ?: try {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = if (net == null) null else cm.getNetworkCapabilities(net)
        caps != null &&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) { false }
}
