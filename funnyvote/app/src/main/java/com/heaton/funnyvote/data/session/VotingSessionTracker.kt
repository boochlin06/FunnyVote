package com.heaton.funnyvote.data.session

import java.util.UUID

// =============================================================================
// [教學元件 - Koin Scope 生命週期示範類別]
//
// [為什麼新增這個小元件？]
// 在 DI 教學中，只會 single (全應用單例) 與 factory (每次新建) 還不夠。
// 真實 App 常有「介於兩者之間」的生命週期，例如：
//   - 使用者登入 Session（登出就銷毀）
//   - 結帳流程 / 單次投票作答流程（離開畫面就銷毀）
// 這個 `VotingSessionTracker` 專用來示範 Koin `scope(named(...))` 的生命週期管理，
// 並在 Layer 2 整合測試中驗證同一個 Scope 內共享實例、關閉 Scope 後重新建立實例的行為。
// =============================================================================
interface SessionTracker {
    val sessionId: String
    fun recordEvent(event: String)
    fun getEvents(): List<String>
}

class VotingSessionTracker(
    val voteCode: String
) : SessionTracker {
    override val sessionId: String = "session_${voteCode}_${UUID.randomUUID().toString().take(8)}"
    private val events = mutableListOf<String>()

    override fun recordEvent(event: String) {
        events.add(event)
    }

    override fun getEvents(): List<String> = events.toList()
}
