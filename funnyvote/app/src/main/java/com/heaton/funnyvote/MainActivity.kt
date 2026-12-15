package com.heaton.funnyvote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.heaton.funnyvote.ui.navigation.FunnyVoteNavGraph
import com.heaton.funnyvote.ui.theme.FunnyVoteTheme

// =============================================================================
// [教學 Step 1 - MainActivity 移除 @AndroidEntryPoint]
//
// [Koin 4.1+ 現代寫法提醒]
// 過去 Koin 3.x / 4.0 需要在根 Composable 外層包一層 `KoinAndroidContext { ... }`。
// 從 Koin 4.1 起，Compose Koin Context 會直接沿用 `Application.onCreate()` 裡的 `startKoin()`，
// `KoinAndroidContext` 已被標記為 deprecated，Activity 完全乾淨、零 DI 框架樣板！
// （在 Compose UI 測試中若需要注入局部 Koin 實例，再於測試側使用 `KoinContext(context = ...)` 即可）
// =============================================================================
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FunnyVoteTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FunnyVoteNavGraph()
                }
            }
        }
    }
}
