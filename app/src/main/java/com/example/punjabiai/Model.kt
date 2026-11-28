package com.example.punjabiai

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * On-device logistic-regression classifier trained by tools/train.py.
 * Feature extraction must stay identical to train.py (same hash, n-grams, normalisation).
 */
class Model(bytes: ByteArray) {
    private val dim: Int
    private val scale: Float
    private val bias: Float
    private val weights: ByteArray

    init {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        dim = buf.int; scale = buf.float; bias = buf.float
        require(bytes.size == 12 + dim) { "model.bin is corrupt: expected ${12 + dim} bytes, got ${bytes.size}" }
        weights = bytes.copyOfRange(12, bytes.size)
    }

    /** Probability (0..1) that [text] was written by AI. */
    fun score(text: String): Double {
        val counts = HashMap<Int, Int>()
        fun add(cps: IntArray, from: Int, to: Int) {
            var h = 0x811C9DC5.toInt()
            for (i in from until to) { h = h xor cps[i]; h *= 0x01000193 }
            val k = (h.toLong() and 0xFFFFFFFFL).rem(dim).toInt()
            counts[k] = (counts[k] ?: 0) + 1
        }
        fun addKey(s: String) { val c = s.codePoints().toArray(); add(c, 0, c.size) }

        val words = splitWords(MARKUP.replace(text, " "))
        for (w in words) {
            val c = " $w ".codePoints().toArray()
            for (n in 1..4) for (i in 0..c.size - n) add(c, i, i + n)
        }
        for (w in words) addKey("\u0002$w")
        for (i in 0 until words.size - 1) addKey(words[i] + "\u0001" + words[i + 1])

        var z = bias.toDouble()
        if (counts.isNotEmpty()) {
            val norm = sqrt(counts.values.sumOf { ln(1.0 + it).let { v -> v * v } })
            for ((k, c) in counts) z += weights[k] * scale * (ln(1.0 + c) / norm)
        }
        return 1 / (1 + exp(-z))
    }

    private companion object {
        val MARKUP = Regex("[#*|`_>~]")

        // Same as Python's str.split(). No regex: Android's regex engine rejects the (?U) flag and crashed the app.
        fun splitWords(s: String): List<String> {
            val out = ArrayList<String>()
            val cur = StringBuilder()
            for (c in s) {
                if (Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085') {
                    if (cur.isNotEmpty()) { out += cur.toString(); cur.setLength(0) }
                } else cur.append(c)
            }
            if (cur.isNotEmpty()) out += cur.toString()
            return out
        }
    }
}
