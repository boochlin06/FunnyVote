package com.heaton.funnyvote.koin.layer3_room

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.heaton.funnyvote.MainDispatcherRule
import com.heaton.funnyvote.data.local.AppDatabase
import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.di.repositoryModule
import com.heaton.funnyvote.di.viewModelModule
import com.heaton.funnyvote.koin.support.KoinTestApplication
import com.heaton.funnyvote.koin.support.fakeNetworkModule
import com.heaton.funnyvote.koin.support.inMemoryDatabaseModule
import com.heaton.funnyvote.ui.create.CreateVoteIntent
import com.heaton.funnyvote.ui.create.CreateVoteUiEffect
import com.heaton.funnyvote.ui.create.CreateVoteViewModel
import com.heaton.funnyvote.ui.detail.VoteDetailIntent
import com.heaton.funnyvote.ui.detail.VoteDetailViewModel
import com.heaton.funnyvote.ui.home.HomeIntent
import com.heaton.funnyvote.ui.home.HomeViewModel
import com.heaton.funnyvote.ui.profile.ProfileIntent
import com.heaton.funnyvote.ui.profile.ProfileViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.koin.test.KoinTest
import org.koin.test.get
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// =============================================================================
// [整合測試金字塔 - Layer 3：Koin + Room In-Memory 真實資料流端對端整合測試]
//
// [為什麼這層測試含金量最高？]
// 傳統單元測試把 Repository / DAO 全部 Mock 掉，很容易出現「每個類別單獨看都綠燈，
// 合起來 SQL 查詢條件寫錯、ForeignKey 炸掉、或 Flow 沒觸發重發」的假安全感。
//
// 本層測試透過 Koin 的模組替換能力：
//   - 基礎設施層：把 `databaseModule` 換成 `inMemoryDatabaseModule` (真實 SQLite in-memory)
//                 把 `networkModule` 換成 `fakeNetworkModule` (零外網)
//   - 業務與呈現層：**100% 使用正式的 `repositoryModule` 與 `viewModelModule`**！
// 搭配 Robolectric，不需啟動 Android 模擬器，在 JVM 上即可驗證：
//   ViewModel Intent → Repository → 真實 Room SQLite DAO → Flow 即時回推 → UiState / UiEffect！
// =============================================================================
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = KoinTestApplication::class)
class KoinRoomEndToEndIntegrationTest : KoinTest {

