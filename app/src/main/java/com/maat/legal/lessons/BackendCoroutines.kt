package com.maat.legal.lessons

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * الأساس اللي الباك إند بيشتغل عليه: دوال `suspend` بترجّع `Result`، واستماع بـ`Flow`، وجسور للشكل
 * القديم اللي بياخد `done`، عشان الشاشات اللي لسه ما اتحولتش تفضل شغالة.
 *
 * The foundation the backend works on: `suspend` functions that return a `Result`, watching through a
 * `Flow`, and bridges to the old shape that takes `done`, so the screens that have not moved yet keep
 * working.
 *
 * المنطق كله في الشكل الجديد. الشكل القديم بقى جسر بس: بياخد `done` ويسلّمه نتيجة الشكل الجديد، أو
 * بيحوّل اللي بيوصل من الشكل القديم لـ`Flow`. الجسر بيتشال لما كل شاشة تتحول لوحدها.
 *
 * All the logic lives in the new shape. The old shape is only a bridge now: it takes `done` and hands
 * it the new shape's answer, or turns what the old shape pushes into a `Flow`. The bridge goes when
 * each screen moves.
 */

/**
 * بيحوّل اللي بيحصل جوه دالة الباك إند لـ`Result`: أي استثناء بيبقى فشل بيتعرض على الشاشة، مش كراش
 * بيطلع من الكوروتين. `CancellationException` بترجع تتقذف زي ما هي، عشان إلغاء الاستماع أو خروج
 * الشاشة ميتحولش لفشل بيتعرض للمستخدم.
 *
 * `Throwable` مش `Exception`: `Error` زي نفاد الذاكرة أو امتلا الستاك كان بيتحول لفشل وبيتعرض على
 * الشاشة قبل التحويل، ولو طلع من `scope.launch` من غير `CoroutineExceptionHandler` بيروح للـuncaught
 * handler ويعمل كراش. التطبيق مايقعش في إيد المستخدم، فاللي بيطلع من الدالة بيفضل `Result`.
 *
 * Turns what happens inside a backend function into a `Result`: any exception becomes a failure the
 * screen shows, not a crash out of the coroutine. `CancellationException` is rethrown as it is, so
 * cancelling a watch or leaving a screen never turns into a failure shown to the user.
 *
 * `Throwable`, not `Exception`: an `Error` such as running out of memory or a full stack used to become
 * a failure the screen showed, and coming out of `scope.launch` with no `CoroutineExceptionHandler` it
 * reaches the uncaught handler and crashes. The app never falls over in the user's hand, so whatever
 * leaves this function stays a `Result`.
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

/** فشل واضح لما فايربيس نفسه مش جاهز. / A clear failure when Firebase itself is not ready. */
internal fun noDatabase(): Result<Nothing> = Result.failure(IllegalStateException("no db"))

/**
 * الافتراضي اللي بيخلّي الشكل الجديد يشتغل مع تنفيذ لسه بيعمل الشكل القديم بس: بينادي الدالة اللي
 * بتاخد `done` ويستنى نتيجتها. التنفيذ اللي بقى بالشكل الجديد بيعمل الدالة دي لوحده، فمابيوصلش هنا.
 *
 * The default that makes the new shape work with an implementation still on the old shape alone: it
 * calls the function that takes `done` and waits for its answer. An implementation that moved to the
 * new shape overrides it, so it never reaches here.
 */
internal suspend fun <T> suspendAnswer(call: ((Result<T>) -> Unit) -> Unit): Result<T> =
    suspendCancellableCoroutine { cont -> call { answer -> cont.resumeWith(Result.success(answer)) } }

/**
 * نفس اللي فوق للاستماع: بيحوّل دالة بتاخد `onData` وبترجّع دالة بتوقف الاستماع لـ`Flow`، والـFlow
 * بيسيب المستمع لما اللي بيجمعه يتلغي.
 *
 * The same for watching: turns a function that takes `onData` and returns a stop function into a
 * `Flow`, and the flow detaches the listener when whoever collects it is cancelled.
 */
internal fun <T> watchOf(call: ((Result<T>) -> Unit) -> (() -> Unit)): Flow<Result<T>> = callbackFlow {
    val stop = call { answer -> trySend(answer) }
    awaitClose { stop() }
}

/**
 * الجسر في الاتجاه التاني: تنفيذ بقى بالشكل الجديد، ولسه بيقدّم الشكل القديم للشاشات. بيشتغل على
 * المين ثريد، وده نفس الخيط اللي فايربيس بيرجّع عليه ردوده، فالشاشة مابتحسّش بفرق.
 *
 * The bridge in the other direction: an implementation that moved to the new shape and still offers
 * the old one to the screens. It runs on the main thread, the same thread Firebase answers on, so a
 * screen notices no difference.
 */
internal object BackendBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** بينادي دالة `suspend` من الشكل القديم، وبيسلّم نتيجتها زي ما هي. */
    fun <T> call(done: (Result<T>) -> Unit, block: suspend () -> Result<T>) {
        scope.launch { done(resultOf(block)) }
    }

    /**
     * بيستمع لـ`Flow` وبيسلّم كل انبعاثة للشكل القديم، وبيرجّع الدالة اللي بتوقف الاستماع — نفس
     * الدالة اللي الشاشات بتستدعيها، فإلغاء الاستماع بيفضل شغال زي ما كان.
     *
     * Collects a `Flow` and hands every emission to the old shape, returning the function that stops
     * the watch — the one the screens already call, so stopping a watch keeps working as it did.
     */
    fun <T> watch(onData: (Result<T>) -> Unit, source: Flow<Result<T>>): () -> Unit {
        val job = scope.launch {
            source.collect { onData(it) }
        }
        return { job.cancel() }
    }
}
