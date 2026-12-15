package com.heaton.funnyvote

import android.app.Application
import com.heaton.funnyvote.di.appModules
import io.kotzilla.sdk.analytics.koin.analytics
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.KoinApplication
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

// =============================================================================
// [教學 Step 1 & Step 2 - Application 啟動 Koin + Kotzilla SDK]
//
// [Kotzilla 接入關鍵規則]
// 1. `analytics()`（或由 Kotzilla Gradle Plugin 產生的 `monitoring()`）必須放在
//    `startKoin { ... }` 區塊的「最後一行」（放在 `androidContext` 與 `modules(...)` 之後），
//    才能確保所有模組與定義在啟動瞬間就被 Kotzilla 正確攔截與建立依賴拓撲圖。
// 2. 離線 / 無憑證保護：
//    只有在 `BuildConfig.KOTZILLA_CONFIGURED == true`（代表本地確實存在 `app/kotzilla.json`）
//    時才呼叫 `analytics()`，避免沒有申請 Key 的讀者在執行 App 或跑 Robolectric 測試時閃退。
//
// [常見踩坑 - Robolectric / Instrumentation 整合測試重複 startKoin]
// 透過檢查 `GlobalContext.getOrNull() == null` 與可覆寫的 `initKoin()` / `shouldEnableKotzilla()`，
// 讓測試環境可完全掌控 Koin 容器生命週期而不觸發 `KoinApplicationAlreadyStartedException`。
// =============================================================================
open class FunnyVoteApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            initKoin()
        }
    }

    protected open fun shouldEnableKotzilla(): Boolean {
        return BuildConfig.KOTZILLA_CONFIGURED
    }

    protected open fun initKoin() {
        startKoin {
            // 僅在 Debug 版輸出詳細 DI 日誌，避免 Release 洩漏內部類別名稱與造成 I/O 開銷
            androidLogger(if (BuildConfig.DEBUG) Level.DEBUG else Level.ERROR)
            androidContext(this@FunnyVoteApplication)
            modules(appModules)

            // [教學重點] 務必放在 startKoin 區塊最尾端，避免初始化競態條件
            configureKotzillaIfAvailable()
        }
    }

    /**
     * 條件式啟用 Kotzilla SDK 監控：
     * - 當 `app/kotzilla.json` 存在時，啟用 Kotzilla SDK `analytics()` 收集：
     *   (1) 依賴解析耗時與慢依賴警示
     *   (2) 主執行緒阻塞與冷啟動 (TTID) 指標
     *   (3) Compose Navigation 畫面載入效能與崩潰上下文
     * - 若使用 Kotzilla 3.0+ 且已放入 `app/kotzilla.json`，亦可改呼叫
     *   Gradle Plugin 自動產生的 `io.kotzilla.generated.monitoring()`。
     */
    protected open fun KoinApplication.configureKotzillaIfAvailable() {
        if (shouldEnableKotzilla()) {
            analytics()
        }
    }
}
