package com.rickroll.prank

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object FirebaseSync {

    private const val TAG = "FirebaseSync"

    fun pushSettings(context: Context) {
        val prefs = context.getSharedPreferences("rickroll_prefs", Context.MODE_PRIVATE)
        val config = context.getSharedPreferences("firebase_config", Context.MODE_PRIVATE)
        val baseUrl = config.getString("database_url", "") ?: return
        val apiKey = config.getString("api_key", "") ?: ""
        val deviceId = config.getString("device_id", "default") ?: "default"

        if (baseUrl.isEmpty() || !baseUrl.startsWith("https://")) {
            if (baseUrl.isNotEmpty() && !baseUrl.startsWith("https://")) {
                Log.e(TAG, "Rejecting non-HTTPS Firebase URL")
            }
            return
        }

        val settings = JSONObject().apply {
            put("rickroll_enabled", prefs.getBoolean("rickroll_enabled", true))
            put("text_replace_enabled", prefs.getBoolean("text_replace_enabled", false))
            put("audio_chance", prefs.getInt("audio_chance", 250))
            put("text_chance", prefs.getInt("text_chance", 250))
            put("max_volume_enabled", prefs.getBoolean("max_volume_enabled", true))
            put("block_ir_enabled", prefs.getBoolean("block_ir_enabled", true))
            put("countdown_seconds", prefs.getInt("countdown_seconds", 0))
            put("custom_replacement_text", prefs.getString("custom_replacement_text", "ABHISHEK SHAWARMA") ?: "ABHISHEK SHAWARMA")
            put("rickroll_manual_override", prefs.getBoolean("rickroll_manual_override", false))
            put("text_manual_override", prefs.getBoolean("text_manual_override", false))
            put("lockdown_enabled", prefs.getBoolean("lockdown_enabled", false))
            put("escalate_enabled", prefs.getBoolean("escalate_enabled", true))
            put("word_gag_enabled", prefs.getBoolean("word_gag_enabled", true))
            put("whisper_enabled", prefs.getBoolean("whisper_enabled", true))
            put("fake_battery_enabled", prefs.getBoolean("fake_battery_enabled", true))
            put("auto_update_enabled", prefs.getBoolean("auto_update_enabled", true))
        }

        Thread {
            try {
                val url = URL("$baseUrl/devices/$deviceId/settings.json${if (apiKey.isNotEmpty()) "?auth=$apiKey" else ""}")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "PATCH"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                OutputStreamWriter(conn.outputStream).use { it.write(settings.toString()) }
                val response = conn.responseCode
                Log.d(TAG, "Push settings: $response")
            } catch (e: Exception) {
                Log.e(TAG, "Push error", e)
            }
        }.start()
    }

    fun pullSettings(context: Context) {
        val prefs = context.getSharedPreferences("rickroll_prefs", Context.MODE_PRIVATE)
        val config = context.getSharedPreferences("firebase_config", Context.MODE_PRIVATE)
        val baseUrl = config.getString("database_url", "") ?: return
        val apiKey = config.getString("api_key", "") ?: ""
        val deviceId = config.getString("device_id", "default") ?: "default"

        if (baseUrl.isEmpty() || !baseUrl.startsWith("https://")) {
            if (baseUrl.isNotEmpty() && !baseUrl.startsWith("https://")) {
                Log.e(TAG, "Rejecting non-HTTPS Firebase URL")
            }
            return
        }

        Thread {
            try {
                val url = URL("$baseUrl/devices/$deviceId/settings.json${if (apiKey.isNotEmpty()) "?auth=$apiKey" else ""}")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                val response = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                if (response == "null" || response.isEmpty()) return@Thread

                val json = JSONObject(response)
                val editor = prefs.edit()

                if (json.has("rickroll_enabled")) editor.putBoolean("rickroll_enabled", json.getBoolean("rickroll_enabled"))
                if (json.has("text_replace_enabled")) editor.putBoolean("text_replace_enabled", json.getBoolean("text_replace_enabled"))
                if (json.has("audio_chance")) editor.putInt("audio_chance", json.getInt("audio_chance"))
                if (json.has("text_chance")) editor.putInt("text_chance", json.getInt("text_chance"))
                if (json.has("max_volume_enabled")) editor.putBoolean("max_volume_enabled", json.getBoolean("max_volume_enabled"))
                if (json.has("block_ir_enabled")) editor.putBoolean("block_ir_enabled", json.getBoolean("block_ir_enabled"))
                if (json.has("countdown_seconds")) editor.putInt("countdown_seconds", json.getInt("countdown_seconds"))
                if (json.has("custom_replacement_text")) editor.putString("custom_replacement_text", json.getString("custom_replacement_text"))
                if (json.has("rickroll_manual_override")) editor.putBoolean("rickroll_manual_override", json.getBoolean("rickroll_manual_override"))
                if (json.has("text_manual_override")) editor.putBoolean("text_manual_override", json.getBoolean("text_manual_override"))
                if (json.has("lockdown_enabled")) editor.putBoolean("lockdown_enabled", json.getBoolean("lockdown_enabled"))
                if (json.has("escalate_enabled")) editor.putBoolean("escalate_enabled", json.getBoolean("escalate_enabled"))
                if (json.has("word_gag_enabled")) editor.putBoolean("word_gag_enabled", json.getBoolean("word_gag_enabled"))
                if (json.has("whisper_enabled")) editor.putBoolean("whisper_enabled", json.getBoolean("whisper_enabled"))
                if (json.has("fake_battery_enabled")) editor.putBoolean("fake_battery_enabled", json.getBoolean("fake_battery_enabled"))
                if (json.has("auto_update_enabled")) editor.putBoolean("auto_update_enabled", json.getBoolean("auto_update_enabled"))

                editor.apply()
                Log.d(TAG, "Pull settings: OK")
            } catch (e: Exception) {
                Log.e(TAG, "Pull error", e)
            }
        }.start()
    }

    fun initConfig(context: Context) {
        val config = context.getSharedPreferences("firebase_config", Context.MODE_PRIVATE)
        if (!config.contains("database_url")) {
            config.edit()
                .putString("database_url", "")
                .putString("api_key", "")
                .putString("device_id", "default")
                .apply()
        }
    }
}
