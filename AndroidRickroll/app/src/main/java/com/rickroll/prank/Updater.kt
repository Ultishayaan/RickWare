package com.rickroll.prank

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Auto-update: checks the latest GitHub release, downloads the newest RickWare
 * APK and installs it.
 *
 * With root the install runs detached from the app (the watchdog loop is
 * paused while it works), backing up and restoring shared_prefs when a full
 * reinstall is needed because the signing key changed. Without root the system
 * package installer is opened instead.
 */
object Updater {

    private const val TAG = "RickWareUpdater"
    private const val PREFS = "rickroll_prefs"
    private const val API = "https://api.github.com/repos/Ultishayaan/RickWare/releases/latest"
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
    private const val REMOTE_APK = "/data/local/tmp/rickware-update.apk"
    private const val REMOTE_SCRIPT = "/data/local/tmp/rickware-update.sh"

    private val running = AtomicBoolean(false)

    /** Rate-limited check; safe to call from any thread. */
    fun check(context: Context, force: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("auto_update_enabled", true)) return
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("last_update_check", 0L) < CHECK_INTERVAL_MS) return
        if (!running.compareAndSet(false, true)) return
        prefs.edit().putLong("last_update_check", now).apply()
        val app = context.applicationContext
        Thread {
            try {
                runCheck(app, prefs)
            } finally {
                running.set(false)
            }
        }.start()
    }

    private fun runCheck(context: Context, prefs: SharedPreferences) {
        try {
            val release = fetchJson(API) ?: return
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return

            val remoteVersion = release.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            val currentVersion = installedVersion(context)
            if (!isNewer(remoteVersion, currentVersion)) {
                Log.d(TAG, "Up to date ($currentVersion)")
                setStatus(prefs, "Up to date (v$currentVersion)")
                return
            }

            val assets = release.optJSONArray("assets") ?: return
            var url: String? = null
            var name = ""
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name")
                if (assetName.startsWith("RickWare-v", ignoreCase = true) &&
                    assetName.endsWith(".apk", ignoreCase = true) &&
                    !assetName.contains("Watchdog", ignoreCase = true)
                ) {
                    url = asset.optString("browser_download_url")
                    name = assetName
                }
            }
            if (url.isNullOrEmpty() || name.isEmpty()) {
                Log.w(TAG, "Release v$remoteVersion has no app APK")
                return
            }

            Log.d(TAG, "Downloading $name (v$remoteVersion)")
            setStatus(prefs, "Downloading v$remoteVersion…")
            val apk = File(context.cacheDir, "rickware-update.apk")
            if (!download(url, apk)) {
                apk.delete()
                setStatus(prefs, "Update download failed")
                return
            }

            setStatus(prefs, "Installing v$remoteVersion…")
            install(context, apk, prefs, remoteVersion)
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed", e)
            setStatus(prefs, "Update check failed")
        }
    }

    private fun install(context: Context, apk: File, prefs: SharedPreferences, version: String) {
        if (Root.available()) {
            val apkOk = apk.inputStream().use { Root.write(REMOTE_APK, it, "644") }
            val scriptOk = try {
                val script = context.assets.open("rickware-update.sh")
                    .bufferedReader()
                    .use { it.readText() }
                Root.write(REMOTE_SCRIPT, script.byteInputStream(), "755")
            } catch (e: Exception) {
                Log.w(TAG, "Could not read the update script", e)
                false
            }
            if (apkOk && scriptOk) {
                val detached = if (Root.run("command -v setsid")?.isNotBlank() == true) {
                    "setsid sh '$REMOTE_SCRIPT'"
                } else {
                    "nohup sh '$REMOTE_SCRIPT'"
                }
                Root.run("$detached >/dev/null 2>&1 &")
                Log.d(TAG, "Root update started for v$version")
                setStatus(prefs, "Updating to v$version…")
                apk.delete()
                return
            }
            Log.w(TAG, "Could not stage the root update, falling back to the installer")
        }

        // Leave the cached APK in place: the system installer reads the
        // FileProvider URI asynchronously. The cache is trimmed by Android.
        promptInstall(context, apk, prefs, version)
    }

    private fun promptInstall(context: Context, apk: File, prefs: SharedPreferences, version: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                setStatus(prefs, "Allow installs for RickWare, then check again")
                return true
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            setStatus(prefs, "Installer opened for v$version")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not open the installer", e)
            setStatus(prefs, "Could not start the installer")
            false
        }
    }

    private fun fetchJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RickWare-Updater")
            }
            if (conn.responseCode != 200) {
                Log.w(TAG, "GitHub API returned ${conn.responseCode}")
                null
            } else {
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun download(url: String, target: File): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "RickWare-Updater")
            }
            if (conn.responseCode != 200) {
                Log.w(TAG, "Download returned ${conn.responseCode}")
                false
            } else {
                conn.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                target.length() > 0
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download failed", e)
            false
        } finally {
            conn?.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun installedVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (e: Exception) {
            "0"
        }
    }

    private fun isNewer(remote: String, current: String): Boolean {
        val r = versionNumbers(remote)
        val c = versionNumbers(current)
        if (r.isEmpty()) return false
        for (i in 0 until maxOf(r.size, c.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun versionNumbers(version: String): List<Int> =
        Regex("\\d+").findAll(version).map { it.value.toInt() }.toList()

    private fun setStatus(prefs: SharedPreferences, status: String) {
        prefs.edit().putString("last_update_status", status).apply()
    }
}
