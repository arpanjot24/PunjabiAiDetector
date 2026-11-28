package com.example.punjabiai

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Check for updates first, so a broken release can always be replaced by a fixed one.
        Updater.check(this)
        // Never let a model problem stop the app from opening; show the error instead.
        val model = try { Model(assets.open("model.bin").use { it.readBytes() }) } catch (e: Throwable) { null }
        val llm = Edition.llm
        val pad = (16 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = "ਇੱਥੇ ਪੰਜਾਬੀ ਲਿਖਤ ਪੇਸਟ ਕਰੋ…"
            minLines = 8
            gravity = Gravity.TOP
        }
        val result = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, 0) }
        val llmStatus = TextView(this).apply { setPadding(0, pad / 2, 0, 0) }
        val download = Button(this).apply { text = llm?.downloadLabel }
        fun refreshLlm() {
            val ready = llm != null && llm.isReady(this)
            download.visibility = if (llm != null && !ready) View.VISIBLE else View.GONE
            llmStatus.visibility = if (llm != null) View.VISIBLE else View.GONE
            if (ready) llmStatus.text = "✓ ਵੱਡਾ AI ਮਾਡਲ ਤਿਆਰ ਹੈ (Large AI model ready)"
        }
        download.setOnClickListener {
            download.isEnabled = false
            Thread {
                val err = try { llm!!.download(this) { p -> runOnUiThread { llmStatus.text = p } }; null } catch (e: Throwable) { e.message ?: e.toString() }
                runOnUiThread { download.isEnabled = true; refreshLlm(); if (err != null) llmStatus.text = "✗ $err" }
            }.start()
        }
        val button = Button(this)
        button.text = "ਜਾਂਚ ਕਰੋ (Check)"
        button.setOnClickListener {
            val text = input.text.toString()
            val r = try { model?.let { Detector.analyze(text, it) } } catch (e: Throwable) { null }
            if (r == null || r.tooShort || llm == null || !llm.isReady(this)) {
                result.text = render(r, null, llm != null)
                return@setOnClickListener
            }
            button.isEnabled = false
            result.text = "ਵੱਡਾ AI ਮਾਡਲ ਜਾਂਚ ਕਰ ਰਿਹਾ ਹੈ… ਕੁਝ ਸਕਿੰਟ ਲੱਗ ਸਕਦੇ ਹਨ।\n(Large AI model is checking… may take a few seconds.)"
            Thread {
                val p = try { llm.probability(this, text) } catch (e: Throwable) { null }
                runOnUiThread { button.isEnabled = true; result.text = render(r, p, true) }
            }.start()
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(input); addView(button); addView(download); addView(llmStatus); addView(result)
        }
        setContentView(ScrollView(this).apply { addView(column) })
        refreshLlm()
    }

    /** [llmProb] is the Pro LLM's probability; the final score averages it with the small model's. */
    private fun render(r: Result?, llmProb: Double?, isPro: Boolean): String {
        if (r == null) return "ਮਾਡਲ ਲੋਡ ਨਹੀਂ ਹੋਇਆ, ਕਿਰਪਾ ਕਰਕੇ ਐਪ ਅੱਪਡੇਟ ਕਰੋ। (Model failed to load, please update the app.)"
        if (r.tooShort) return r.reasons.first()
        val score = if (llmProb == null) r.score else ((r.score / 100.0 + llmProb) / 2 * 100).toInt()
        return buildString {
            val verdict = when {
                score >= 65 -> "ਸ਼ਾਇਦ AI ਨੇ ਲਿਖਿਆ (likely AI)"
                score <= 35 -> "ਸ਼ਾਇਦ ਇਨਸਾਨ ਨੇ ਲਿਖਿਆ (likely human)"
                else -> "ਪੱਕਾ ਨਹੀਂ ਕਹਿ ਸਕਦੇ (unsure)"
            }
            append("AI ਸੰਭਾਵਨਾ: $score%\n$verdict\n\n")
            if (llmProb != null) append("ਛੋਟਾ ਮਾਡਲ (small model): ${r.score}%  ·  ਵੱਡਾ AI ਮਾਡਲ (large model): ${(llmProb * 100).toInt()}%\n\n")
            else if (isPro) append("ਵੱਡਾ ਮਾਡਲ ਨਹੀਂ ਵਰਤਿਆ ਗਿਆ; ਬਿਹਤਰ ਨਤੀਜੇ ਲਈ ਉਸਨੂੰ ਡਾਊਨਲੋਡ ਕਰੋ।\n(Large model not used; download it for better results.)\n\n")
            if (r.reasons.isNotEmpty()) append("ਹੋਰ ਸੰਕੇਤ (other signals):\n")
            r.reasons.forEach { append("• $it\n") }
            append("\nਨੋਟ: ਇਹ ਫ਼ੋਨ 'ਤੇ ਚੱਲਣ ਵਾਲੇ ਮਾਡਲ ਦਾ ਅੰਦਾਜ਼ਾ ਹੈ, ਸਬੂਤ ਨਹੀਂ। ਲੰਮੀ ਲਿਖਤ ਨਾਲ ਨਤੀਜਾ ਵਧੇਰੇ ਭਰੋਸੇਯੋਗ ਹੁੰਦਾ ਹੈ।\n(On-device model estimate, not proof. Longer text gives more reliable results.)")
            if (isPro) append("\n\nGemma ਮਾਡਲ: Gemma Terms of Use (ai.google.dev/gemma/terms)")
        }
    }
}
