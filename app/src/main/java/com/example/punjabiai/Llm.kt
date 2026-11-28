package com.example.punjabiai

import android.content.Context

/** Optional on-device LLM scorer (Pro edition only). All calls except isReady block; run them off the UI thread. */
interface Llm {
    val downloadLabel: String
    fun isReady(ctx: Context): Boolean
    /** Downloads and verifies the model; reports progress text. Throws on failure. */
    fun download(ctx: Context, progress: (String) -> Unit)
    /** Probability (0..1) that [text] is AI-written, or null if the model can't score it. */
    fun probability(ctx: Context, text: String): Double?
}
