package com.heaton.funnyvote

import android.app.Application
import com.heaton.funnyvote.di.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

// =============================================================================
// [教學 Step 1 - Application 啟動 Koin]
//
// [常見踩坑 - Robolectric / Instrumentation 整合測試的重複 startKoin 問題！]
// 在 Robolectric 測試中，每個測試類別都會建立新的 Application 實例並執行 onCreate()，
// 但 Koin 的 `GlobalContext` 是 JVM 全域單例。
// 如果測試裡先透過 `KoinTestRule` 啟動了測試專用 Koin，或是連續執行兩個 Robolectric 測試，
// 直接無條件呼叫 `startKoin {}` 會拋出 `KoinApplicationAlreadyStartedException`！
//
// [解法]
// 1. 在 `onCreate()` 中檢查 `GlobalContext.getOrNull() == null` 再啟動（或提供可覆寫的 `initKoin()`）。
// 2. 在整合測試（Robolectric / androidTest）中也可以透過自訂 TestApplication 或 @Config(application = ...)
//    完全掌控要載入的測試模組。
// =============================================================================
open class FunnyVoteApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            initKoin()
        }
    }

    protected open fun initKoin() {
        startKoin {
            // 僅在 Debug 版輸出詳細 DI 日誌，避免 Release 洩漏內部類別名稱與造成 I/O 開銷
            androidLogger(if (BuildConfig.DEBUG) Level.DEBUG else Level.ERROR)
            androidContext(this@FunnyVoteApplication)
            modules(appModules)
        }
    }
}
