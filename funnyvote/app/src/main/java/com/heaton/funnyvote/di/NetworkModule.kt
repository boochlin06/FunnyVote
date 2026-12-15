package com.heaton.funnyvote.di

import com.heaton.funnyvote.data.remote.FunnyVoteApi
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.core.qualifier.named
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

// =============================================================================
// [教學 Step 1 - Koin NetworkModule & Qualifier (named)]
//
// [為什麼要把 Base URL 抽成 Qualifier？]
// 在真實專案中，同一個型別（例如 String、OkHttpClient）常會有多個實例。
// 使用 `named(...)` 作為型別安全的 Qualifier 鍵值，可以：
// 1. 避免不同 String 依賴互相衝突（Koin 預設只看型別）。
// 2. 在整合測試中直接覆寫 `single(QUALIFIER_BASE_URL) { mockWebServer.url("/").toString() }`，
//    不用改動 Retrofit 或 OkHttp 的建構程式碼！
// =============================================================================
val QUALIFIER_BASE_URL = named("funny_vote_base_url")
val QUALIFIER_NETWORK_TIMEOUT_SEC = named("funny_vote_network_timeout_sec")

val networkModule = module {

    // 透過 Qualifier 註冊設定值：正式環境使用預設值，測試環境可單獨覆寫
    single<String>(QUALIFIER_BASE_URL) {
        "http://172.16.101.12:18000/client/dynamic/"
    }

    single<Long>(QUALIFIER_NETWORK_TIMEOUT_SEC) { 5L }

    single<OkHttpClient> {
        val timeoutSec = get<Long>(QUALIFIER_NETWORK_TIMEOUT_SEC)
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()
    }

    single<Retrofit> {
        Retrofit.Builder()
            // 使用相同的 Qualifier 取出 baseUrl；若寫錯 Qualifier，Layer 1 verify() 會在單元測試直接抓出來！
            .baseUrl(get<String>(QUALIFIER_BASE_URL))
            .client(get<OkHttpClient>())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    single<FunnyVoteApi> {
        get<Retrofit>().create(FunnyVoteApi::class.java)
    }
}
