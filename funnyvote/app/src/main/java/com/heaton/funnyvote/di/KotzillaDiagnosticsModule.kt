package com.heaton.funnyvote.di

import android.os.Looper
import com.heaton.funnyvote.BuildConfig
import org.koin.dsl.module

// =============================================================================
// [教學 Step 2 - Kotzilla 效能診斷與可觀測性示範模組]
//
// [Kotzilla 在開發與測試中的真正價值是什麼？]
// 寫 Koin DI 最怕兩種「單元測試抓不到，但線上 App 會變卡」的隱形地雷：
//   1. Slow Component Resolution（慢速依賴初始化）：
//      某個 single {} 在建構子裡同步讀 SharedPreferences / 解析 JSON / 建 DB，拖慢冷啟動 (TTID)。
//   2. Main-Thread Resolution Bottleneck（主執行緒阻塞解析）：
//      在 Compose / Activity 主執行緒中同步解析重型依賴，導致掉幀甚至 ANR。
//
// [這個模組提供什麼？]
// 1. `KotzillaDiagnosticConfig`：控制是否開啟「刻意模擬慢依賴」的教學開關（預設關閉，不影響效能）。
//    啟動方式：`./gradlew installDebug -Pkotzilla.diagnosticDemo=true`（或在測試中覆寫此 Config）。
// 2. `DependencyPerformanceTracker`：
//    記錄依賴解析耗時與是否跑在 Main Thread。
//    - 在線上/Debug 搭配 Kotzilla Console (`analytics()` / `monitoring()`) 視覺化追蹤效能樹。
//    - 在本地 CI 測試中，可以直接用它撰寫「DI 效能預算測試 (Performance Budget Test)」，
//      確保沒有人不小心把重型同步邏輯塞進 Koin 模組初始化！
// 3. `SlowStartupDemoComponent`：
//    反模式示範元件，當 `enableSlowResolutionDemo = true` 時刻意模擬耗時初始化，
//    讓開發者在 Kotzilla Console 的 Timeline 與自動化效能測試中直接看到紅燈警示。
// =============================================================================

data class KotzillaDiagnosticConfig(
    val isKotzillaKeyConfigured: Boolean = BuildConfig.KOTZILLA_CONFIGURED,
    val enableSlowResolutionDemo: Boolean = BuildConfig.KOTZILLA_DIAGNOSTIC_DEMO,
    val simulatedDelayMs: Long = 120L,
    val performanceBudgetMs: Long = 50L
)

data class ResolutionMetric(
    val componentName: String,
    val durationMs: Long,
    val resolvedOnMainThread: Boolean
)

class DependencyPerformanceTracker(
    private val mainThreadDetector: () -> Boolean = {
        runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)
    }
) {
    private val _metrics = mutableListOf<ResolutionMetric>()
    val metrics: List<ResolutionMetric> get() = _metrics.toList()

    inline fun <T> measureResolution(
        componentName: String,
        block: () -> T
    ): T {
        val startNs = System.nanoTime()
        val result = block()
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        record(componentName = componentName, durationMs = elapsedMs)
        return result
    }

    fun record(componentName: String, durationMs: Long) {
        _metrics.add(
            ResolutionMetric(
                componentName = componentName,
                durationMs = durationMs,
                resolvedOnMainThread = mainThreadDetector()
            )
        )
    }

    /**
     * 找出超過指定效能預算 (預設 50ms) 的慢依賴元件，
     * 對應 Kotzilla Console 中的「Slow Component Resolution」告警規則。
     */
    fun findSlowComponents(budgetMs: Long): List<ResolutionMetric> {
        return _metrics.filter { it.durationMs > budgetMs }
    }

    fun clear() {
        _metrics.clear()
    }
}

/**
 * [教學反模式示範元件]
 * 預設 `enableSlowResolutionDemo = false` 時為零延遲。
 * 開啟後會刻意阻塞 `simulatedDelayMs` 毫秒，示範：
 * 1. Kotzilla Console 如何自動標記慢速依賴解析與主執行緒瓶頸。
 * 2. 如何改用 Lazy / 背景預熱避免拖慢冷啟動（TTID）。
 */
class SlowStartupDemoComponent(
    private val config: KotzillaDiagnosticConfig,
    private val tracker: DependencyPerformanceTracker
) {
    val isInitializedSlowly: Boolean

    init {
        isInitializedSlowly = tracker.measureResolution("SlowStartupDemoComponent") {
            if (config.enableSlowResolutionDemo && config.simulatedDelayMs > 0L) {
                Thread.sleep(config.simulatedDelayMs)
                true
            } else {
                false
            }
        }
    }
}

val kotzillaDiagnosticsModule = module {
    single { KotzillaDiagnosticConfig() }
    single { DependencyPerformanceTracker() }

    // 刻意不設 createdAtStart = true，示範 Koin 預設 Lazy 解析最佳實踐；
    // 只有真正被解析時才執行建構子並記錄到 DependencyPerformanceTracker 與 Kotzilla。
    single {
        SlowStartupDemoComponent(
            config = get(),
            tracker = get()
        )
    }
}
