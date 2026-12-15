package com.heaton.funnyvote.koin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.heaton.funnyvote.data.local.AppDatabase
import com.heaton.funnyvote.data.local.dao.UserDao
import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.ui.home.HomeScreen
import com.heaton.funnyvote.ui.theme.FunnyVoteTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.get

// =============================================================================
// [整合測試金字塔 - Layer 4B：Android Instrumentation 實機/模擬器 Koin 整合測試範例]
//
// [這支測試跟 Layer 4A (Robolectric) 有什麼不同？]
// - Layer 4A 跑在 JVM，適合日常開發與 CI 每次 Push 秒速執行。
// - Layer 4B (`androidTest/`) 跑在真實 Android ART Runtime（實機或模擬器）上：
//   App 會透過 `FunnyVoteApplication.onCreate()` 完整走完真實的 `startKoin()` 與 Kotzilla 啟動流程，
//   測試再透過 `loadKoinModules(instrumentedInMemoryDbModule)` 在執行期熱插拔覆寫 Room 為記憶體資料庫，
//   驗證真實 ART 環境下的 Compose 繪製、Koin 注入與分頁切換！
//
// [執行指令（需連線實機或啟動模擬器）]
//   ./gradlew connectedDebugAndroidTest
// =============================================================================
@RunWith(AndroidJUnit4::class)
class KoinInstrumentedIntegrationTest : KoinTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * 實機測試專用覆寫模組：
     * 利用 Koin 允許後載入覆寫（override）的特性，在不改動 `FunnyVoteApplication` 的前提下，
     * 臨時將 AppDatabase 換成記憶體版本，避免污染實機上已安裝的本地資料庫。
     */
    private val instrumentedInMemoryDbModule = module {
        single<AppDatabase> {
            Room.inMemoryDatabaseBuilder(
                androidContext(),
                AppDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
        }
        single<VoteDao> { get<AppDatabase>().voteDao() }
        single<UserDao> { get<AppDatabase>().userDao() }
    }

    @Before
    fun setUp() {
        loadKoinModules(instrumentedInMemoryDbModule)
    }

    @After
    fun tearDown() {
        runCatching { get<AppDatabase>().close() }
        unloadKoinModules(instrumentedInMemoryDbModule)
    }

    @Test
    fun homeScreen_onRealAndroidRuntime_rendersKoinInjectedVotesAndSwitchesTabs() {
        composeTestRule.setContent {
            FunnyVoteTheme {
                HomeScreen(
                    onNavigateToDetail = {},
                    onNavigateToCreate = {},
                    onNavigateToProfile = {},
                    onNavigateToAbout = {},
                    onNavigateToTutorial = {}
                )
            }
        }

        // 驗證頂部標題與種子資料正常顯示
        composeTestRule.onNodeWithText("FunnyVote").assertIsDisplayed()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule
                .onAllNodesWithText("2026 年 Android 開發最推薦的架構是什麼？", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // 切換分頁至「我的收藏」並確認已收藏的種子項目存在
        composeTestRule.onNodeWithText("我的收藏").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule
                .onAllNodesWithText("你平常最常使用的 Kotlin 異步機制？", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }
}
