package com.heaton.funnyvote.di

import org.koin.dsl.module

// =============================================================================
// [教學 Step 1 & Step 2 - AppModules 聚合入口]
//
// [為什麼同時提供 `appModule` (使用 includes) 與 `appModules` (List<Module>)？]
// 1. `appModule` 使用 Koin 4 推薦的 `includes(...)` 語法，
//    讓 `appModule.androidVerify()` 只要呼叫一行，就能遞迴掃描整棵依賴樹！
// 2. `appModules` 保留 List 形式，方便在整合測試中做局部替換：
//    例如把 `databaseModule` 抽換為 `inMemoryDatabaseModule`，
//    或把 `kotzillaDiagnosticsModule` 內的 `KotzillaDiagnosticConfig` 覆寫為開啟慢依賴偵測模式。
// =============================================================================
val appModules = listOf(
    networkModule,
    databaseModule,
    repositoryModule,
    viewModelModule,
    kotzillaDiagnosticsModule
)

val appModule = module {
    includes(
        networkModule,
        databaseModule,
        repositoryModule,
        viewModelModule,
        kotzillaDiagnosticsModule
    )
}
