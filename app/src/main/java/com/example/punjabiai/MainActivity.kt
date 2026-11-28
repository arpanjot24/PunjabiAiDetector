package com.example.punjabiai

import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val dark by lazy { resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
    private val brand by lazy { getColor(R.color.brand) }
    private val bg by lazy { if (dark) 0xFF111418.toInt() else 0xFFF3F5F7.toInt() }
    private val surface by lazy { if (dark) 0xFF1C2127.toInt() else Color.WHITE }
    private val ink by lazy { if (dark) 0xFFECEFF3.toInt() else 0xFF1B1F24.toInt() }
    private val muted by lazy { if (dark) 0xFF9AA4AF.toInt() else 0xFF5F6B76.toInt() }
    private val red = 0xFFDC2626.toInt()
    private val amber = 0xFFD97706.toInt()
    private val green = 0xFF16A34A.toInt()

    private lateinit var resultCard: LinearLayout
    private lateinit var scoreText: TextView
    private lateinit var humanText: TextView
    private lateinit var verdictText: TextView
    private lateinit var scoreBar: ProgressBar
    private lateinit var detailText: TextView
    private lateinit var shareButton: Button
    private var shareText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Check for updates first, so a broken release can always be replaced by a fixed one.
        Updater.check(this)
        // Never let a model problem stop the app from opening; show the error instead.
        val model = try { Model(assets.open("model.bin").use { it.readBytes() }) } catch (e: Throwable) { null }
        val llm = Edition.llm
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val appName = if (llm != null) "ਪਰਖ Pro" else "ਪਰਖ"

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(brand)
            setPadding(dp(20), dp(24), dp(20), dp(20))
            addView(text(appName, 30f, Color.WHITE, bold = true))
            addView(text("ਪੰਜਾਬੀ AI ਲਿਖਤ ਜਾਂਚ · Punjabi AI-text detector", 14f, 0xDDFFFFFF.toInt()))
            addView(text("ਵਰਜਨ (version) $version" + (if (llm != null) " · Pro" else ""), 12f, Color.WHITE).apply {
                background = rounded(0x33FFFFFF, 12)
                setPadding(dp(10), dp(4), dp(10), dp(4))
            }, wrap().apply { topMargin = dp(10) })
        }

        // Input card
        val input = EditText(this).apply {
            hint = "ਇੱਥੇ ਪੰਜਾਬੀ ਲਿਖਤ ਲਿਖੋ ਜਾਂ ਪੇਸਟ ਕਰੋ…\n(Type or paste Punjabi text here…)"
            minLines = 7
            gravity = Gravity.TOP
            textSize = 17f
            setTextColor(ink); setHintTextColor(muted)
            background = null
            setPadding(0, 0, 0, 0)
        }
        val wordCount = text("0 ਸ਼ਬਦ (words) · ਘੱਟੋ-ਘੱਟ 30", 13f, muted)
        input.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) {
                val n = splitWords(s.toString()).size
                wordCount.text = "$n ਸ਼ਬਦ (words)" + if (n < 30) " · ਘੱਟੋ-ਘੱਟ 30" else ""
                wordCount.setTextColor(if (n in 1..29) amber else muted)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        val paste = flatButton("ਪੇਸਟ (Paste)") {
            val clip = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
            val t = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)
            if (!t.isNullOrEmpty()) input.setText(t)
        }
        val clear = flatButton("ਮਿਟਾਓ (Clear)") { input.setText(""); resultCard.visibility = View.GONE }
        val inputFooter = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(wordCount, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(paste); addView(clear)
        }
        val inputCard = card().apply { addView(input); addView(inputFooter) }

        val check = primaryButton("ਜਾਂਚ ਕਰੋ · Check")

        // Pro: large-model card
        val modelCard = card()
        val modelStatus = text("", 14f, muted)
        val modelBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progressTintList = ColorStateList.valueOf(brand); visibility = View.GONE
        }
        val download = primaryButton(llm?.downloadLabel ?: "")
        if (llm != null) {
            modelCard.addView(text("ਵੱਡਾ AI ਮਾਡਲ · Gemma 3 1B", 16f, ink, bold = true))
            modelCard.addView(modelStatus, full().apply { topMargin = dp(4) })
            modelCard.addView(modelBar, full().apply { topMargin = dp(8) })
            modelCard.addView(download, full().apply { topMargin = dp(8) })
        } else modelCard.visibility = View.GONE
        fun refreshModel() {
            if (llm == null) return
            val ready = llm.isReady(this)
            download.visibility = if (ready || llm.downloading) View.GONE else View.VISIBLE
            modelBar.visibility = if (llm.downloading) View.VISIBLE else View.GONE
            modelStatus.setTextColor(if (ready) green else muted)
            modelStatus.text = when {
                ready -> "✓ ਤਿਆਰ ਹੈ, ਹਰ ਜਾਂਚ ਵਿੱਚ ਵਰਤਿਆ ਜਾਵੇਗਾ (Ready, used in every check)"
                llm.downloading -> "ਡਾਊਨਲੋਡ ਹੋ ਰਿਹਾ ਹੈ… (Downloading…)"
                else -> "ਇੱਕ ਵਾਰ ਡਾਊਨਲੋਡ ਕਰੋ, ਫਿਰ ਬਿਨਾਂ ਇੰਟਰਨੈੱਟ ਚੱਲਦਾ ਹੈ। Wi-Fi ਵਰਤੋ।\n(Download once, then works offline. Use Wi-Fi.)"
            }
        }
        llm?.progressListener = { pct ->
            runOnUiThread {
                modelBar.visibility = View.VISIBLE; download.visibility = View.GONE
                if (pct >= 0) { modelBar.progress = pct; modelStatus.text = "ਡਾਊਨਲੋਡ (downloading) $pct% · ਐਪ ਖੁੱਲ੍ਹੀ ਰੱਖੋ (keep the app open)" }
                else modelStatus.text = "ਫ਼ਾਈਲ ਦੀ ਜਾਂਚ ਹੋ ਰਹੀ ਹੈ… (Verifying file…)"
            }
        }
        download.setOnClickListener {
            val app = applicationContext
            Thread {
                val err = try { llm!!.download(app); null } catch (e: Throwable) { e.message ?: e.toString() }
                runOnUiThread {
                    refreshModel()
                    if (err != null) { modelStatus.setTextColor(red); modelStatus.text = "✗ $err\nਦੁਬਾਰਾ ਦਬਾਓ, ਜਿੱਥੋਂ ਰੁਕਿਆ ਉੱਥੋਂ ਚੱਲੇਗਾ (Tap again to resume)" }
                }
            }.start()
            modelBar.visibility = View.VISIBLE; download.visibility = View.GONE
        }

        // Result card
        scoreText = text("", 34f, red, bold = true).apply { gravity = Gravity.CENTER }
        humanText = text("", 34f, green, bold = true).apply { gravity = Gravity.CENTER }
        verdictText = text("", 20f, ink, bold = true)
        // Red part = chance of AI, green remainder = chance of a human writer.
        scoreBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progressTintList = ColorStateList.valueOf(red)
            progressBackgroundTintList = ColorStateList.valueOf(green); scaleY = 2f
        }
        detailText = text("", 14f, ink).apply { setLineSpacing(0f, 1.25f) }
        shareButton = flatButton("ਸਾਂਝਾ ਕਰੋ (Share result)") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText), null))
        }
        resultCard = card().apply {
            visibility = View.GONE
            addView(verdictText)
            addView(LinearLayout(this@MainActivity).apply {
                addView(scoreText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(humanText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }, full().apply { topMargin = dp(10) })
            addView(scoreBar, full().apply { topMargin = dp(10) })
            addView(detailText, full().apply { topMargin = dp(12) })
            addView(shareButton, wrap().apply { gravity = Gravity.END })
        }

        check.setOnClickListener {
            val text = input.text.toString()
            val t0 = System.nanoTime()
            val r = try { model?.let { Detector.analyze(text, it) } } catch (e: Throwable) { null }
            val smallMs = (System.nanoTime() - t0) / 1_000_000
            if (r == null || r.tooShort || llm == null || !llm.isReady(this)) { showResult(r, null, llm != null, smallMs, null); return@setOnClickListener }
            check.isEnabled = false; check.text = "ਜਾਂਚ ਹੋ ਰਹੀ ਹੈ… (Checking…)"
            Thread {
                val t1 = System.nanoTime()
                val p = try { llm.probability(this, text) } catch (e: Throwable) { null }
                val llmMs = (System.nanoTime() - t1) / 1_000_000
                runOnUiThread { check.isEnabled = true; check.text = "ਜਾਂਚ ਕਰੋ · Check"; showResult(r, p, true, smallMs, llmMs) }
            }.start()
        }

        val footer = text(
            "ਤੁਹਾਡੀ ਲਿਖਤ ਫ਼ੋਨ ਤੋਂ ਬਾਹਰ ਨਹੀਂ ਜਾਂਦੀ।\n(Your text never leaves your phone.)\n$appName $version" +
                if (llm != null) " · Gemma: ai.google.dev/gemma/terms" else "",
            12f, muted
        ).apply { gravity = Gravity.CENTER }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            addView(inputCard, full())
            addView(check, full().apply { topMargin = dp(12) })
            addView(resultCard, full().apply { topMargin = dp(12) })
            addView(modelCard, full().apply { topMargin = dp(12) })
            addView(footer, full().apply { topMargin = dp(20) })
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(header, full()); addView(content, full())
            })
        })
        refreshModel()
    }

    override fun onDestroy() {
        Edition.llm?.progressListener = null  // the download keeps running; a new screen re-attaches
        super.onDestroy()
    }

    /** [llmProb] is the Pro LLM's probability; the final score averages it with the small model's. */
    private fun showResult(r: Result?, llmProb: Double?, isPro: Boolean, smallMs: Long, llmMs: Long?) {
        resultCard.visibility = View.VISIBLE
        if (r == null || r.tooShort) {
            scoreText.text = ""; humanText.text = ""; scoreBar.visibility = View.GONE; shareButton.visibility = View.GONE
            verdictText.setTextColor(amber)
            verdictText.text = if (r == null) "ਮਾਡਲ ਲੋਡ ਨਹੀਂ ਹੋਇਆ, ਐਪ ਅੱਪਡੇਟ ਕਰੋ\n(Model failed to load, please update)" else r.reasons.first()
            detailText.text = ""
            return
        }
        val score = if (llmProb == null) r.score else ((r.score / 100.0 + llmProb) / 2 * 100).toInt()
        val (verdict, color) = when {
            score >= 65 -> "ਸ਼ਾਇਦ AI ਨੇ ਲਿਖਿਆ\n(Likely AI)" to red
            score <= 35 -> "ਸ਼ਾਇਦ ਇਨਸਾਨ ਨੇ ਲਿਖਿਆ\n(Likely human)" to green
            else -> "ਪੱਕਾ ਨਹੀਂ ਕਹਿ ਸਕਦੇ\n(Unsure)" to amber
        }
        scoreText.text = "$score%\nAI"
        humanText.text = "${100 - score}%\nਇਨਸਾਨ (Human)"
        verdictText.text = verdict.replace("\n", " "); verdictText.setTextColor(color)
        scoreBar.visibility = View.VISIBLE; scoreBar.progress = score
        shareButton.visibility = View.VISIBLE
        detailText.text = buildString {
            append("AI ਨੇ ਲਿਖਿਆ ਹੋਣ ਦੀ ਸੰਭਾਵਨਾ $score%, ਇਨਸਾਨ ਨੇ ਲਿਖਿਆ ਹੋਣ ਦੀ ${100 - score}%\n(Chance written by AI $score%, by a person ${100 - score}%)\n")
            if (llmProb != null) append("ਛੋਟਾ ਮਾਡਲ (small model) ${r.score}% · ਵੱਡਾ ਮਾਡਲ (large model) ${(llmProb * 100).toInt()}%\n")
            else if (isPro) append("ਸਿਰਫ਼ ਛੋਟਾ ਮਾਡਲ ਵਰਤਿਆ; ਬਿਹਤਰ ਨਤੀਜੇ ਲਈ ਵੱਡਾ ਮਾਡਲ ਡਾਊਨਲੋਡ ਕਰੋ।\n(Small model only; download the large model for better results.)\n")
            append("ਸਮਾਂ (time): ਛੋਟਾ ਮਾਡਲ (small) $smallMs ms")
            if (llmMs != null) append(" · ਵੱਡਾ ਮਾਡਲ (large) ${"%.1f".format(llmMs / 1000.0)} s")
            append("\n")
            if (r.reasons.isNotEmpty()) { append("\nਸੰਕੇਤ (signals):\n"); r.reasons.forEach { append("• $it\n") } }
            append("\nਇਹ ਅੰਦਾਜ਼ਾ ਹੈ, ਸਬੂਤ ਨਹੀਂ। ਲੰਮੀ ਲਿਖਤ ਨਾਲ ਨਤੀਜਾ ਵਧੇਰੇ ਭਰੋਸੇਯੋਗ ਹੁੰਦਾ ਹੈ।\n(An estimate, not proof. Longer text gives more reliable results.)")
        }
        shareText = "ਪਰਖ: AI $score% · ਇਨਸਾਨ (Human) ${100 - score}% · ${verdict.replace("\n", " ")}\n(ਅੰਦਾਜ਼ਾ, ਸਬੂਤ ਨਹੀਂ · estimate, not proof)"
    }

    // --- small view helpers ---
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun full() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun wrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radiusDp).toFloat() }
    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(surface, 16)
        elevation = dp(2).toFloat()
        setPadding(dp(16), dp(16), dp(16), dp(12))
    }
    private fun primaryButton(label: String) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 17f; setTextColor(Color.WHITE)
        background = rounded(brand, 14); minHeight = dp(52); stateListAnimator = null
    }
    private fun flatButton(label: String, onClick: () -> Unit) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        text = label; isAllCaps = false; textSize = 14f; setTextColor(brand); minHeight = dp(48)
        setOnClickListener { onClick() }
    }
}
