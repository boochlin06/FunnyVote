package com.heaton.funnyvote.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch

inline fun <T, reified E : Exception> Flow<T>.catchTyped(
    noinline action: suspend FlowCollector<T>.(E) -> Unit
): Flow<T> = catch { cause ->
    if (cause is CancellationException) throw cause
    if (cause is E) {
        action(cause)
    } else {
        throw cause
    }
}

fun <T> Flow<T>.catchExceptions(
    action: suspend FlowCollector<T>.(Exception) -> Unit
): Flow<T> = catch { cause ->
    if (cause is CancellationException || cause is Error) throw cause
    if (cause is Exception) {
        action(cause)
    } else {
        throw cause
    }
}

inline fun <R> runSuspendCatching(block: () -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
