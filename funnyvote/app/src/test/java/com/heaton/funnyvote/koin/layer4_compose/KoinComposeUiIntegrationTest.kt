package com.heaton.funnyvote.koin.layer4_compose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.heaton.funnyvote.data.local.AppDatabase
import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.di.repositoryModule
import com.heaton.funnyvote.di.viewModelModule
import com.heaton.funnyvote.koin.support.KoinTestApplication
import com.heaton.funnyvote.koin.support.fakeNetworkModule
import com.heaton.funnyvote.koin.support.inMemoryDatabaseModule
import com.heaton.funnyvote.ui.create.CreateVoteScreen
import com.heaton.funnyvote.ui.detail.VoteDetailScreen
import com.heaton.funnyvote.ui.home.HomeScreen
import com.heaton.funnyvote.ui.theme.FunnyVoteTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.test.KoinTest
import org.koin.test.get
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

// =============================================================================
// [整合測試金字塔 - Layer 4A：Jetpack Compose UI + Koin 4 整合測試 (Robolectric JVM)]
//
// [為什麼能在純 JVM 跑完整的 Compose + Koin + Room UI 整合測試？]
// 1. 每個 Screen 的參數預設都是 `viewModel = koinViewModel()`。
// 2. 測試透過 `KoinTestApplication` 避免重複啟動，在 `@Before` 注入：
//      inMemoryDatabaseModule + fakeNetworkModule + repositoryModule + viewModelModule
// 3. 在 `composeTestRule.setContent { HomeScreen(...) }` 時，完全不手動傳遞 ViewModel，
//    直接讓 Compose 走真實的 `koinViewModel()` 路徑解析 ViewModel！
// 4. 透過 Robolectric 驅動 Compose UI Tree，一條 `./gradlew testDebugUnitTest` 指令
//    就能在無模擬器的 CI 環境裡驗證：UI 互動 → koinViewModel() → Repository → Room → 畫面重組！
// =============================================================================
// [常見踩坑 - Robolectric 預設螢幕高度僅 320x470dp！]
// 如果不指定 `qualifiers = "w411dp-h891dp-xxhdpi"`（標準 Pixel 手機尺寸），
// LazyColumn 在小視口下可能只會 Compose 最上面的 Carousel 或標題卡，下方項目尚未進入視口而導致找不到節點。
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = KoinTestApplication::class)
class KoinComposeUiIntegrationTest : KoinTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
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
        runCatching { get<AppDatabase>().close() }
        stopKoin()
    }

    /**
     * [常見踩坑 - Robolectric + Room + Compose 非同步等待工具]
     * 當 Room 在背景執行緒完成 SQL 查詢後，結果會透過 Android MainLooper 回傳給 Compose / ViewModel。
     * 在 Robolectric 的 PAUSED Looper 模式下，於 `waitUntil` 輪詢期間主動呼叫
     * `ShadowLooper.idleMainLooper()`，即可把排隊的 MainLooper 任務即時消化並觸發 Compose 重組。
     */
    private fun waitForUi(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMillis) {
            ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS)
            condition()
        }
    }

    /**
     * [UI 整合測試 1] HomeScreen 經由 koinViewModel() 載入 Room 種子資料並驗證分頁切換與搜尋互動
     */
    @Test
    fun `HomeScreen resolves HomeViewModel via Koin and updates list on tab switch and search`() {
        composeTestRule.setContent {
            FunnyVoteTheme {
                // 不傳入 viewModel 參數，刻意驗證預設值 `koinViewModel()` 的真實注入流程！
                HomeScreen(
                    onNavigateToDetail = {},
                    onNavigateToCreate = {},
                    onNavigateToProfile = {},
                    onNavigateToAbout = {},
                    onNavigateToTutorial = {}
                )
            }
        }

        // 等待 Room 非同步 seed 完成並渲染至畫面（熱門排行包含 vote_001）
        waitForUi {
            composeTestRule
                .onAllNodesWithText("2026 年 Android 開發最推薦的架構是什麼？", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // 切換到「最新上架」分頁，驗證 UI 連動重新查詢 Room 並顯示最新投票 vote_003
        composeTestRule.onNodeWithText("最新上架").performClick()
        waitForUi {
            composeTestRule
                .onAllNodesWithText("週末程式黑客松最佳主題投票", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // 點擊搜尋按鈕，輸入關鍵字驗證即時過濾出 vote_004
        composeTestRule.onNodeWithContentDescription("搜尋").performClick()
        composeTestRule.onNodeWithText("搜尋投票標題...").performTextInput("Kotlin")
        waitForUi {
            composeTestRule
                .onAllNodesWithText("你平常最常使用的 Kotlin 異步機制？", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    /**
     * [UI 整合測試 2] CreateVoteScreen 經由 koinViewModel() 驗證表單檢核錯誤與成功建立投票入庫
     */
    @Test
    fun `CreateVoteScreen validates empty input then persists new vote into Room via Koin`() {
        var navigatedBack = false

        composeTestRule.setContent {
            FunnyVoteTheme {
                CreateVoteScreen(
                    onNavigateBack = { navigatedBack = true }
                )
            }
        }

        // 1. 空白表單直接點擊「立即發起投票」，應觸發 ViewModel 檢核並顯示錯誤文字
        composeTestRule.onNodeWithText("立即發起投票").performScrollTo().performClick()
        composeTestRule.onNodeWithText("投票標題不能為空！").assertIsDisplayed()

        // 2. 填入有效標題與兩個選項後再次送出
        composeTestRule.onNodeWithText("請輸入吸引人的投票標題...").performTextInput("下季技術分享主題")
        composeTestRule.onNodeWithText("選項 1").performTextInput("Koin 4 實戰")
        composeTestRule.onNodeWithText("選項 2").performTextInput("Kotzilla 監控")
        composeTestRule.onNodeWithText("立即發起投票").performScrollTo().performClick()

        // 3. 等待建立成功觸發 onNavigateBack，並檢查 Room 資料庫真的有這筆投票
        waitForUi { navigatedBack }
        assertTrue("成功建立投票後應觸發返回首頁回呼", navigatedBack)

        val voteDao: VoteDao = get()
        val foundInDb = runBlocking {
            voteDao.searchVotes("下季技術分享主題").first()
        }
        assertTrue(
            "新建立的投票應存在於 Room 資料庫中",
            foundInDb.any { it.vote.title == "下季技術分享主題" }
        )
    }

    /**
     * [UI 整合測試 3] VoteDetailScreen 經由 koinViewModel(key = voteCode) 完成選項點擊與送出投票
     */
    @Test
    fun `VoteDetailScreen resolves keyed ViewModel via Koin and submits vote to Room`() {
        // 先透過 HomeScreen 種子機制確保資料庫有 vote_001，這裡直接走 Repository 預熱更簡潔
        val voteDao: VoteDao = get()
        runBlocking {
            com.heaton.funnyvote.data.remote.MockVoteDataSource.getInitialSeedData().forEach { item ->
                voteDao.insertVote(item.vote)
                voteDao.insertOptions(item.options)
            }
        }

        composeTestRule.setContent {
            FunnyVoteTheme {
                VoteDetailScreen(
                    voteCode = "vote_001",
                    onNavigateBack = {}
                )
            }
        }

        // 等待 VoteDetailViewModel 讀取 vote_001 並渲染選項
        waitForUi {
            composeTestRule
                .onAllNodesWithText("MVI + Jetpack Compose")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // 點選第一個選項，確認底部送出按鈕文字更新為 (1/1) 並送出
        composeTestRule.onNodeWithText("MVI + Jetpack Compose").performClick()
        composeTestRule.onNode(hasText("確認送出投票 (1/1)")).assertIsDisplayed().performClick()

        // 驗證資料庫已將 vote_001 標記為已投票，且選項票數從 89 增加為 90
        waitForUi {
            runBlocking {
                val updated = voteDao.getVoteByCodeOnce("vote_001")
                updated?.vote?.isVoted == true &&
                    updated.options.first { it.optionCode == "opt_101" }.count == 90
            }
        }
    }
}
