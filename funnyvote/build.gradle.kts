// =============================================================================
// [教學 Step 1 & Step 2 - Root Gradle 設定]
// 1. 移除 Dagger Hilt，改用 Kotlin 2.2.0 + Compose Compiler Plugin + Koin 4.1.1
// 2. 宣告 Kotzilla Gradle Plugin (3.0.1)，由 :app 依據本地是否存在 kotzilla.json
//    決定是否啟用雲端編譯期分析與 Compose 自動插樁（無 Key 時自動安全降級）
// =============================================================================
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.test") version "8.7.3" apply false
    id("androidx.baselineprofile") version "1.3.4" apply false
    id("org.jetbrains.kotlin.android") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.0" apply false
    id("com.google.devtools.ksp") version "2.2.0-2.0.2" apply false
    id("io.kotzilla.kotzilla-plugin") version "3.0.1" apply false
}
