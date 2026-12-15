package com.heaton.funnyvote.koin.layer1_graph

import com.heaton.funnyvote.data.repository.VoteRepository
import com.heaton.funnyvote.data.session.VotingSessionTracker
import com.heaton.funnyvote.di.QUALIFIER_BASE_URL
import com.heaton.funnyvote.di.QUALIFIER_NETWORK_TIMEOUT_SEC
import com.heaton.funnyvote.di.appModule
import com.heaton.funnyvote.di.networkModule
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koin.android.test.verify.androidVerify
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import org.koin.test.verify.MissingKoinDefinitionException
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

// =============================================================================
// [整合測試金字塔 - Layer 1：DI 依賴圖靜態驗證 (Compile-like Graph Safety)]
//
// [為什麼需要 Layer 1？]
// Koin 最大的爭議點一直是：「它是 Runtime DI，如果漏寫一個 single {}，會不會要等用戶點到某頁才 Crash？」
// 解答就是 Koin 官方與 Kotzilla 主推的 `verify()` / `androidVerify()` API！
// 它會在毫秒級的純 JVM 單元測試中，靜態掃描所有 Module 的建構子與依賴關係：
//   - 不需要啟動 Android 模擬器
//   - 不需要真的實例化 Room Database 或 Retrofit（所以完全不會撞到 Android Framework Stub）
//   - 只要有人在重構時幫 ViewModel 或 Repository 加了新參數卻忘了在 Koin Module 註冊，
//     CI 跑 `./gradlew testDebugUnitTest` 就會在 1 秒內直接紅燈攔截！
//
// [verify() vs androidVerify() 差別]
// - `verify()`：純 Kotlin/JVM 驗證，不認識 `Context`、`Application`、`SavedStateHandle` 等 Android 型別。
// - `androidVerify()`（來自 `koin-android-test`）：自動將常見 Android 框架型別加入白名單，
//   因此像 `DatabaseModule` 的 `androidContext()` 與 `VoteDetailViewModel` 的 `SavedStateHandle` 都能直接通過。
// =============================================================================
@OptIn(KoinExperimentalAPI::class)
class KoinModuleVerificationTest {

    /**
     * [測試 1] 驗證整個 FunnyVote 應用程式的完整依賴樹 (`appModule`)
     *
     * [教學重點 - `injections = injectedParameters(...)`]
     * `VotingSessionTracker` 的建構子需要執行期動態傳入的 `voteCode: String`（透過 `parametersOf(voteCode)`）。
     * 如果不告訴 `androidVerify()` 這個 `String` 是合法的執行期參數，驗證器會保守地回報缺少 String 定義。
     * 我們用 `definition<VotingSessionTracker>(String::class)` 明確白名單宣告，
     * 同時又不會把整個 `String::class` 全域放行（比全域 `extraTypes = listOf(String::class)` 更嚴謹安全！）。
     */
    @Test
    fun `verify entire FunnyVote Koin dependency graph with androidVerify`() {
        appModule.androidVerify(
            injections = injectedParameters(
                definition<VotingSessionTracker>(String::class)
            )
        )
    }

    /**
     * [測試 2] 單獨驗證純 Kotlin 模組 (`networkModule`)
     *
     * [教學重點]
     * 不依賴 Android Context 的模組（如純網路層、Domain UseCase 層）可以直接使用輕量的 `verify()`。
     * 注意 `networkModule` 內使用 `QUALIFIER_BASE_URL` 與 `QUALIFIER_NETWORK_TIMEOUT_SEC` 提供 String / Long，
     * 這裡透過 `extraTypes` 明確列出底層基礎型別。
     */
    @Test
    fun `verify standalone networkModule without Android framework types`() {
        networkModule.verify(
            extraTypes = listOf(
                String::class,
                Long::class
            )
        )
    }

    /**
     * [測試 3 - 反向教學驗證] 故意建立一個「漏掉依賴」的壞模組，證明 verify() 真的抓得到錯！
     *
     * [為什麼要寫負面測試？]
     * 很多團隊寫完 `verify()` 會懷疑：「這行是不是什麼都沒做就綠燈了？」
     * 這裡我們故意只註冊 `VoteRepository`（它需要 `VoteDao` 與 `FunnyVoteApi`），卻故意不註冊 `VoteDao`，
     * 驗證 `verify()` 確實會精準拋出 `MissingKoinDefinitionException` 並指出缺少 `VoteDao`。
     */
    @Test
    fun `verify catches missing dependency definition before runtime crash`() {
        val brokenModule = module {
            // 刻意漏掉 VoteDao 與 FunnyVoteApi 的註冊
            singleOf(::VoteRepository)
        }

        val exception = assertThrows(MissingKoinDefinitionException::class.java) {
            brokenModule.verify()
        }

        // 確認錯誤訊息明確指出缺少的型別，開發者一眼就能定位
        assertTrue(
            "預期錯誤訊息應指出缺少 VoteDao 或 FunnyVoteApi，實際為：${exception.message}",
            exception.message.orEmpty().contains("VoteDao") ||
                exception.message.orEmpty().contains("FunnyVoteApi")
        )
    }

    /**
     * [測試 4] 確認 Qualifier 常數具有獨立識別名稱，不會互相碰撞
     */
    @Test
    fun `network qualifiers have distinct keys`() {
        assertTrue(QUALIFIER_BASE_URL.value != QUALIFIER_NETWORK_TIMEOUT_SEC.value)
    }
}
