# Koin 4 + Kotzilla SDK 整合測試完整教學指南

> 本講義對應 `koin-kotzilla-testing` 分支（基於 `modern-android`），以 **FunnyVote** 作為真實專案載體，完整示範如何從 Dagger Hilt 遷移至 **Koin 4.1（純 Constructor DSL）**、接入 **Kotzilla SDK 3.0.1** 可觀測性，並建立**四層整合測試金字塔**（全部 JVM 測試零模擬器一鍵通過，另附真實 Android `androidTest` 實機範例）。

---

## 1. 整體架構與四層整合測試金字塔

```mermaid
flowchart TB
    subgraph Pyramid["Koin + Kotzilla 四層整合測試金字塔"]
        L4["Layer 4: Compose UI + Koin 整合測試\n(KoinComposeUiIntegrationTest + KoinInstrumentedIntegrationTest)\n驗證 Screen -> koinViewModel() -> Room -> UI 重組"]
        L3["Layer 3: Room In-Memory + Koin 端對端資料流\n(KoinRoomEndToEndIntegrationTest)\n100% 真實 Repository + ViewModel + SQLite In-Memory"]
        L2["Layer 2: Koin 容器組裝與 Kotzilla 效能守門員\n(KoinContainerIntegrationTest + KotzillaDiagnosticsIntegrationTest)\nQualifier / declareMock / Custom Scope / 效能預算斷言"]
        L1["Layer 1: DI 依賴圖靜態驗證 (Compile-like Safety)\n(KoinModuleVerificationTest)\nappModule.androidVerify() 毫秒抓出漏註冊依賴"]
    end

    L4 --> L3 --> L2 --> L1

    subgraph Production["正式 Koin 模組切分 (按替換邊界切分)"]
        M1["networkModule\n(OkHttp / Retrofit / FunnyVoteApi)"]
        M2["databaseModule\n(Room AppDatabase / VoteDao / UserDao)"]
        M3["repositoryModule\n(VoteRepository / UserRepository / VotingSessionScope)"]
        M4["viewModelModule\n(Home / VoteDetail / CreateVote / Profile ViewModel)"]
        M5["kotzillaDiagnosticsModule\n(KotzillaDiagnosticConfig / DependencyPerformanceTracker)"]
    end

    subgraph Runtime["Kotzilla SDK 3.0.1 執行期可觀測性"]
        KZ["startKoin { ... analytics() }\n冷啟動 TTID / 慢依賴解析 / 主執行緒阻塞 / Compose 畫面監控"]
    end

    Production --> Runtime
```

### 為什麼這套方案把 Koin 模組拆成 5 份？

這是 Koin 整合測試最重要的設計原則 —— **「按替換邊界切分模組」**：

| 正式模組 | 職責 | 測試時如何替換？ |
| :--- | :--- | :--- |
| `networkModule` | Retrofit、OkHttp、Base URL Qualifier | Layer 2 覆寫 `QUALIFIER_BASE_URL`；Layer 3/4 替換為 `fakeNetworkModule` |
| `databaseModule` | Room 實體磁碟資料庫、DAO | Layer 3/4 整顆替換為 `inMemoryDatabaseModule`（記憶體 SQLite） |
| `repositoryModule` | `singleOf` 註冊 Repository 與 `VOTING_SESSION_SCOPE` | **Layer 3/4 保留 100% 正式程式碼**；Layer 2 示範 `declareMock` 單點替換 |
| `viewModelModule` | `viewModelOf` 註冊 4 個 MVI ViewModel | **Layer 2/3/4 全部保留 100% 正式程式碼** |
| `kotzillaDiagnosticsModule` | Kotzilla 診斷開關與效能預算追蹤 | Layer 2B 動態覆寫開關，模擬並捕捉慢依賴 / 主執行緒阻塞 |

---

## 2. 按 Git Commit 一步步讀懂完整演進

本分支刻意將改動切分為 4 個教學階段 Commit，建議直接執行 `git log --oneline -n 5` 搭配 `git show <commit>` 逐步對照：

