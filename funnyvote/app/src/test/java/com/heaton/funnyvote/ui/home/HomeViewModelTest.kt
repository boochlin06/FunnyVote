package com.heaton.funnyvote.ui.home

import app.cash.turbine.test
import com.heaton.funnyvote.MainDispatcherRule
import com.heaton.funnyvote.data.local.entity.VoteEntity
import com.heaton.funnyvote.data.local.entity.VoteWithDetails
import com.heaton.funnyvote.data.repository.VoteRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository: VoteRepository = mockk(relaxed = true)
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        val testVotes = listOf(
            VoteWithDetails(
                vote = VoteEntity(voteCode = "code1", title = "測試投票1", isFavorite = false),
                options = emptyList()
            )
        )
        coEvery { repository.getVotesByCategory(any()) } returns flowOf(testVotes)
        viewModel = HomeViewModel(repository)
    }

    @Test
    fun `initial state loads votes successfully`() = runTest {
        viewModel.uiState.test {
            val state = awaitItem()
            assertEquals("hot", state.selectedTab)
            assertEquals(1, state.votes.size)
            assertEquals("測試投票1", state.votes.first().vote.title)
        }
    }

    @Test
    fun `intent SelectTab updates selectedTab and reloads votes`() = runTest {
        viewModel.handleIntent(HomeIntent.SelectTab("new"))
        viewModel.uiState.test {
            val state = awaitItem()
            assertEquals("new", state.selectedTab)
        }
    }

    @Test
    fun `intent ToggleFavorite calls repository and emits effect`() = runTest {
        viewModel.uiEffect.test {
            viewModel.handleIntent(HomeIntent.ToggleFavorite("code1", false))
            val effect = awaitItem()
            assert(effect is HomeUiEffect.ShowSnackbar)
            assertEquals("已加入收藏", (effect as HomeUiEffect.ShowSnackbar).message)
        }
        coVerify { repository.toggleFavorite("code1", false) }
    }

    @Test
    fun `intent UpdateSearchQuery debounces rapid typing to a single repository call`() = runTest {
        val searchVotes = listOf(
            VoteWithDetails(
                vote = VoteEntity(voteCode = "code_k", title = "Kotlin 協程調查", isFavorite = false),
                options = emptyList()
            )
        )
        coEvery { repository.searchVotes(any()) } returns flowOf(searchVotes)

        viewModel.handleIntent(HomeIntent.UpdateSearchQuery("K"))
        advanceTimeBy(100)
        viewModel.handleIntent(HomeIntent.UpdateSearchQuery("Ko"))
        advanceTimeBy(100)
        viewModel.handleIntent(HomeIntent.UpdateSearchQuery("Kotlin"))

        advanceTimeBy(249)
        runCurrent()
        coVerify(exactly = 0) { repository.searchVotes(any()) }

        advanceTimeBy(1)
        runCurrent()
        coVerify(exactly = 1) { repository.searchVotes("Kotlin") }
        coVerify(exactly = 0) { repository.searchVotes("K") }
        coVerify(exactly = 0) { repository.searchVotes("Ko") }
        assertEquals("Kotlin 協程調查", viewModel.uiState.value.votes.first().vote.title)
    }

    @Test
    fun `loadVotes surfaces RuntimeException message in uiState`() = runTest {
        coEvery { repository.getVotesByCategory("new") } returns flow {
            throw RuntimeException("DB read failed")
        }

        viewModel.handleIntent(HomeIntent.SelectTab("new"))

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("DB read failed", viewModel.uiState.value.message)
    }

    @Test
    fun `loadVotes does not swallow AssertionError into uiState`() {
        coEvery { repository.getVotesByCategory("new") } returns flow {
            throw AssertionError("broken invariant")
        }

        val error = assertThrows(AssertionError::class.java) {
            runTest {
                viewModel.handleIntent(HomeIntent.SelectTab("new"))
            }
        }

        assertEquals("broken invariant", error.message)
        assertNull(viewModel.uiState.value.message)
    }
}
