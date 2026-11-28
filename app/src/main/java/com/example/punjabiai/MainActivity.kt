package com.example.punjabiai

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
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
        val pad = (16 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            hint = "ਇੱਥੇ ਪੰਜਾਬੀ ਲਿਖਤ ਪੇਸਟ ਕਰੋ…"
            minLines = 8
            gravity = Gravity.TOP
        }
        val result = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, 0) }
        val button = Button(this).apply {
            text = "ਜਾਂਚ ਕਰੋ (Check)"
            setOnClickListener {
                val r = try {
                    model?.let { Detector.analyze(input.text.toString(), it) }
                } catch (e: Throwable) { null }
                result.text = if (r == null) "ਮਾਡਲ ਲੋਡ ਨਹੀਂ ਹੋਇਆ, ਕਿਰਪਾ ਕਰਕੇ ਐਪ ਅੱਪਡੇਟ ਕਰੋ। (Model failed to load, please update the app.)"
                else if (r.tooShort) r.reasons.first() else buildString {
                    val verdict = when {
                        r.score >= 65 -> "ਸ਼ਾਇਦ AI ਨੇ ਲਿਖਿਆ (likely AI)"
                        r.score <= 35 -> "ਸ਼ਾਇਦ ਇਨਸਾਨ ਨੇ ਲਿਖਿਆ (likely human)"
                        else -> "ਪੱਕਾ ਨਹੀਂ ਕਹਿ ਸਕਦੇ (unsure)"
                    }
                    append("AI ਸੰਭਾਵਨਾ: ${r.score}%\n$verdict\n\n")
                    if (r.reasons.isNotEmpty()) append("ਹੋਰ ਸੰਕੇਤ (other signals):\n")
                    r.reasons.forEach { append("• $it\n") }
                    append("\nਨੋਟ: ਇਹ ਫ਼ੋਨ 'ਤੇ ਚੱਲਣ ਵਾਲੇ ਮਾਡਲ ਦਾ ਅੰਦਾਜ਼ਾ ਹੈ, ਸਬੂਤ ਨਹੀਂ। ਲੰਮੀ ਲਿਖਤ ਨਾਲ ਨਤੀਜਾ ਵਧੇਰੇ ਭਰੋਸੇਯੋਗ ਹੁੰਦਾ ਹੈ।\n(On-device model estimate, not proof. Longer text gives more reliable results.)")
                }
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(input); addView(button); addView(result)
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