1. **Step 1 (`feat(di)`): 工具鏈升級與 Hilt → Koin 4.1 遷移**
   - 升級 Gradle 8.11.1、AGP 8.7.3、Kotlin 2.2.0、Compose Compiler Plugin、Room 2.7.1。
   - 移除 `hilt-android`、`hilt-compiler`、`@HiltAndroidApp`、`@AndroidEntryPoint`、`@HiltViewModel`、`@Inject`。
   - 建立純 Koin Constructor DSL 模組（`singleOf`、`viewModelOf`、`named()`、`scope`、`bind`），並將 `hiltViewModel()` 改為 `koinViewModel()`。
2. **Step 2 (`feat(observability)`): 接入 Kotzilla SDK 3.0.1 與離線降級機制**
   - 導入 `io.kotzilla.kotzilla-plugin:3.0.1` 與 `io.kotzilla:kotzilla-sdk:3.0.1`。
   - 設計「有 `app/kotzilla.json` 才啟用 Gradle Plugin、無 Key 時自動進入離線安全模式」的條件式建置邏輯。
   - 新增 `KotzillaDiagnosticsModule.kt` 效能診斷示範開關與 `DependencyPerformanceTracker`。
3. **Step 3 (`test(koin)`): 建立四層 Koin + Kotzilla 整合測試金字塔**
   - 新增 8 個測試與基礎設施檔案（共新增 18 個 Koin/Kotzilla 整合測試案例，加上既有 15 個單元測試共 33 項全綠）。
   - 並修復了 Layer 4 測試真實揪出的 `VoteDetailViewModel` / `HomeViewModel` Room Flow Collect 競態條件 Bug！
4. **Step 4 (`docs`): 教學講義與 README 導覽**
   - 完成本講義與分支 README 更新。

---

## 3. Hilt vs Koin 4.1 遷移對照速查表

| 場景 | 原本 Dagger Hilt 寫法 | 現在 Koin 4.1 DSL 寫法 |
| :--- | :--- | :--- |
| Application 入口 | `@HiltAndroidApp class App` | `startKoin { androidContext(this@App); modules(appModules) }` |
| Activity 入口 | `@AndroidEntryPoint class MainActivity` | **完全不需要註解或包裝**（Koin 4.1 起 `KoinAndroidContext` 亦已無需手寫） |
| 單例服務 | `@Singleton class Repo @Inject constructor(...)` | `singleOf(::Repo)`（純 Kotlin 類別，零 DI import） |
| ViewModel | `@HiltViewModel class HomeVM @Inject constructor(...)` | `viewModelOf(::HomeVM)`（自動注入 `SavedStateHandle`） |
| Compose 取得 VM | `hiltViewModel(key = voteCode)` | `koinViewModel(key = voteCode)` |
| 同型別區分 | `@Named("base_url")` + `@Provides` | `val QUALIFIER_BASE_URL = named("...")` + `single(QUALIFIER_BASE_URL)` |
| 測試替換依賴 | `@UninstallModules` + `@TestInstallIn` + 重跑 KSP | `KoinTestRule` / `loadKoinModules(fakeModule)` / `declareMock<T>()` |

---

## 4. Kotzilla SDK 3.0.1 接入與串接 Console 步驟

### 4.1 無憑證也能開箱即跑（離線安全模式）

在 `funnyvote/app/build.gradle.kts` 中，我們檢查 `funnyvote/app/kotzilla.json` 是否存在：
- **不存在（預設開源 clone 狀態）**：自動跳過需要 Key 的 Kotzilla Gradle Plugin 任務，設定 `BuildConfig.KOTZILLA_CONFIGURED = false`，但保留 `kotzilla-sdk` 依賴讓所有程式碼與測試 100% 通過。
- **存在（已接入你的 Kotzilla Platform 帳號）**：自動套用 `io.kotzilla.kotzilla-plugin`，啟用 Kotlin 2.2 Compose Instrumentation 與執行期監控，並在 `FunnyVoteApplication` 的 `startKoin {}` 最尾端啟動 `analytics()`。

