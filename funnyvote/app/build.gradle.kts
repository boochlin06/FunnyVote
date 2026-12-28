import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// =============================================================================
// [教學 Step 2 - App Module Gradle 設定：Koin 4 + Kotzilla 3.0 安全離線降級]
//
// [實戰踩坑：為什麼不直接寫死 id("io.kotzilla.kotzilla-plugin")？]
// Kotzilla Gradle Plugin 在建置期間會讀取 `app/kotzilla.json` 並嘗試產生金鑰資源或上傳建置報告。
// 在開源教學專案 / 尚未申請 Kotzilla Key 的開發者 / 離線 CI 環境中，若沒有 `kotzilla.json`，
// 直接套用插件會造成整份專案無法編譯。
//
// [最佳實踐解法]
// 1. 偵測本地是否存在 `app/kotzilla.json`（且未被 `-Pkotzilla.disabled=true` 手動關閉）。
// 2. 存在時：動態套用 `io.kotzilla.kotzilla-plugin` 啟用完整 Compose Instrumentation 與平台監控。
// 3. 不存在時：安全降級跳過插件任務，但仍保留 `io.kotzilla:kotzilla-sdk` 依賴，
//    確保所有 Kotzilla 相關程式碼與整合測試 100% 可編譯且零網路相依。
// =============================================================================
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

val kotzillaConfigFile = file("kotzilla.json")
val isKotzillaDisabledByProp = project.findProperty("kotzilla.disabled")?.toString()?.toBoolean() == true
val isKotzillaConfigured = kotzillaConfigFile.exists() && !isKotzillaDisabledByProp
val isDiagnosticDemoEnabled = project.findProperty("kotzilla.diagnosticDemo")?.toString()?.toBoolean() == true

if (isKotzillaConfigured) {
    // 僅在本地提供 kotzilla.json 時啟用 Kotzilla Gradle Plugin（含 Kotlin 2.2 Compose Instrumentation）
    apply(plugin = "io.kotzilla.kotzilla-plugin")
    logger.lifecycle("[Kotzilla] 偵測到 app/kotzilla.json，已啟用 Kotzilla Gradle Plugin 與監控插樁。")
} else {
    logger.lifecycle(
        "[Kotzilla] 未偵測到 app/kotzilla.json（或已透過 -Pkotzilla.disabled=true 停用），" +
            "已自動進入離線安全模式。如需串接 Kotzilla Console，請參考 app/kotzilla.json.example。"
    )
}

android {
    namespace = "com.heaton.funnyvote"

    defaultConfig {
        applicationId = "com.heaton.funnyvote"
        versionCode = 15
        versionName = "3.1.0-koin-kotzilla"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // [教學重點] 透過 BuildConfig 讓 App 啟動流程與測試都能清楚感知目前是否具備 Kotzilla 憑證與診斷開關
        buildConfigField("boolean", "KOTZILLA_CONFIGURED", isKotzillaConfigured.toString())
        buildConfigField("boolean", "KOTZILLA_DIAGNOSTIC_DEMO", isDiagnosticDemoEnabled.toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // [教學重點] 啟用 includeAndroidResources = true，讓 Robolectric 能在 JVM 存取 strings/xml 與執行 Compose UI 測試
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
        customSuites {
            create("koinGraphSuite") {
                targetVariants += "debug"
                hostJar {
                    enableAndroidResources = true
                    dependencies {
                        implementation("org.junit.jupiter:junit-jupiter-api:5.14.5")
                        implementation("io.insert-koin:koin-test:4.1.1")
                        implementation("io.insert-koin:koin-android-test:4.1.1")
                    }
                }
                useJunitEngine {
                    includeEngines += "junit-jupiter"
                    enginesDependencies.add("org.junit.jupiter:junit-jupiter-engine:5.14.5")
                    enginesDependencies.add("org.junit.platform:junit-platform-launcher:1.14.5")
                }
                targets {
                    create("default")
                }
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

baselineProfile {
    dexLayoutOptimization = true
    automaticGenerationDuringBuild = false
    saveInSrc = true
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    "baselineProfile"(project(":baselineprofile"))
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")

    // Jetpack Compose
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation 2.8+ (Type-safe Navigation)
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // =========================================================================
    // [教學重點 - Koin 4 依賴注入套件]
    // =========================================================================
    val koinBom = platform("io.insert-koin:koin-bom:4.1.1")
    implementation(koinBom)
    implementation("io.insert-koin:koin-android")
    implementation("io.insert-koin:koin-androidx-compose")
    implementation("io.insert-koin:koin-androidx-compose-navigation")

    // =========================================================================
    // [教學重點 - Kotzilla SDK 3.0.1]
    // 顯式引入 kotzilla-sdk，確保就算本地處於「無 kotzilla.json 的離線模式」，
    // 程式碼裡的 analytics() 接線與相關設定類別依然可以順利編譯並通過單元測試。
    // =========================================================================
    implementation("io.kotzilla:kotzilla-sdk:3.0.1")

    // Room Database (2.8.5 搭配 KSP 2.3.16 與 AGP 9.6 Built-in Kotlin)
    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Retrofit & OkHttp
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // =========================================================================
    // [教學重點 - JVM 單元與整合測試套件 (Layer 1 ~ Layer 4)]
    // =========================================================================
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("io.mockk:mockk:1.13.14")
    testImplementation("app.cash.turbine:turbine:1.2.0")

    // Koin Testing：提供 KoinTest、KoinTestRule、MockProviderRule、verify()、androidVerify()
    testImplementation(koinBom)
    testImplementation("io.insert-koin:koin-test")
    testImplementation("io.insert-koin:koin-test-junit4")
    testImplementation("io.insert-koin:koin-android-test")

    // Robolectric + AndroidX Test + Compose UI Test
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.room:room-testing:$roomVersion")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")

    // =========================================================================
    // [教學重點 - Android Instrumented Test (實機/模擬器範例)]
    // =========================================================================
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(koinBom)
    androidTestImplementation("io.insert-koin:koin-test")
    androidTestImplementation("io.insert-koin:koin-test-junit4")
    androidTestImplementation("io.insert-koin:koin-android-test")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
