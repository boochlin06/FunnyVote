package com.heaton.funnyvote.koin.layer2_container

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.heaton.funnyvote.MainDispatcherRule
import com.heaton.funnyvote.data.local.dao.UserDao
import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.data.local.entity.OptionEntity
import com.heaton.funnyvote.data.local.entity.VoteEntity
import com.heaton.funnyvote.data.local.entity.VoteWithDetails
import com.heaton.funnyvote.data.repository.VoteRepository
import com.heaton.funnyvote.data.session.SessionTracker
import com.heaton.funnyvote.di.QUALIFIER_BASE_URL
import com.heaton.funnyvote.di.QUALIFIER_NETWORK_TIMEOUT_SEC
import com.heaton.funnyvote.di.VOTING_SESSION_SCOPE
import com.heaton.funnyvote.di.networkModule
import com.heaton.funnyvote.di.repositoryModule
import com.heaton.funnyvote.di.viewModelModule
import com.heaton.funnyvote.ui.detail.VoteDetailIntent
import com.heaton.funnyvote.ui.detail.VoteDetailViewModel
import com.heaton.funnyvote.ui.home.HomeIntent
import com.heaton.funnyvote.ui.home.HomeUiEffect
import com.heaton.funnyvote.ui.home.HomeViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.mockkClass
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.KoinTestRule
import org.koin.test.get
import org.koin.test.inject
import org.koin.test.mock.MockProviderRule
import org.koin.test.mock.declareMock
import retrofit2.Retrofit

