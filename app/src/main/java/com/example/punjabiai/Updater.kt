package com.example.punjabiai

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    // Set this to your public GitHub repo. Publish a Release whose tag is the new versionName (e.g. v1.1) with the APK attached.
    const val REPO = "arpanjot24/PunjabiAiDetector"

    /** True if [latest] (e.g. "v1.2.0") is a higher version than [current] (e.g. "1.1"). */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun check(activity: Activity) {
        val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: return
        Thread {
            try {
                // Both apps share the repo, so pick the newest release on this edition's channel ("v…" or "pro-v…").
                val conn = URL("https://api.github.com/repos/$REPO/releases?per_page=30").openConnection() as HttpURLConnection
                conn.connectTimeout = 5000; conn.readTimeout = 5000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val all = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                // GitHub doesn't list releases strictly newest-first, so take the highest version on the channel.
                val json = (0 until all.length()).map { all.getJSONObject(it) }.filter {
                    val t = it.getString("tag_name")
                    !it.optBoolean("draft") && !it.optBoolean("prerelease") &&
                        t.startsWith(Edition.TAG_PREFIX) && t.getOrNull(Edition.TAG_PREFIX.length)?.isDigit() == true
                }.reduceOrNull { a, b ->
                    val va = a.getString("tag_name").removePrefix(Edition.TAG_PREFIX)
                    if (isNewer(b.getString("tag_name").removePrefix(Edition.TAG_PREFIX), va)) b else a
                } ?: return@Thread
                val tag = json.getString("tag_name")
                if (!isNewer(tag.removePrefix(Edition.TAG_PREFIX), current)) return@Thread
                val assets = json.optJSONArray("assets")
                val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                    .firstOrNull { it.getString("name") == Edition.APK_NAME }
                val url = apk?.getString("browser_download_url") ?: json.getString("html_url")
                activity.runOnUiThread {
                    if (activity.isFinishing) return@runOnUiThread
                    AlertDialog.Builder(activity)
                        .setTitle("ਨਵਾਂ ਅੱਪਡੇਟ ($tag)")
                        .setMessage("ਨਵਾਂ ਵਰਜਨ ਉਪਲਬਧ ਹੈ। ਡਾਊਨਲੋਡ ਕਰੋ?\n(A new version is available. Download it?)")
                        .setPositiveButton("ਅੱਪਡੇਟ (Update)") { _, _ ->
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                        .setNegativeButton("ਬਾਅਦ ਵਿੱਚ (Later)", null)
                        .show()
                }
            } catch (e: Exception) {
                // Offline or no release yet: the detector works offline, so stay silent.
            }
        }.start()
    }
}
