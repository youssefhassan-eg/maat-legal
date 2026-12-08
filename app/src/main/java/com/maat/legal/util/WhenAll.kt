package com.maat.legal.util

import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException

/**
 * يسأل السحابة على كذا قائمة في نفس الوقت، ويرجّع نتيجة كل واحدة، نجحت أو فشلت، بعد ما كلهم يخلصوا.
 * Asks the cloud for several lists at the same time, and hands back every result, success or
 * failure, only after all of them have finished.
 */
object WhenAll {
    /** يبدأ طلب واحد ويرجّع مستقبله. / Starts one call and returns its future. */
    fun <T> start(call: ((Result<T>) -> Unit) -> Unit): CompletableFuture<Result<T>> {
        val f = CompletableFuture<Result<T>>()
        try {
            call { r -> f.complete(r) }
        } catch (e: Throwable) {
            f.complete(Result.failure(e))
        }
        return f
    }

    /** يكمل لما كلهم يخلصوا، نجحوا أو فشلوا. / Completes once every future is done, failed or not. */
    fun allOf(vararg fs: CompletableFuture<*>): CompletableFuture<Unit> =
        CompletableFuture.allOf(*fs).handle { _, _ -> Unit }

    /** نتيجة مهمة واحدة بعد ما الكل يخلص؛ الفشل بيرجع فشل، مش استثناء. */
    fun <T> resultOf(f: CompletableFuture<Result<T>>): Result<T> = try {
        f.getNow(Result.failure(IllegalStateException("NOT_DONE")))
    } catch (e: Throwable) {
        Result.failure((e as? CompletionException)?.cause ?: e)
    }
}
