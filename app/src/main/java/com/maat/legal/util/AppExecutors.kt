package com.maat.legal.util

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * كل خيوط الشغل في مكان واحد: الملفات، الشبكة، والخيط الرئيسي.
 * Every worker thread the app uses lives here: file work, network work, and the main thread.
 */
object AppExecutors {
    /** قراءة وكتابة الملفات وقاعدة البيانات على الجهاز. */
    val diskIO: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "maat-disk") }

    /** طلبات الشبكة: فايربيز وسيرفر التحديث. */
    val networkIO: ExecutorService = Executors.newFixedThreadPool(2) { r -> Thread(r, "maat-net") }

    /** الخيط الرئيسي، للرجوع من الشغل اللي فوق. */
    val mainThread: Handler = Handler(Looper.getMainLooper())

    /**
     * بيستنى كل الشغل اللي على [diskIO] و[networkIO] يخلص. الاختبارات بتستدعيها بين الاختبارات: شاشة بتتقفل
     * وسايبة تاسك بيفتح قاعدة البيانات في الاختبار اللي بعده وبيضيّع بيانات المستخدم.
     */
    fun drain(timeoutMillis: Long = 5000): Boolean {
        val barrier = java.util.concurrent.CountDownLatch(2)
        diskIO.execute { barrier.countDown() }
        networkIO.execute { barrier.countDown() }
        return try {
            barrier.await(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    /** ينفّذ على الخيط الرئيسي، أو على طول لو إحنا عليه بالفعل. */
    fun main(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainThread.post(block)
    }
}