// =============================================================================
// [整合測試金字塔 - Layer 2A：Koin 容器組裝與進階特性整合測試 (Pure JVM)]
//
// [這層測什麼？]
// 跟傳統單元測試「手動 new ViewModel(mockRepo)」不同，Layer 2 真正啟動一個 Koin 容器，
// 驗證以下 DI 容器級別的整合行為：
//   1. `KoinTestRule` 自動管理 startKoin / stopKoin，確保每個測試獨立隔離。
//   2. `Qualifier` (`named(...)`) 覆寫：切換測試環境的 Base URL 與 Timeout。
//   3. `MockProviderRule` + `declareMock<T>()`：保留整棵 DI 樹，只把單一依賴換成 MockK。
//   4. `loadKoinModules` / `unloadKoinModules`：動態模組熱插拔。
//   5. `Custom Scope` (`VOTING_SESSION_SCOPE`)：驗證作用域實例共享、跨作用域隔離、關閉釋放。
//   6. `SavedStateHandle` 透過 `parametersOf(...)` 注入 `VoteDetailViewModel`。
// =============================================================================
@OptIn(ExperimentalCoroutinesApi::class)
class KoinContainerIntegrationTest : KoinTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /**
     * [教學重點 1 - KoinTestRule]
     * 在每個 @Test 開始前自動執行 startKoin，結束後自動執行 stopKoin。
     * 這裡刻意不載入需要 Android Context 的真實 `databaseModule`，
     * 而是提供一個輕量 Mock DAO 模組，讓整支測試可以在純 JVM 毫秒級跑完！
     */
    @get:Rule
    val koinTestRule = KoinTestRule.create {
        modules(
            networkModule,
            module {
                single<VoteDao> { mockk(relaxed = true) }
                single<UserDao> { mockk(relaxed = true) }
            },
            repositoryModule,
            viewModelModule
        )
    }

    /**
     * [教學重點 2 - MockProviderRule]
     * Koin 本身不綁死 Mockito 或 MockK。透過 `MockProviderRule.create { mockkClass(it) }`，
     * 就能讓 `declareMock<T>()` 在背後自動使用 MockK 建立假物件！
     */
    @get:Rule
    val mockProvider = MockProviderRule.create { clazz ->
        mockkClass(clazz, relaxed = true)
    }

    /**
     * [測試 1] 驗證 Qualifier (`named(...)`) 覆寫機制
     * 透過 `loadKoinModules` 動態覆寫 `QUALIFIER_BASE_URL` 與 `QUALIFIER_NETWORK_TIMEOUT_SEC`，
     * 驗證真實 `NetworkModule` 組裝出來的 `Retrofit` 與 `OkHttpClient` 立刻生效。
     */
    @Test
    fun `overriding network qualifiers updates Retrofit baseUrl and OkHttp timeout`() {
        val testEnvOverrideModule = module {
            single<String>(QUALIFIER_BASE_URL) { "https://staging.funnyvote.test/api/v2/" }
            single<Long>(QUALIFIER_NETWORK_TIMEOUT_SEC) { 15L }
        }

        // Koin 預設 allowOverride = true，後載入的定義會覆寫前面的預設值
        loadKoinModules(testEnvOverrideModule)
        try {
            val retrofit: Retrofit = get()
            val okHttpClient: OkHttpClient = get()

            assertEquals("https://staging.funnyvote.test/api/v2/", retrofit.baseUrl().toString())
            assertEquals(15_000, okHttpClient.connectTimeoutMillis)
            assertEquals(15_000, okHttpClient.readTimeoutMillis)
        } finally {
            // [好習慣] 動態載入的測試覆寫模組，用完記得卸載（雖有 KoinTestRule 兜底，但這是標準示範）
            unloadKoinModules(testEnvOverrideModule)
        }
    }

    /**
     * [測試 2] 使用 `declareMock<VoteRepository>()` 局部替換依賴，測試 Koin 組裝出的 `HomeViewModel`
     *
     * [常見踩坑提醒]
     * 一定要「先呼叫 `declareMock<VoteRepository>()`，再解析 `HomeViewModel`」！
     * 如果反過來先 `get<HomeViewModel>()`，ViewModel 建構子會拿到原本的真實 VoteRepository。
     */
    @Test
    fun `declareMock replaces VoteRepository inside Koin graph for HomeViewModel`() = runTest {
        val fakeVote = VoteWithDetails(
            vote = VoteEntity(voteCode = "koin_001", title = "Koin 整合測試題目", isFavorite = false),
            options = emptyList()
        )

        val mockRepo = declareMock<VoteRepository> {
            coEvery { getVotesByCategory("hot") } returns flowOf(listOf(fakeVote))
            coEvery { toggleFavorite("koin_001", false) } returns Unit
        }

        // 透過 KoinTest 的 by inject() 延遲解析，驗證真實 ViewModelModule 接線正確
        val homeViewModel: HomeViewModel by inject()

        homeViewModel.uiState.test {
            val state = awaitItem()
            assertEquals(1, state.votes.size)
            assertEquals("Koin 整合測試題目", state.votes.first().vote.title)
        }

        homeViewModel.uiEffect.test {
            homeViewModel.handleIntent(HomeIntent.ToggleFavorite("koin_001", false))
            val effect = awaitItem()
            assertTrue(effect is HomeUiEffect.ShowSnackbar)
            assertEquals("已加入收藏", (effect as HomeUiEffect.ShowSnackbar).message)
        }

        coVerify(exactly = 1) { mockRepo.toggleFavorite("koin_001", false) }
    }

    /**
     * [測試 3] 透過 Koin `parametersOf(SavedStateHandle)` 解析 `VoteDetailViewModel`
     *
     * [教學重點]
     * 展示在沒有 Android Activity 的純 JVM 測試中，如何把 `SavedStateHandle` 當作執行期參數
     * 傳給 Koin 的 `viewModelOf(::VoteDetailViewModel)`，驗證路由參數與解鎖邏輯。
     */
    @Test
    fun `VoteDetailViewModel receives SavedStateHandle via Koin parametersOf`() = runTest {
        val secretVote = VoteWithDetails(
            vote = VoteEntity(
                voteCode = "secret_888",
                title = "內部技術選型投票",
                isNeedPassword = true,
                password = "koin-rocks",
                maxOption = 1
            ),
            options = listOf(
                OptionEntity(voteCode = "secret_888", optionCode = "opt_a", title = "Koin + Kotzilla", count = 10)
            )
        )

        declareMock<VoteRepository> {
            coEvery { getVoteDetail("secret_888") } returns flowOf(secretVote)
        }

        val savedStateHandle = SavedStateHandle(mapOf("voteCode" to "secret_888"))
        val detailViewModel: VoteDetailViewModel = get { parametersOf(savedStateHandle) }

        detailViewModel.uiState.test {
            val initial = awaitItem()
            assertEquals("內部技術選型投票", initial.voteWithDetails?.vote?.title)
            assertFalse("私密投票初始應處於鎖定狀態", initial.isUnlocked)
        }

        detailViewModel.handleIntent(VoteDetailIntent.UpdatePasswordInput("koin-rocks"))
        detailViewModel.handleIntent(VoteDetailIntent.UnlockWithPassword)

        assertTrue("輸入正確密碼後應成功解鎖", detailViewModel.uiState.value.isUnlocked)
    }

    /**
     * [測試 4] 驗證 Koin Custom Scope (`VOTING_SESSION_SCOPE`) 的完整生命週期與 Interface Binding
     *
     * 驗證三個核心性質：
     * 1. 同一個 Scope 內兩次取得 `SessionTracker` 會拿到**完全相同的實例**（`assertSame`）。
     * 2. 不同 Scope ID 建立的實例互相隔離（不會發生資料串流污染）。
     * 3. 呼叫 `scope.close()` 銷毀後重建，會產生全新的 `sessionId` 且事件紀錄歸零。
     */
    @Test
    fun `custom Koin scope shares instance within lifecycle and releases on close`() {
        val koin = getKoin()

        // 1. 開啟投票 A 的專屬 Scope
        val scopeA = koin.createScope("session_vote_A", VOTING_SESSION_SCOPE)
        val trackerA1: SessionTracker = scopeA.get { parametersOf("vote_A") }
        trackerA1.recordEvent("enter_detail")

        // 同一個 Scope 再次 get() 應拿到完全相同實例（介面綁定 bind<SessionTracker>() 生效）
        val trackerA2: SessionTracker = scopeA.get { parametersOf("vote_A") }
        assertSame("同一個 Scope 內應共享同一個 SessionTracker 實例", trackerA1, trackerA2)
        assertEquals(listOf("enter_detail"), trackerA2.getEvents())

        // 2. 同時開啟投票 B 的 Scope，兩者互不干擾
        val scopeB = koin.createScope("session_vote_B", VOTING_SESSION_SCOPE)
        val trackerB: SessionTracker = scopeB.get { parametersOf("vote_B") }
        assertNotEquals(trackerA1.sessionId, trackerB.sessionId)
        assertTrue(trackerB.getEvents().isEmpty())

        // 3. 關閉 Scope A 後重新建立，應為全新實例
        val oldSessionId = trackerA1.sessionId
        scopeA.close()
        scopeB.close()

        val recreatedScopeA = koin.createScope("session_vote_A", VOTING_SESSION_SCOPE)
        val trackerANew: SessionTracker = recreatedScopeA.get { parametersOf("vote_A") }
        assertNotEquals("關閉 Scope 後重新開啟應建立新實例", oldSessionId, trackerANew.sessionId)
        assertTrue("新實例不應殘留舊 Session 事件", trackerANew.getEvents().isEmpty())
        recreatedScopeA.close()
    }
}
