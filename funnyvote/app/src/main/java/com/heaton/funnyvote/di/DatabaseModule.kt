package com.heaton.funnyvote.di

import androidx.room.Room
import com.heaton.funnyvote.data.local.AppDatabase
import com.heaton.funnyvote.data.local.dao.UserDao
import com.heaton.funnyvote.data.local.dao.VoteDao
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

// =============================================================================
// [教學 Step 1 - Koin DatabaseModule]
//
// [Hilt vs Koin 對照]
// 原本 Hilt 寫法：
//   @Module @InstallIn(SingletonComponent::class) object DatabaseModule {
//       @Provides @Singleton fun provideAppDatabase(@ApplicationContext context: Context) ...
//   }
// Koin DSL 寫法：
//   直接用 module { single { ... } }，完全不需註解與編譯期程式碼生成。
//
// [為什麼要獨立成 databaseModule？]
// 這是 Koin 整合測試最重要的設計原則 ——「按替換邊界切分模組」！
// 在 Layer 3 整合測試（Room In-Memory + Koin）時，我們不需要碰 Repository 或 ViewModel，
// 只要在測試中用 `inMemoryDatabaseModule` 整顆覆寫掉這個 `databaseModule`，
// 就能讓整條 ViewModel → Repository → Room DAO 跑在記憶體 SQLite 上！
// =============================================================================
val databaseModule = module {

    // single { ... } 等價於 Hilt 的 @Singleton：整個 App 生命週期內只會建立一次 AppDatabase。
    // androidContext() 會從 startKoin { androidContext(this@FunnyVoteApplication) } 自動取得 Application Context。
    single<AppDatabase> {
        Room.databaseBuilder(
            androidContext(),
            AppDatabase::class.java,
            "funny_vote.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    // DAO 透過 get<AppDatabase>() 從同一個 Koin 容器解析出上面的單例 AppDatabase。
    single<VoteDao> { get<AppDatabase>().voteDao() }

    single<UserDao> { get<AppDatabase>().userDao() }
}