    // [常見踩坑 - Robolectric PAUSED MainLooper 與 Dispatchers.Main 死鎖！]
    // Robolectric 預設使用 PAUSED Looper；若在測試主執行緒呼叫 runBlocking 等待 viewModelScope，
    // viewModelScope 預設派發到 Dispatchers.Main (Android MainLooper) 會被阻塞住無法執行！
    // 掛上 MainDispatcherRule 將 Dispatchers.Main 換成 UnconfinedTestDispatcher，
    // Room 背景執行緒一完成查詢就能立刻恢復 ViewModel 的 Flow 收集，零死鎖且秒速完成。
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun setUp() {
        // [教學重點] 每次測試都建立全新 Koin 容器與全新記憶體 SQLite，確保 100% 測試隔離
        stopKoin()
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(
                inMemoryDatabaseModule,
                fakeNetworkModule,
                repositoryModule,
                viewModelModule
            )
        }
    }

    @After
    fun tearDown() {
        // [常見踩坑] 務必先關閉 Room AppDatabase 再 stopKoin()，避免背景 SQLite 執行緒殘留
        runCatching { get<AppDatabase>().close() }
        stopKoin()
    }

    /**
     * [測試 1] 首頁自動寫入種子資料 → 切換收藏 → 查詢真實 SQLite → 切換「我的收藏」分頁驗證閉環
     */
    @Test
    fun `HomeViewModel seeds real Room database and persists favorite toggle across tabs`() = runBlocking {
        val homeViewModel: HomeViewModel = get()
        val voteDao: VoteDao = get()

        // 1. 等待 Repository 的 onStart { checkAndSeedData() } 完成並透過 Room Flow 回推至 UiState
        val hotState = withTimeout(5_000) {
            homeViewModel.uiState.filter { !it.isLoading && it.votes.isNotEmpty() }.first()
        }
        assertTrue("熱門分頁應載入預設種子投票", hotState.votes.any { it.vote.voteCode == "vote_002" })

        val target = hotState.votes.first { it.vote.voteCode == "vote_002" }
        assertFalse("vote_002 初始應為未收藏", target.vote.isFavorite)

        // 2. 發送收藏意圖，透過真實 VoteRepository → VoteDao 寫入 SQLite
        homeViewModel.handleIntent(HomeIntent.ToggleFavorite(voteCode = "vote_002", currentFavorite = false))

        // 3. 等待真實資料庫更新並回推
        withTimeout(5_000) {
            homeViewModel.uiState.filter { state ->
                state.votes.any { it.vote.voteCode == "vote_002" && it.vote.isFavorite }
            }.first()
        }

        // 4. 直接查 DAO 雙重確認真的落盤於 SQLite，且切換到「我的收藏」分頁能查到它
        val persisted = voteDao.getVoteByCodeOnce("vote_002")
        assertNotNull(persisted)
        assertTrue("SQLite 內的 isFavorite 必須已更新為 true", persisted!!.vote.isFavorite)

        homeViewModel.handleIntent(HomeIntent.SelectTab("favorite"))
        val favState = withTimeout(5_000) {
            homeViewModel.uiState.filter { state ->
                state.selectedTab == "favorite" && state.votes.any { it.vote.voteCode == "vote_002" }
            }.first()
        }
        assertTrue(favState.votes.any { it.vote.voteCode == "vote_002" })
    }

    /**
     * [測試 2] 跨 ViewModel 真實業務流程整合測試：
     * CreateVoteViewModel（建立私密複選投票）→ Room SQLite → VoteDetailViewModel（密碼解鎖 + 投兩票）→ 驗證票數持久化！
     */
    @Test
    fun `creating private multi-choice vote persists to Room and completes voting in VoteDetailViewModel`() = runBlocking {
        val createViewModel: CreateVoteViewModel = get()
        val voteDao: VoteDao = get()

        // Step A：透過 CreateVoteViewModel 建立私密複選投票（3 個選項，密碼 2026）
        createViewModel.handleIntent(CreateVoteIntent.UpdateTitle("團隊框架升級表決"))
        createViewModel.handleIntent(CreateVoteIntent.UpdateOption(0, "Koin 4 + Kotzilla"))
        createViewModel.handleIntent(CreateVoteIntent.UpdateOption(1, "Dagger Hilt"))
        createViewModel.handleIntent(CreateVoteIntent.AddOption)
        createViewModel.handleIntent(CreateVoteIntent.UpdateOption(2, "純手動 DI"))
        createViewModel.handleIntent(CreateVoteIntent.TogglePrivate(true))
        createViewModel.handleIntent(CreateVoteIntent.UpdatePassword("2026"))
        createViewModel.handleIntent(CreateVoteIntent.ToggleMultiChoice(true))
        createViewModel.handleIntent(CreateVoteIntent.Submit)

        // 捕捉導航副作用拿到系統產生的 voteCode
        val navEffect = withTimeout(5_000) {
            createViewModel.uiEffect.filter { it is CreateVoteUiEffect.NavigateToDetail }.first()
        } as CreateVoteUiEffect.NavigateToDetail
        val createdCode = navEffect.voteCode

        // Step B：透過 Koin 注入 SavedStateHandle(voteCode) 建立 VoteDetailViewModel，讀回剛建立的資料庫記錄
        val detailViewModel: VoteDetailViewModel = get {
            parametersOf(SavedStateHandle(mapOf("voteCode" to createdCode)))
        }

        val lockedState = withTimeout(5_000) {
            detailViewModel.uiState.filter { it.voteWithDetails != null }.first()
        }
        assertEquals("團隊框架升級表決", lockedState.voteWithDetails?.vote?.title)
        assertEquals(3, lockedState.voteWithDetails?.options?.size)
        assertFalse("私密投票初始應鎖定", lockedState.isUnlocked)

        // Step C：先輸入錯密碼驗證擋下，再輸入正確密碼 2026 解鎖
        detailViewModel.handleIntent(VoteDetailIntent.UpdatePasswordInput("0000"))
        detailViewModel.handleIntent(VoteDetailIntent.UnlockWithPassword)
        assertFalse(detailViewModel.uiState.value.isUnlocked)
        assertEquals("密碼錯誤，請重新輸入", detailViewModel.uiState.value.passwordError)

        detailViewModel.handleIntent(VoteDetailIntent.UpdatePasswordInput("2026"))
        detailViewModel.handleIntent(VoteDetailIntent.UnlockWithPassword)
        assertTrue("正確密碼應成功解鎖", detailViewModel.uiState.value.isUnlocked)

        // Step D：複選前兩個選項並送出投票
        val options = lockedState.voteWithDetails!!.options
        val firstOptCode = options[0].optionCode
        val secondOptCode = options[1].optionCode

        detailViewModel.handleIntent(VoteDetailIntent.SelectOption(firstOptCode))
        detailViewModel.handleIntent(VoteDetailIntent.SelectOption(secondOptCode))
        detailViewModel.handleIntent(VoteDetailIntent.SubmitVote)

        // Step E：等待 Room Flow 回推已投票狀態，並直接查詢 SQLite 驗證兩個選項都 +1 票
        withTimeout(5_000) {
            detailViewModel.uiState.filter { it.voteWithDetails?.vote?.isVoted == true }.first()
        }

        val updatedVote = voteDao.getVoteByCodeOnce(createdCode)!!
        assertTrue("資料庫應標記為已投票", updatedVote.vote.isVoted)
        assertEquals(1, updatedVote.options.first { it.optionCode == firstOptCode }.count)
        assertEquals(1, updatedVote.options.first { it.optionCode == secondOptCode }.count)
        assertEquals(0, updatedVote.options[2].count)
    }

    /**
     * [測試 3] 雙 Repository 聚合整合測試 (`ProfileViewModel` 同時注入 `UserRepository` + `VoteRepository`)
     */
    @Test
    fun `ProfileViewModel persists user nickname update and aggregates vote statistics from Room`() = runBlocking {
        val profileViewModel: ProfileViewModel = get()

        // 等待自動建立預設使用者與種子資料統計
        val initial = withTimeout(5_000) {
            profileViewModel.uiState.filter { it.user != null && it.totalFavoriteCount > 0 }.first()
        }
        assertEquals("熱血投票員", initial.user?.userName)

        // 修改暱稱並儲存至真實 UserDao
        profileViewModel.handleIntent(ProfileIntent.EditName(true))
        profileViewModel.handleIntent(ProfileIntent.UpdateNameInput("Koin 大師"))
        profileViewModel.handleIntent(ProfileIntent.SaveName)

        val updated = withTimeout(5_000) {
            profileViewModel.uiState.filter { it.user?.userName == "Koin 大師" }.first()
        }
        assertEquals("Koin 大師", updated.user?.userName)
        assertFalse(updated.isEditingName)
    }
}
