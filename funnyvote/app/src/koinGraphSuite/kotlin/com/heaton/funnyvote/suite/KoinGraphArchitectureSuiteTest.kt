package com.heaton.funnyvote.suite

import com.heaton.funnyvote.data.session.VotingSessionTracker
import com.heaton.funnyvote.di.QUALIFIER_BASE_URL
import com.heaton.funnyvote.di.QUALIFIER_NETWORK_TIMEOUT_SEC
import com.heaton.funnyvote.di.appModule
import com.heaton.funnyvote.util.NgramUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.koin.android.test.verify.androidVerify
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters

@OptIn(KoinExperimentalAPI::class)
class KoinGraphArchitectureSuiteTest {

    @Test
    fun `verify entire FunnyVote Koin dependency graph with androidVerify`() {
        appModule.androidVerify(
            injections = injectedParameters(
                definition<VotingSessionTracker>(String::class)
            )
        )
    }

    @Test
    fun `network qualifiers remain distinct`() {
        assertNotEquals(QUALIFIER_BASE_URL.value, QUALIFIER_NETWORK_TIMEOUT_SEC.value)
    }

    @Test
    fun `NgramUtil truncates oversized input for DoW defense`() {
        val oversized = "投票測試".repeat(100) // 400 chars > MAX_INPUT_LENGTH (60)
        val ngrams = NgramUtil.generateBiGrams(oversized)
        assertTrue(ngrams.isNotEmpty())
        assertTrue(ngrams.size <= 59, "Expected <= 59 bi-grams after 60-char truncation, got ${ngrams.size}")
        assertEquals(listOf("午餐", "餐吃", "吃什", "什麼"), NgramUtil.generateBiGrams("午餐吃什麼"))
    }
}
