package com.heaton.funnyvote.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NgramUtilTest {
    @Test
    fun testGenerateBiGrams() {
        val text = "午餐吃什麼"
        val ngrams = NgramUtil.generateBiGrams(text)
        assertEquals(4, ngrams.size)
        assertTrue(ngrams.contains("午餐"))
        assertTrue(ngrams.contains("餐吃"))
        assertTrue(ngrams.contains("吃什"))
        assertTrue(ngrams.contains("什麼"))
    }

    @Test
    fun testShortText() {
        val single = "好"
        assertEquals(listOf("好"), NgramUtil.generateBiGrams(single))

        val empty = ""
        assertTrue(NgramUtil.generateBiGrams(empty).isEmpty())
    }

    @Test
    fun testLongTextTruncationDefense() {
        val longPayload = "資安測試字元長度防禦Payload".repeat(20) // 400+ chars
        val ngrams = NgramUtil.generateBiGrams(longPayload)
        // 截斷至 60 字元最多產生 59 個 Bi-gram，防禦 DoW 與記憶體/索引爆炸
        assertTrue("Bi-gram 數量不可超過 59 個", ngrams.size <= 59)
    }
}
