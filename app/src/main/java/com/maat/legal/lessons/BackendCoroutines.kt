package com.maat.legal.lessons

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * الأساس اللي الباك إند بيشتغل عليه: دوال `suspend` بترجّع `Result`، واستماع بـ`Flow`.
 * The foundation the backend works on: `suspend` functions that return a `Result`, and watching
 * through a `Flow`.
 */

/**
 * بيحوّل اللي بيحصل جوه دالة الباك إند لـ`Result`: أي استثناء بيبقى فشل بيتعرض على الشاشة، مش كراش
 * بيطلع من الكوروتين. `CancellationException` بترجع تتقذف زي ما هي، عشان إلغاء الاستماع أو خروج
 * الشاشة ميتحولش لفشل بيتعرض للمستخدم.
 *
 * `Throwable` مش `Exception`: `Error` زي نفاد الذاكرة أو امتلا الستاك كان بيتحول لفشل وبيتعرض على
 * الشاشة قبل التحويل، ولو طلع من `viewModelScope.launch` من غير `CoroutineExceptionHandler` بيروح
 * للـuncaught handler ويعمل كراش. التطبيق مايقعش في إيد المستخدم، فاللي بيطلع من الدالة بيفضل `Result`.
 *
 * Turns what happens inside a backend function into a `Result`: any exception becomes a failure the
 * screen shows, not a crash out of the coroutine. `CancellationException` is rethrown as it is, so
 * cancelling a watch or leaving a screen never turns into a failure shown to the user.
 *
 * `Throwable`, not `Exception`: an `Error` such as running out of memory or a full stack used to become
 * a failure the screen showed, and coming out of `viewModelScope.launch` with no
 * `CoroutineExceptionHandler` it reaches the uncaught handler and crashes. The app never falls over in
 * the user's hand, so whatever leaves this function stays a `Result`.
 */
internal suspend fun <T> resultOf(block: suspend () -> Result<T>): Result<T> = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    Result.failure(error)
}

/**
 * `Task` بتاعة فايربيس في صورة `suspend`: الفشل بيرجع قيمة في `Result` زي أي فشل تاني، مش استثناء
 * بيتقذف في نص الشغل.
 *
 * A Firebase `Task` as a `suspend` call: a failure comes back as a value inside the `Result` like any
 * other failure, never as an exception thrown in the middle of the work.
 */
internal suspend fun <T> Task<T>.awaitResult(): Result<T> = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val answer = if (task.isSuccessful) Result.success(task.result)
        else Result.failure<T>(task.exception ?: IllegalStateException("failed"))
        cont.resumeWith(Result.success(answer))
    }
}

/** نفس اللي فوق للنداء اللي مالهاش نتيجة مقروءة، زي `set`. / The same for a call with no value to read, like `set`. */
internal suspend fun Task<*>.awaitDone(): Result<Unit> = awaitResult().map { Unit }

/** فشل واضح للدالة اللي مش متنفذة. / A clear failure for a call an implementation does not make. */
internal fun <T> noBackendResult(): Result<T> = Result.failure(UnsupportedOperationException(BackendBase.NO_BACKEND))

/** فشل واضح لما فايربيس نفسه مش جاهز. / A clear failure when Firebase itself is not ready. */
internal fun noDatabase(): Result<Nothing> = Result.failure(IllegalStateException("no db"))
