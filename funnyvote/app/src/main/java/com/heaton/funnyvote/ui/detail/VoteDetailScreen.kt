package com.heaton.funnyvote.ui.detail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel

@Composable
fun VoteDetailScreen(
    voteCode: String,
    // [教學註解] Koin 原生支援 key 參數，確保切換不同 voteCode 時會取得獨立的 ViewModel 實例
    viewModel: VoteDetailViewModel = koinViewModel(key = voteCode),
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)
    val lastVoteCode = remember { arrayOfNulls<String>(1) }

    SideEffect {
        if (lastVoteCode[0] != voteCode) {
            lastVoteCode[0] = voteCode
            viewModel.handleIntent(VoteDetailIntent.InitWithVoteCode(voteCode))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is VoteDetailUiEffect.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
                is VoteDetailUiEffect.NavigateBack -> {
                    currentOnNavigateBack()
                }
            }
        }
    }

    VoteDetailScreenContent(
        uiState = uiState,
        onIntent = viewModel::handleIntent,
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState
    )
}
