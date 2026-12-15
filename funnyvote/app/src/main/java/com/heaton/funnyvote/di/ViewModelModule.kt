package com.heaton.funnyvote.di

import com.heaton.funnyvote.ui.create.CreateVoteViewModel
import com.heaton.funnyvote.ui.detail.VoteDetailViewModel
import com.heaton.funnyvote.ui.home.HomeViewModel
import com.heaton.funnyvote.ui.profile.ProfileViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

// =============================================================================
// [教學 Step 1 - Koin ViewModelModule]
//
// [Hilt vs Koin 對照]
// 原本每個 ViewModel 都要加 @HiltViewModel 與 @Inject constructor(...)，
// 改用 Koin 後，ViewModel 變成完全純粹的 Kotlin 類別（零 DI 框架 import！）。
//
// [常見踩坑 - SavedStateHandle]
// `VoteDetailViewModel` 的建構子同時接收 `VoteRepository` 與 `SavedStateHandle`。
// Koin 的 `viewModelOf(::VoteDetailViewModel)` 會自動從 AndroidX CreationExtras
// 注入 SavedStateHandle，完全不需要手寫 `get()` 或特別標記！
// 但在 Layer 1 靜態驗證時請記得用 `androidVerify()`（而不是純 JVM `verify()`），
// 否則 verify() 會抱怨找不到 SavedStateHandle 的定義。
// =============================================================================
val viewModelModule = module {
    viewModelOf(::HomeViewModel)
    viewModelOf(::VoteDetailViewModel)
    viewModelOf(::CreateVoteViewModel)
    viewModelOf(::ProfileViewModel)
}
