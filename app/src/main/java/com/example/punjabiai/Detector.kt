package com.example.punjabiai

import kotlin.math.sqrt

data class Result(val score: Int, val reasons: List<String>, val tooShort: Boolean)

// shortcut: hand-tuned heuristics, not a trained model; replace with an on-device classifier (TFLite) once you have labelled Punjabi data.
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

    fun analyze(text: String): Result {
        val sentences = text.split(Regex("[।?!\\n.]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (sentences.size < 3 || words.size < 30) {
            return Result(0, listOf("ਘੱਟੋ-ਘੱਟ 3 ਵਾਕ / 30 ਸ਼ਬਦ ਲਿਖੋ (need at least 3 sentences, 30 words)"), true)
        }
        var score = 50.0
        val reasons = mutableListOf<String>()

        // 1. Burstiness: humans vary sentence length a lot; AI is uniform.
        val lens = sentences.map { s -> s.split(Regex("\\s+")).size.toDouble() }
        val mean = lens.average()
        val cv = sqrt(lens.sumOf { (it - mean) * (it - mean) } / lens.size) / mean
        if (cv < 0.35) { score += 15; reasons += "ਵਾਕਾਂ ਦੀ ਲੰਬਾਈ ਬਹੁਤ ਇਕਸਾਰ ਹੈ (very uniform sentence length)" }
        else if (cv > 0.6) { score -= 15; reasons += "ਵਾਕਾਂ ਦੀ ਲੰਬਾਈ ਵਿੱਚ ਕੁਦਰਤੀ ਫ਼ਰਕ (natural variation in sentence length)" }

        // 2. Formal AI connectors, normalised per 100 words.
        val aiHits = aiPhrases.sumOf { p -> Regex(Regex.escape(p)).findAll(text).count() }
        val aiRate = aiHits * 100.0 / words.size
        if (aiRate > 1.5) { score += 20; reasons += "ਰਸਮੀ AI-ਵਰਗੇ ਜੋੜਕ ਸ਼ਬਦ ਵੱਧ ($aiHits) (many formal AI-style connectors)" }
        else if (aiHits > 0) { score += 7; reasons += "ਕੁਝ ਰਸਮੀ ਜੋੜਕ ਸ਼ਬਦ ($aiHits)" }

        // 3. Casual / slang words and emojis point to a human.
        val humanHits = humanWords.count { text.contains(it) }
        val emoji = text.codePoints().filter { it in 0x1F300..0x1FAFF || it in 0x2600..0x27BF }.count()
        if (humanHits + emoji > 0) {
            score -= 10.0 * minOf(humanHits + emoji, 3)
            reasons += "ਬੋਲਚਾਲ ਵਾਲੇ ਸ਼ਬਦ/ਇਮੋਜੀ ਮਿਲੇ (casual words or emojis found)"
        }

        // 4. Roman/English code-mixing is typical of real Punjabi writing.
        val latin = words.count { w -> w.any { it in 'a'..'z' || it in 'A'..'Z' } }
        if (latin * 100.0 / words.size > 10) { score -= 10; reasons += "ਅੰਗਰੇਜ਼ੀ ਮਿਲਾਵਟ (English code-mixing)" }

        // 5. Low repetition of exact words = polished vocabulary.
        val ttr = words.map { it.trim('।', ',', '?', '!', '.') }.toSet().size.toDouble() / words.size
        if (ttr > 0.75) { score += 8; reasons += "ਸ਼ਬਦਾਵਲੀ ਬਹੁਤ ਸਾਫ਼-ਸੁਥਰੀ (very polished vocabulary)" }

        // 6. Structured list formatting.
        if (Regex("(?m)^\\s*([0-9੦-੯]+[.)]|[-•*])\\s").findAll(text).count() >= 2) {
            score += 10; reasons += "ਸੂਚੀ ਵਾਲਾ ਢਾਂਚਾ (list-style structure)"
        }
        return Result(score.coerceIn(0.0, 100.0).toInt(), reasons, false)
    }
}
