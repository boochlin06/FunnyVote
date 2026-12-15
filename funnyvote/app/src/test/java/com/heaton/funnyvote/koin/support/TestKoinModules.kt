package com.heaton.funnyvote.koin.support

import androidx.room.Room
import com.heaton.funnyvote.data.local.AppDatabase
import com.heaton.funnyvote.data.local.dao.UserDao
import com.heaton.funnyvote.data.local.dao.VoteDao
import com.heaton.funnyvote.data.remote.FunnyVoteApi
import com.heaton.funnyvote.di.DependencyPerformanceTracker
import com.heaton.funnyvote.di.KotzillaDiagnosticConfig
import com.heaton.funnyvote.di.SlowStartupDemoComponent
import io.mockk.mockk
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

// =============================================================================
// [教學基礎設施 - 可替換的測試專用 Koin Modules]
//
// [核心教學觀念：為什麼 Koin 特別適合做整合測試？]
// 與 Dagger/Hilt 需要 `@UninstallModules` + `@TestInstallIn` + 重新跑 KSP 編譯不同，
// Koin 的 Module 就是純粹的 Kotlin 變數。
// 只要在正式程式碼裡把「基礎設施（Database / Network）」與「業務邏輯（Repository / ViewModel）」
// 切分成獨立 Module，測試時就能像換樂高積木一樣，只替換底層的 DB/API，
// 保留 100% 真實的 Repository、ViewModel 與 Compose UI 一起跑端對端整合測試！
// =============================================================================

/**
 * 記憶體版 Room Database 模組（取代正式 `databaseModule`）：
 * - 使用 `inMemoryDatabaseBuilder`：資料全存於記憶體，測試結束即自動清空，不污染磁碟。
 * - 加上 `allowMainThreadQueries()`：方便在同步測試與 Robolectric 環境直接驗證 DAO 狀態。
 */
val inMemoryDatabaseModule = module {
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

/**
 * 離線安全網路模組（取代正式 `networkModule`）：
 * - 使用 relaxed MockK 取代真實 Retrofit HTTP 介面，確保測試完全不碰外網、零 flaky。
 */
val fakeNetworkModule = module {
    single<FunnyVoteApi> { mockk(relaxed = true) }
}

/**
 * 可控的 Kotzilla 效能診斷測試模組：
 * - 讓測試可精準控制「是否開啟慢依賴模擬」、「模擬延遲毫秒數」與「是否模擬在 Main Thread 解析」。
 */
fun testDiagnosticsModule(
    enableSlowDemo: Boolean = false,
    simulatedDelayMs: Long = 120L,
    performanceBudgetMs: Long = 50L,
    isMainThread: Boolean = false
): Module = module {
    single {
        KotzillaDiagnosticConfig(
            isKotzillaKeyConfigured = false,
            enableSlowResolutionDemo = enableSlowDemo,
            simulatedDelayMs = simulatedDelayMs,
            performanceBudgetMs = performanceBudgetMs
        )
    }
    single {
        DependencyPerformanceTracker(
            mainThreadDetector = { isMainThread }
        )
    }
    single {
        SlowStartupDemoComponent(
            config = get(),
            tracker = get()
        )
    }
}
