// =============================================================================
// [教學 Step 1 - App Module Gradle 設定]
// 重點變更：
// 1. 移除 Dagger Hilt plugin 與 kapt/ksp hilt-compiler
// 2. 導入 Koin 4 BOM（統一管理 koin-android / koin-androidx-compose / koin-test 等版本，避免版本飄移）
// 3. 加入 Robolectric 與 Koin Test 套件，讓四層整合測試金字塔皆可在 JVM 零模擬器快速執行
// =============================================================================
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.heaton.funnyvote"
    // Kotzilla SDK 2.2+/3.x 與最新 AndroidX 套件建議使用 compileSdk 35
    compileSdk = 35

    defaultConfig {
        applicationId = "com.heaton.funnyvote"
        minSdk = 24
        targetSdk = 35
        versionCode = 15
        versionName = "3.1.0-koin-kotzilla"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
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

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")

    // Jetpack Compose (Kotlin 2.2 使用 Compose Compiler Gradle Plugin，不再需要手動指定 kotlinCompilerExtensionVersion)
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
    // 使用 koin-bom 鎖定所有子模組版本一致，避免 koin-core 與 koin-compose 版本衝突
    // =========================================================================
    val koinBom = platform("io.insert-koin:koin-bom:4.1.1")
    implementation(koinBom)
    implementation("io.insert-koin:koin-android")
    implementation("io.insert-koin:koin-androidx-compose")
    implementation("io.insert-koin:koin-androidx-compose-navigation")

    // Room Database (2.7.1 原生支援 Kotlin 2.2 + KSP2)
    val roomVersion = "2.7.1"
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

    // Robolectric + AndroidX Test + Compose UI Test（讓 Layer 3 Room In-Memory 與 Layer 4 Compose UI 在 JVM 秒跑）
    testImplementation("org.robolectric:robolectric:4.14.1")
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
