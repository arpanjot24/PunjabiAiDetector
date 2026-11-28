package com.example.punjabiai

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.exp

/** Gemma 3 1B (Q4_0) predictability scorer, downloaded once from HuggingFace. */
object GemmaLlm : Llm {
    private const val URL_ = "https://huggingface.co/unsloth/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_0.gguf"
    private const val SIZE = 721918496L
    private const val SHA256 = "27ee88e03be02e9ba73def9a819d570d8ad73716e50769e87f374ae394b0276e"

    // StandardScaler + LogisticRegression on the 5 features, fit on the train split of tools/llm_feats.py output.
    private val MEAN = doubleArrayOf(-5.243231296539307, 4.243923485279083, 2.750735010455052, 1.9769951676328976, 0.2468608969528612)
    private val SCALE = doubleArrayOf(0.8394981401394106, 0.48789511239419425, 0.6363529193984377, 0.42423591232767244, 0.08633836067867838)
    private val COEF = doubleArrayOf(0.9397011756673572, 0.21482999578774184, 0.07229006568582008, 0.00288883223957614, 0.4372976281692586)
    private const val BIAS = 0.008070393005419675

    override val downloadLabel = "AI ਮਾਡਲ ਡਾਊਨਲੋਡ ਕਰੋ · 722 MB"

    // Never rename these files: app updates keep filesDir, so installs keep an already-downloaded
    // model (and can resume a partial download) only while these names stay the same.
    private fun file(ctx: Context) = File(ctx.filesDir, "gemma-3-1b-it-Q4_0.gguf")
    private var handle = 0L

    override fun isReady(ctx: Context) = file(ctx).length() == SIZE

    @Volatile override var downloading = false
        private set
    @Volatile override var progressListener: ((Int) -> Unit)? = null
    private fun progress(pct: Int) = progressListener?.invoke(pct)

    override fun download(ctx: Context) {
        synchronized(this) { if (downloading) return; downloading = true }
        try { downloadOnce(ctx) } finally { downloading = false }
    }

    private fun downloadOnce(ctx: Context) {
        val part = File(ctx.filesDir, "gemma.part")
        if (ctx.filesDir.usableSpace + part.length() < SIZE + 50_000_000) error("ਫ਼ੋਨ ਵਿੱਚ ਥਾਂ ਘੱਟ ਹੈ (not enough storage)")
        val conn = URL(URL_).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        if (part.length() > 0) conn.setRequestProperty("Range", "bytes=${part.length()}-")  // resume
        if (conn.responseCode == 416) { part.delete(); error("ਦੁਬਾਰਾ ਕੋਸ਼ਿਸ਼ ਕਰੋ (try again)") }  // stale partial file
        val append = conn.responseCode == 206
        if (!append && conn.responseCode != 200) error("HTTP ${conn.responseCode}")
        var done = if (append) part.length() else 0L
        conn.inputStream.use { input ->
            FileOutputStream(part, append).use { out ->
                val buf = ByteArray(1 shl 16); var lastPct = -1
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    val pct = (done * 100 / SIZE).toInt()
                    if (pct != lastPct) { lastPct = pct; progress(pct) }
                }
            }
        }
        if (part.length() != SIZE) error("ਡਾਊਨਲੋਡ ਅਧੂਰਾ, ਦੁਬਾਰਾ ਕੋਸ਼ਿਸ਼ ਕਰੋ (incomplete, try again)")
        progress(-1)
        val md = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { s -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        if (md.digest().joinToString("") { "%02x".format(it) } != SHA256) { part.delete(); error("ਫ਼ਾਈਲ ਖ਼ਰਾਬ, ਦੁਬਾਰਾ ਕੋਸ਼ਿਸ਼ ਕਰੋ (corrupt file, try again)") }
        if (!part.renameTo(file(ctx))) error("rename failed")
    }

    @Synchronized
    override fun probability(ctx: Context, text: String): Double? {
        if (!isReady(ctx)) return null
        if (handle == 0L) handle = NativeLlm.load(file(ctx).path, Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
        if (handle == 0L) return null
        // Training scored the first 100 words.
        val f = NativeLlm.features(handle, splitWords(text).take(100).joinToString(" ").toByteArray()) ?: return null
        var z = BIAS
        for (i in 0 until 5) z += COEF[i] * (f[i] - MEAN[i]) / SCALE[i]
        return 1 / (1 + exp(-z))
    }
}
