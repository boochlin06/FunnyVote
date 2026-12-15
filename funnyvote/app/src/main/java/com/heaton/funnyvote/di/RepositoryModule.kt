package com.heaton.funnyvote.di

import com.heaton.funnyvote.data.repository.UserRepository
import com.heaton.funnyvote.data.repository.VoteRepository
import com.heaton.funnyvote.data.session.SessionTracker
import com.heaton.funnyvote.data.session.VotingSessionTracker
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

// =============================================================================
// [教學 Step 1 - Koin RepositoryModule：Constructor DSL、Interface Binding 與 Scope]
//
// [亮點 1：Koin 4 Constructor DSL (`singleOf(::ClassName)`)]
// 以前 Koin 3 常要手寫：
//   single { VoteRepository(voteDao = get(), api = get()) }
// 一旦建構子增減參數，DI 模組就要跟著改。
// 使用 `singleOf(::VoteRepository)` 後，Koin 會自動對應建構子參數並解析依賴，
// 既保有零 KSP 的編譯速度，又具備跟 Hilt 一樣的自動建構子注入體驗！
//
// [亮點 2：Custom Scope + Parameters (`scope` + `params` + `bind`)]
// 示範當單一投票流程啟動時建立 `VOTING_SESSION_SCOPE`，
// 在該 Scope 存活期間多次取得 `SessionTracker` 都會拿到同一個實例；
// 一旦 `scope.close()`，實例即被釋放，下次再開會得到全新 sessionId。
// =============================================================================
val VOTING_SESSION_SCOPE = named("voting_session_scope")

val repositoryModule = module {
    // Constructor DSL：自動解析 VoteDao 與 FunnyVoteApi
    singleOf(::VoteRepository)

    // Constructor DSL：自動解析 UserDao
    singleOf(::UserRepository)

    // Custom Scope + Runtime Parameter + Interface Binding (bind<SessionTracker>())
    scope(VOTING_SESSION_SCOPE) {
        scoped { (voteCode: String) ->
            VotingSessionTracker(voteCode = voteCode)
        } bind SessionTracker::class
    }
}
