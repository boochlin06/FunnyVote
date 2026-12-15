package com.heaton.funnyvote.koin.layer2_container

import com.heaton.funnyvote.BuildConfig
import com.heaton.funnyvote.di.DependencyPerformanceTracker
import com.heaton.funnyvote.di.KotzillaDiagnosticConfig
import com.heaton.funnyvote.di.SlowStartupDemoComponent
import com.heaton.funnyvote.di.kotzillaDiagnosticsModule
import com.heaton.funnyvote.koin.support.testDiagnosticsModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules
import org.koin.test.KoinTest
import org.koin.test.KoinTestRule
import org.koin.test.get

// =============================================================================
// [整合測試金字塔 - Layer 2B：Kotzilla 效能監控規則與離線安全策略測試]
//
// [Kotzilla 雲端觀測 × 本地 CI 防線如何互補？]
// Kotzilla SDK 在 App 執行時透過 `analytics()` / `monitoring()` 收集真實裝置的：
//   - 依賴解析時間（Component Resolution Duration）
//   - 主執行緒解析阻塞（Main-Thread Resolution）
//   - 冷啟動指標（TTID）與 Compose 畫面渲染耗時
//
// 本測試示範如何將同一套效能監控概念（Performance Budget）左移到單元/整合測試層：
//   1. 驗證預設設定符合效能預算（零人為延遲，不觸發慢依賴告警）。
//   2. 驗證開啟「Debug 診斷示範開關」時，能穩定重現慢依賴並被精準捕捉（教學驗證）。
//   3. 驗證主執行緒解析偵測能標記 `resolvedOnMainThread == true`。
//   4. 驗證未配置 `kotzilla.json` 時，專案安全降級為離線模式不影響建置與執行。
// =============================================================================
class KotzillaDiagnosticsIntegrationTest : KoinTest {

    @get:Rule
    val koinTestRule = KoinTestRule.create {
        modules(kotzillaDiagnosticsModule)
    }

    /**
     * [測試 1 - 效能預算守門員 (Performance Budget Gate)]
     * 預設情況下 `enableSlowResolutionDemo = false`，解析元件不應超過 50ms 預算。
     */
    @Test
    fun `default configuration resolves components within Kotzilla performance budget`() {
        val config: KotzillaDiagnosticConfig = get()
        val tracker: DependencyPerformanceTracker = get()

        // 觸發 Lazy 解析 SlowStartupDemoComponent
        val component: SlowStartupDemoComponent = get()

        assertFalse("預設模式不應啟用慢依賴示範開關", component.isInitializedSlowly)
        assertEquals(1, tracker.metrics.size)
        assertTrue(
            "預設解析耗時 (${tracker.metrics.first().durationMs}ms) 應低於預算 ${config.performanceBudgetMs}ms",
            tracker.findSlowComponents(config.performanceBudgetMs).isEmpty()
        )
    }

    /**
     * [測試 2 - 慢依賴診斷開關示範]
     * 透過 Koin 覆寫模組開啟 `enableSlowDemo = true`（模擬 `-Pkotzilla.diagnosticDemo=true`），
     * 驗證超標元件（80ms > 30ms 預算）會被偵測為慢依賴，對應 Kotzilla Console 紅燈告警。
     */
    @Test
    fun `enabling diagnostic demo switch flags slow component resolution exceeding budget`() {
        val slowDemoModule = testDiagnosticsModule(
            enableSlowDemo = true,
            simulatedDelayMs = 80L,
            performanceBudgetMs = 30L,
            isMainThread = false
        )
        loadKoinModules(slowDemoModule)
        try {
            val component: SlowStartupDemoComponent = get()
            val tracker: DependencyPerformanceTracker = get()
            val slowComponents = tracker.findSlowComponents(budgetMs = 30L)

            assertTrue("開啟診斷示範後應確實走慢路徑", component.isInitializedSlowly)
            assertEquals(1, slowComponents.size)
            assertEquals("SlowStartupDemoComponent", slowComponents.first().componentName)
            assertTrue(
                "實際記錄耗時應 >= 70ms，實際：${slowComponents.first().durationMs}ms",
                slowComponents.first().durationMs >= 70L
            )
        } finally {
            unloadKoinModules(slowDemoModule)
        }
    }

    /**
     * [測試 3 - 主執行緒阻塞解析偵測]
     * 模擬在 Android Main Thread 上同步解析重型依賴，驗證追蹤器準確標記 `resolvedOnMainThread = true`。
     * 在真實專案中，這類組件應改採背景預熱或非同步初始化，避免拉長 TTID 與造成 ANR。
     */
    @Test
    fun `main thread resolution is accurately flagged for ANR prevention`() {
        val mainThreadModule = testDiagnosticsModule(
            enableSlowDemo = false,
            isMainThread = true
        )
        loadKoinModules(mainThreadModule)
        try {
            get<SlowStartupDemoComponent>()
            val tracker: DependencyPerformanceTracker = get()

            val metric = tracker.metrics.single()
            assertTrue(
                "在主執行緒解析依賴時應被標記為 resolvedOnMainThread = true",
                metric.resolvedOnMainThread
            )
        } finally {
            unloadKoinModules(mainThreadModule)
        }
    }

    /**
     * [測試 4 - Kotzilla 離線安全降級旗標確認]
     * 確認沒有提交真實 `app/kotzilla.json` 到版控時，診斷設定與 BuildConfig 維持一致。
     */
    @Test
    fun `KotzillaDiagnosticConfig mirrors BuildConfig offline safety flags`() {
        val config: KotzillaDiagnosticConfig = get()
        assertEquals(BuildConfig.KOTZILLA_CONFIGURED, config.isKotzillaKeyConfigured)
        assertEquals(BuildConfig.KOTZILLA_DIAGNOSTIC_DEMO, config.enableSlowResolutionDemo)
    }
}
