package com.heaton.funnyvote.koin.support

import android.app.Application

// =============================================================================
// [教學基礎設施 - Robolectric 專用的空 Application]
//
// [為什麼整合測試一定要配一個空的 KoinTestApplication？]
// 在 Robolectric 測試中，預設會執行 AndroidManifest.xml 裡宣告的 `FunnyVoteApplication`，
// 它會在 `onCreate()` 自動執行 `startKoin { modules(appModules) }`（載入真實 Room 與正式模組）。
//
// 這樣會造成兩個問題：
// 1. 測試裡再用 `KoinTestRule` 或 `startKoin` 載入 `inMemoryDatabaseModule` 時，
//    會撞上已經啟動的 GlobalContext。
// 2. 即使檢查 `GlobalContext.getOrNull() == null`，測試也會拿錯正式的磁碟資料庫！
//
// [最佳實踐解法]
// 在 Robolectric 測試類別上標記：
//   @Config(sdk = [34], application = KoinTestApplication::class)
// 讓 Application 本身保持空白，把 Koin 的啟動與卸載 100% 交給測試內的 `KoinTestRule` 控制，
// 每個 @Test 方法開始前乾淨啟動、結束後自動 `stopKoin()`，徹底杜絕測試間狀態污染！
// =============================================================================
class KoinTestApplication : Application()
