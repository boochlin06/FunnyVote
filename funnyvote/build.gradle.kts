// =============================================================================
// [教學 Step 1 - Root Gradle 設定]
// 從 Dagger Hilt + Kotlin 1.9 升級至 Koin 4 + Kotlin 2.2 現代工具鏈：
// 1. 移除 com.google.dagger.hilt.android（Koin 不需要 Hilt Gradle Plugin / 編譯期 bytecode 轉換）
// 2. 升級 Kotlin 2.2.0 並啟用官方 Compose Compiler Gradle Plugin (org.jetbrains.kotlin.plugin.compose)
// 3. 保留 KSP 供 Room 2.7.1 使用（Koin DSL 本身零 KSP 依賴，編譯速度顯著提升）
// =============================================================================
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.0" apply false
    id("com.google.devtools.ksp") version "2.2.0-2.0.2" apply false
}
