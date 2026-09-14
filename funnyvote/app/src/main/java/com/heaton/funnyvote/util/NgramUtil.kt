package com.heaton.funnyvote.util

object NgramUtil {
    private const val MAX_INPUT_LENGTH = 60

    /**
     * 將輸入字串切詞為 Bi-gram 陣列，供 Firestore whereArrayContains 模糊比對查詢。
     * 例如：「午餐吃什麼」-> ["午餐", "餐吃", "吃什", "什麼"]
     *
     * 資安加固：強制截斷上限為 60 字元，防止超長 Payload 造成 Bi-gram 陣列與記憶體爆炸、
     * 並阻斷對 Firestore 20,000 索引上限與 1MB 單文檔體積的 DoW 帳單攻擊。
     */
    fun generateBiGrams(text: String): List<String> {
        val clean = text.trim().take(MAX_INPUT_LENGTH)
        if (clean.length < 2) return if (clean.isEmpty()) emptyList() else listOf(clean)
        val ngrams = mutableSetOf<String>()
        for (i in 0 until clean.length - 1) {
            ngrams.add(clean.substring(i, i + 2).lowercase())
        }
        return ngrams.toList()
    }
}
