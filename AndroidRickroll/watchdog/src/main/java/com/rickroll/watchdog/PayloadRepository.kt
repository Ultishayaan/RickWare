package com.rickroll.watchdog

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Locates the RickWare APK that the daemon installs:
 * bundled asset first, then the cached copy, then the latest GitHub release.
 */
class PayloadRepository(private val context: Context) {

    fun open(): InputStream? {
        bundledAsset()?.let { return it }
        cachedApk()?.let { return it.inputStream() }
        return downloadLatest()?.inputStream()
    }

    private fun bundledAsset(): InputStream? {
        return try {
            context.assets.open(ASSET_APK)
        } catch (e: Exception) {
            null
        }
    }

    private fun cachedApk(): File? {
        return File(context.filesDir, ASSET_APK).takeIf { it.isFile && it.length() > 0 }
    }

    private fun downloadLatest(): File? {
        return try {
            val release = JSONObject(get(RELEASES_API)).getJSONArray("assets")
            var downloadUrl: String? = null
            for (i in 0 until release.length()) {
                val name = release.getJSONObject(i).optString("name")
                if (name.startsWith("RickWare-") && name.endsWith(".apk") && !name.contains("Watchdog")) {
                    downloadUrl = release.getJSONObject(i).getString("browser_download_url")
                    break
                }
            }
            if (downloadUrl == null) {
                Log.w(TAG, "no RickWare APK on the latest release")
                return null
            }
            val target = File(context.filesDir, ASSET_APK)
            URL(downloadUrl).openConnection().let { it as HttpURLConnection }
                .also { it.instanceFollowRedirects = true }
                .inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
            target.takeIf { it.length() > 0 }
        } catch (e: Exception) {
            Log.w(TAG, "download failed", e)
            null
        }
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "RickWare-Watchdog")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.inputStream.use { return it.bufferedReader().readText() }
    }

    companion object {
        private const val TAG = "RickWareWatchdog"
        private const val ASSET_APK = "rickware.apk"
        private const val RELEASES_API =
            "https://api.github.com/repos/Ultishayaan/RickWare/releases/latest"
    }
}
