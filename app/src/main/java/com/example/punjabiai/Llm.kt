package com.example.punjabiai

import android.content.Context

/** Optional on-device LLM scorer (Pro edition only). download/probability block; run them off the UI thread. */
interface Llm {
    val downloadLabel: String
    fun isReady(ctx: Context): Boolean
    /** True while a download runs (it outlives the screen, so a re-created screen must not start a second one). */
    val downloading: Boolean
    /** Receives percent 0..100, then -1 while verifying. Set by whichever screen is showing. */
    var progressListener: ((Int) -> Unit)?
    /** Downloads and verifies the model; does nothing if a download is already running. Throws on failure. */
    fun download(ctx: Context)
    /** Probability (0..1) that [text] is AI-written, or null if the model can't score it. */
    fun probability(ctx: Context, text: String): Double?
}
