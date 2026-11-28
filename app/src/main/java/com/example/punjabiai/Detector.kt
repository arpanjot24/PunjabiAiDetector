package com.example.punjabiai

import kotlin.math.sqrt

data class Result(val score: Int, val reasons: List<String>, val tooShort: Boolean)

object Detector {
    // Formal connectors that AI models overuse in Punjabi.
    private val aiPhrases = listOf(
        "ਇਸ ਤੋਂ ਇਲਾਵਾ", "ਸਿੱਟੇ ਵਜੋਂ", "ਕੁੱਲ ਮਿਲਾ ਕੇ", "ਧਿਆਨ ਦੇਣ ਯੋਗ", "ਸੰਖੇਪ ਵਿੱਚ",
        "ਅੰਤ ਵਿੱਚ", "ਮਹੱਤਵਪੂਰਨ", "ਨਤੀਜੇ ਵਜੋਂ", "ਦੂਜੇ ਪਾਸੇ", "ਇਸ ਲਈ", "ਪਹਿਲਾਂ,", "ਦੂਜਾ,",
        "ਭੂਮਿਕਾ ਨਿਭਾਉਂਦ", "ਯੋਗਦਾਨ ਪਾਉਂਦ", "ਵਿਆਪਕ", "ਪ੍ਰਭਾਵਸ਼ਾਲੀ"
    )
    // Casual words people use but models rarely produce.
    private val humanWords = listOf(
        "ਯਾਰ", "ਓਏ", "ਹਾਂਜੀ", "ਬਾਈ", "ਵੀਰੇ", "ਭਾਜੀ", "ਬੱਲੇ", "ਚੱਕ ਦੇ", "ਹੈਗਾ", "ਹੈਗੀ", "ਆਹ", "ਐਵੇਂ"
    )

    /** The score comes from the trained [model]; the reasons are readable signals shown alongside it. */
    fun analyze(text: String, model: Model): Result {
        val sentences = text.split(Regex("[।?!\\n.]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (sentences.size < 2 || words.size < 30) {
            return Result(0, listOf("ਘੱਟੋ-ਘੱਟ 30 ਸ਼ਬਦ ਲਿਖੋ (need at least 30 words)"), true)
        }
        val reasons = mutableListOf<String>()

        val lens = sentences.map { s -> s.split(Regex("\\s+")).size.toDouble() }
        val mean = lens.average()
        val cv = sqrt(lens.sumOf { (it - mean) * (it - mean) } / lens.size) / mean
        if (cv < 0.35) reasons += "ਵਾਕਾਂ ਦੀ ਲੰਬਾਈ ਬਹੁਤ ਇਕਸਾਰ ਹੈ (very uniform sentence length)"
        else if (cv > 0.6) reasons += "ਵਾਕਾਂ ਦੀ ਲੰਬਾਈ ਵਿੱਚ ਕੁਦਰਤੀ ਫ਼ਰਕ (natural variation in sentence length)"

        val aiHits = aiPhrases.sumOf { p -> Regex(Regex.escape(p)).findAll(text).count() }
        if (aiHits > 0) reasons += "ਰਸਮੀ AI-ਵਰਗੇ ਜੋੜਕ ਸ਼ਬਦ: $aiHits (formal AI-style connectors)"

        val emoji = text.codePoints().filter { it in 0x1F300..0x1FAFF || it in 0x2600..0x27BF }.count()
        if (humanWords.any { text.contains(it) } || emoji > 0) reasons += "ਬੋਲਚਾਲ ਵਾਲੇ ਸ਼ਬਦ/ਇਮੋਜੀ ਮਿਲੇ (casual words or emojis found)"

        val latin = words.count { w -> w.any { it in 'a'..'z' || it in 'A'..'Z' } }
        if (latin * 100.0 / words.size > 10) reasons += "ਅੰਗਰੇਜ਼ੀ ਮਿਲਾਵਟ (English code-mixing)"

        return Result((model.score(text) * 100).toInt().coerceIn(0, 100), reasons, false)
    }
}
