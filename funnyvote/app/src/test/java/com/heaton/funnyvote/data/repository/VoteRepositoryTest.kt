package com.heaton.funnyvote.data.repository

import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.data.remote.FunnyVoteApi
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoteRepositoryTest {

    private lateinit var voteDao: VoteDao
    private lateinit var api: FunnyVoteApi
    private lateinit var repository: VoteRepository

    @Before
    fun setUp() {
        voteDao = mockk(relaxed = true)
        api = mockk(relaxed = true)
        repository = VoteRepository(voteDao, api)
    }

    @Test
    fun `submitVote returns failure on RuntimeException`() = runTest {
        coEvery { voteDao.incrementOptionCount(any()) } throws RuntimeException("DB busy")

        val result = repository.submitVote("vote_1", listOf("opt_1"))

        assertTrue(result.isFailure)
        assertEquals("DB busy", result.exceptionOrNull()?.message)
    }

    @Test(expected = CancellationException::class)
    fun `submitVote rethrows CancellationException`() = runTest {
        coEvery { voteDao.incrementOptionCount(any()) } throws CancellationException("cancelled")

        repository.submitVote("vote_1", listOf("opt_1"))
    }

    @Test(expected = AssertionError::class)
    fun `submitVote rethrows AssertionError`() = runTest {
        coEvery { voteDao.incrementOptionCount(any()) } throws AssertionError("invariant violated")

        repository.submitVote("vote_1", listOf("opt_1"))
    }

    @Test(expected = CancellationException::class)
    fun `addNewOption rethrows CancellationException`() = runTest {
        coEvery { voteDao.insertOption(any()) } throws CancellationException("cancelled")

        repository.addNewOption("vote_1", "新選項")
    }

    @Test(expected = AssertionError::class)
    fun `addNewOption rethrows AssertionError`() = runTest {
        coEvery { voteDao.insertOption(any()) } throws AssertionError("invariant violated")

        repository.addNewOption("vote_1", "新選項")
    }

    @Test(expected = CancellationException::class)
    fun `createNewVote rethrows CancellationException`() = runTest {
        coEvery { voteDao.insertVote(any()) } throws CancellationException("cancelled")

        repository.createNewVote(
            title = "標題",
            options = listOf("A", "B"),
            isPrivate = false,
            password = null,
            isMultiChoice = false
        )
    }

    @Test(expected = AssertionError::class)
    fun `createNewVote rethrows AssertionError`() = runTest {
        coEvery { voteDao.insertVote(any()) } throws AssertionError("invariant violated")

        repository.createNewVote(
            title = "標題",
            options = listOf("A", "B"),
            isPrivate = false,
            password = null,
            isMultiChoice = false
        )
    }
}
