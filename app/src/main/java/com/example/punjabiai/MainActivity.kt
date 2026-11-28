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
                val r = Detector.analyze(input.text.toString())
                result.text = if (r.tooShort) r.reasons.first() else buildString {
                    val verdict = when {
                        r.score >= 65 -> "ਸ਼ਾਇਦ AI ਨੇ ਲਿਖਿਆ (likely AI)"
                        r.score <= 35 -> "ਸ਼ਾਇਦ ਇਨਸਾਨ ਨੇ ਲਿਖਿਆ (likely human)"
                        else -> "ਪੱਕਾ ਨਹੀਂ ਕਹਿ ਸਕਦੇ (unsure)"
                    }
                    append("AI ਸੰਭਾਵਨਾ: ${r.score}%\n$verdict\n\n")
                    r.reasons.forEach { append("• $it\n") }
                    append("\nਨੋਟ: ਇਹ ਅੰਦਾਜ਼ਾ ਹੈ, ਸਬੂਤ ਨਹੀਂ। (Estimate only, not proof.)")
                }
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(input); addView(button); addView(result)
        }
        setContentView(ScrollView(this).apply { addView(column) })
        Updater.check(this)
    }
}
