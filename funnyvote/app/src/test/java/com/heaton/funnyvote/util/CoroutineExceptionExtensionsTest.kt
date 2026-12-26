package com.heaton.funnyvote.util

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoroutineExceptionExtensionsTest {

    @Test
    fun `catchTyped catches matching exception and emits fallback`() = runTest {
        val result = flow<String> { throw IOException("timeout") }
            .catchTyped<String, IOException> { emit("fallback") }
            .first()

        assertEquals("fallback", result)
    }

    @Test(expected = IllegalStateException::class)
    fun `catchTyped rethrows non-matching exception`() = runTest {
        flow<String> { check(false) { "broken precondition" } }
            .catchTyped<String, IOException> { emit("fallback") }
            .first()
    }

    @Test(expected = AssertionError::class)
    fun `catchTyped rethrows AssertionError`() = runTest {
        flow<String> { throw AssertionError("invariant violated") }
            .catchTyped<String, IOException> { emit("fallback") }
            .first()
    }

    @Test(expected = CancellationException::class)
    fun `catchTyped rethrows upstream CancellationException`() = runTest {
        flow<String> { throw CancellationException("cancelled") }
            .catchTyped<String, Exception> { emit("fallback") }
            .first()
    }

    @Test
    fun `catchExceptions catches IOException and emits fallback`() = runTest {
        val result = flow<String> { throw IOException("network error") }
            .catchExceptions { emit("fallback") }
            .first()

        assertEquals("fallback", result)
    }

    @Test(expected = AssertionError::class)
    fun `catchExceptions rethrows AssertionError`() = runTest {
        flow<String> { throw AssertionError("invariant violated") }
            .catchExceptions { emit("fallback") }
            .first()
    }

    @Test(expected = NotImplementedError::class)
    fun `catchExceptions rethrows NotImplementedError`() = runTest {
        flow<String> { TODO("not implemented") }
            .catchExceptions { emit("fallback") }
            .first()
    }

    @Test(expected = CancellationException::class)
    fun `catchExceptions rethrows upstream CancellationException`() = runTest {
        flow<String> { throw CancellationException("cancelled") }
            .catchExceptions { emit("fallback") }
            .first()
    }

    @Test
    fun `runSuspendCatching returns success on normal block`() {
        val result = runSuspendCatching { "ok" }
        assertTrue(result.isSuccess)
        assertEquals("ok", result.getOrNull())
    }

    @Test
    fun `runSuspendCatching returns failure on IOException`() {
        val result = runSuspendCatching<String> { throw IOException("io fail") }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
    }

    @Test(expected = CancellationException::class)
    fun `runSuspendCatching rethrows CancellationException`() {
        runSuspendCatching<String> { throw CancellationException("cancelled") }
    }

    @Test(expected = AssertionError::class)
    fun `runSuspendCatching rethrows AssertionError`() {
        runSuspendCatching<String> { throw AssertionError("invariant violated") }
    }
}