### 4.2 串接真實 Kotzilla Platform Console 步驟

1. 前往 [Kotzilla Platform](https://cloud.kotzilla.io/) 建立專案（Package Name 填 `com.heaton.funnyvote`）。
2. 下載憑證檔，或複製範本：
   ```bash
   cp funnyvote/app/kotzilla.json.example funnyvote/app/kotzilla.json
   ```
   填入你的 `appId`、`keyId`、`apiKey`（`kotzilla.json` 已列入 `funnyvote/.gitignore`，不會被誤提交）。
3. 編譯安裝至裝置即可開始在 Kotzilla Console 觀看冷啟動（TTID）、依賴解析樹與 Compose 頁面耗時：
   ```bash
   cd funnyvote
   ./gradlew installDebug
   ```
4. **想在 Console 親眼看到「慢依賴 / 主執行緒阻塞」紅燈警示？** 開啟教學診斷開關：
   ```bash
   ./gradlew installDebug -Pkotzilla.diagnosticDemo=true
   ```
5. 離線環境或 CI 想強制停用插件（即使本地有 `kotzilla.json`）：
   ```bash
   ./gradlew testDebugUnitTest -Pkotzilla.disabled=true
   ```

---

## 5. 四層整合測試詳解與執行指令

### 一鍵執行全套驗證（零模擬器）

```bash
cd funnyvote
# 跑完所有既有單元測試 + Layer 1 ~ Layer 4A 共 33 項測試，並打包 Debug APK 與 AndroidTest APK
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest
```

### 各層分開執行指令與教學重點

#### Layer 1：DI 依賴圖靜態驗證
- 檔案：`app/src/test/java/com/heaton/funnyvote/koin/layer1_graph/KoinModuleVerificationTest.kt`
- 指令：
  ```bash
  ./gradlew testDebugUnitTest --tests "com.heaton.funnyvote.koin.layer1_graph.*"
  ```
- 重點：
  - 使用 `appModule.androidVerify(injections = injectedParameters(definition<VotingSessionTracker>(String::class)))`，不放行全域 `String`，精準白名單執行期參數。
  - 包含**反向驗證測試**：故意建一個少註冊 `VoteDao` 的壞模組，斷言 `verify()` 確實拋出 `MissingKoinDefinitionException`。

#### Layer 2：Koin 容器組裝 & Kotzilla 效能守門員
- 檔案：
  - `app/src/test/java/com/heaton/funnyvote/koin/layer2_container/KoinContainerIntegrationTest.kt`
  - `app/src/test/java/com/heaton/funnyvote/koin/layer2_container/KotzillaDiagnosticsIntegrationTest.kt`
- 指令：
  ```bash
  ./gradlew testDebugUnitTest --tests "com.heaton.funnyvote.koin.layer2_container.*"
  ```
- 重點：
  - `KoinTestRule` + `MockProviderRule`（接軌 MockK）+ `declareMock<VoteRepository>()`。
  - 動態覆寫 `QUALIFIER_BASE_URL` 與 `QUALIFIER_NETWORK_TIMEOUT_SEC`，直接斷言 Retrofit / OkHttp 實例參數變更。
  - 完整驗證 `VOTING_SESSION_SCOPE` 的實例共享、跨 Scope 隔離與 `close()` 銷毀重建。
  - 將 Kotzilla 的 **Performance Budget（50ms）與主執行緒解析告警規則**左移成自動化單元測試守門員。

#### Layer 3：Room In-Memory + Koin 真實資料流端對端測試
- 檔案：`app/src/test/java/com/heaton/funnyvote/koin/layer3_room/KoinRoomEndToEndIntegrationTest.kt`
- 指令：
  ```bash
  ./gradlew testDebugUnitTest --tests "com.heaton.funnyvote.koin.layer3_room.*"
  ```
- 重點：
  - **完全不 Mock DAO 與 Repository！** 直接以 `inMemoryDatabaseModule` 抽換 `databaseModule`，搭配 Robolectric 跑真實 SQLite。
  - 驗證跨畫面完整業務流：`CreateVoteViewModel` 建立私密複選投票 → 寫入 Room → `VoteDetailViewModel`（經由 Koin `parametersOf(SavedStateHandle)`）錯密碼擋下 → 正確密碼解鎖 → 複選送出 → 查真實 DAO 確認票數 +1。

#### Layer 4：Jetpack Compose UI + Koin 整合測試（JVM + 實機雙軌）
- 檔案：
  - JVM Robolectric 版：`app/src/test/java/com/heaton/funnyvote/koin/layer4_compose/KoinComposeUiIntegrationTest.kt`
  - Android 實機/模擬器版：`app/src/androidTest/java/com/heaton/funnyvote/koin/KoinInstrumentedIntegrationTest.kt`
- 指令：
  ```bash
  # JVM 版（不需模擬器）
  ./gradlew testDebugUnitTest --tests "com.heaton.funnyvote.koin.layer4_compose.*"

  # 實機 / 模擬器版（需連線裝置）
  ./gradlew connectedDebugAndroidTest
  ```
- 重點：
  - `HomeScreen`、`CreateVoteScreen`、`VoteDetailScreen` 測試全程**不傳入自建 ViewModel**，真實驗證 Composable 預設參數 `koinViewModel()` 與 `koinViewModel(key = voteCode)` 的注入與 UI 重組。

---

## 6. 實戰踩坑手冊（寫完這套方案的真實血淚總結）

1. **踩坑一：`KoinApplicationAlreadyStartedException`（Robolectric 重複啟動）**
   - **原因**：`AndroidManifest.xml` 指定的 `FunnyVoteApplication` 會在每個測試建立時跑 `startKoin()`，與測試自己的 `KoinTestRule` 衝突。
   - **解法**：正式 `FunnyVoteApplication` 加上 `GlobalContext.getOrNull() == null` 保護，並在 Robolectric 測試一律掛 `@Config(application = KoinTestApplication::class)`。
2. **踩坑二：Robolectric `PAUSED` MainLooper 造成 Room Flow 死鎖 Timeout**
   - **原因**：Room 在背景執行緒查詢完後會把 Continuation post 回 Android MainLooper；若測試在主執行緒用 `runBlocking` 死等，MainLooper 永遠沒機會消費佇列。
   - **解法**：Layer 3 掛上 `MainDispatcherRule()`；Layer 4 在 `composeTestRule.waitUntil` 迴圈內呼叫 `ShadowLooper.idleMainLooper()`。
3. **踩坑三：Robolectric 預設虛擬螢幕只有 `320×470dp`**
   - **原因**：小視口會導致 `LazyColumn` 下方的卡片尚未進入畫面就被 Compose 延遲略過，測試會找不到節點。
   - **解法**：加上標準手機視口 `@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", ...)`。
4. **踩坑四：`verify()` 驗證 `SavedStateHandle` 與 `parametersOf` 失敗**
   - **原因**：純 JVM `verify()` 不認識 Android 框架型別，也不會自動猜執行期 `parametersOf` 參數。
   - **解法**：改用 `koin-android-test` 的 `androidVerify()`，並用 `injections = injectedParameters(definition<MyClass>(String::class))` 精準放行特定類別的參數。
5. **真實戰果：Layer 4 整合測試抓出正式程式碼的 Flow Race Condition！**
   - 在撰寫 `VoteDetailScreen` 的 Compose 整合測試時，發現畫面偶發停在「查無此投票資訊」。追查後確認原版 `VoteDetailViewModel.loadVoteDetail()` 與 `HomeViewModel.loadVotes()` 在切換投票/分頁時**沒有取消前一個 `viewModelScope.launch { ... collect }` Job**，導致舊查詢（`"vote_default"` 回傳 `null`）慢半拍覆寫新資料！已透過保存並取消 `loadDetailJob` / `loadVotesJob` 徹底修復。
