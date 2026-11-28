package com.example.punjabiai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DetectorTest {
    private val model = Model(File("src/main/assets/model.bin").readBytes())

    private val ai = """
        ਪੰਜਾਬ ਦੀ ਖੇਤੀਬਾੜੀ ਰਾਜ ਦੀ ਆਰਥਿਕਤਾ ਵਿੱਚ ਇੱਕ ਮਹੱਤਵਪੂਰਨ ਭੂਮਿਕਾ ਨਿਭਾਉਂਦੀ ਹੈ।
        ਇਸ ਤੋਂ ਇਲਾਵਾ, ਇਹ ਲੱਖਾਂ ਲੋਕਾਂ ਨੂੰ ਰੁਜ਼ਗਾਰ ਦੇਣ ਵਿੱਚ ਵਿਆਪਕ ਯੋਗਦਾਨ ਪਾਉਂਦੀ ਹੈ।
        ਦੂਜੇ ਪਾਸੇ, ਪਾਣੀ ਦੀ ਘਾਟ ਇੱਕ ਗੰਭੀਰ ਚੁਣੌਤੀ ਬਣ ਕੇ ਸਾਹਮਣੇ ਆ ਰਹੀ ਹੈ।
        ਨਤੀਜੇ ਵਜੋਂ, ਕਿਸਾਨਾਂ ਨੂੰ ਨਵੀਆਂ ਅਤੇ ਪ੍ਰਭਾਵਸ਼ਾਲੀ ਤਕਨੀਕਾਂ ਅਪਣਾਉਣ ਦੀ ਲੋੜ ਹੈ।
        ਸਿੱਟੇ ਵਜੋਂ, ਟਿਕਾਊ ਖੇਤੀ ਪੰਜਾਬ ਦੇ ਭਵਿੱਖ ਲਈ ਬਹੁਤ ਜ਼ਰੂਰੀ ਅਤੇ ਲਾਭਦਾਇਕ ਹੈ।
    """.trimIndent()

    private val human = """
        ਓਏ ਯਾਰ ਕੱਲ੍ਹ ਮੈਂ ਖੇਤ ਗਿਆ ਸੀ 😂
        ਬਾਈ ਪਾਣੀ ਤਾਂ ਹੈ ਹੀ ਨਹੀਂ ਸੀ, ਮੋਟਰ ਫੇਰ ਖਰਾਬ ਹੋ ਗਈ, ਬਾਪੂ ਜੀ ਬਹੁਤ ਗੁੱਸੇ ਹੋਏ ਤੇ ਕਹਿੰਦੇ ਹੁਣ ਆਪੇ ਠੀਕ ਕਰਾ ਕੇ ਲਿਆ।
        ਐਵੇਂ ਸਾਰਾ ਦਿਨ ਖਰਾਬ।
        ਫੇਰ ਮਿਸਤਰੀ ਆਇਆ ਤੇ ਕਹਿੰਦਾ ਕੱਲ੍ਹ ਨੂੰ ਆਊਂ, ਮੈਂ ਕਿਹਾ ਚੱਲ ਠੀਕ ਆ bro, ਹੋਰ ਕੀ ਕਰੀਏ ਹੁਣ ਇਸ ਗਰਮੀ ਵਿੱਚ।
        ਬੱਲੇ!
    """.trimIndent()

    @Test fun aiTextScoresHigh() = assertTrue(Detector.analyze(ai, model).score >= 65)
    @Test fun humanTextScoresLow() = assertTrue(Detector.analyze(human, model).score <= 35)
    @Test fun shortTextRejected() = assertTrue(Detector.analyze("ਸਤ ਸ੍ਰੀ ਅਕਾਲ", model).tooShort)

    // Expected values computed by tools/train.py's features() on the same model: Kotlin must match Python.
    @Test fun matchesPythonFeatures() {
        assertEquals(0.6692273901364882, model.score("ਪੰਜਾਬ ਦੀ ਖੇਤੀਬਾੜੀ ਰਾਜ ਦੀ ਆਰਥਿਕਤਾ ਵਿੱਚ ਇੱਕ **ਮਹੱਤਵਪੂਰਨ** ਭੂਮਿਕਾ ਨਿਭਾਉਂਦੀ ਹੈ।"), 1e-4)
        assertEquals(0.45264420494524005, model.score("ਓਏ ਯਾਰ ਕੱਲ੍ਹ ਮੈਂ ਖੇਤ ਗਿਆ ਸੀ 😂 ok bro"), 1e-4)
        assertEquals(0.01765779166614839, model.score(""), 1e-4)
        assertEquals(0.04308181835024605, model.score("ਸਤਿ ਸ੍ਰੀ\tਅਕਾਲ\n\nਜੀ  ਕਿਵੇਂ ਹੋ"), 1e-4)
    }
}
