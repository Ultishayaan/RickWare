package com.rickroll.prank

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.app.Activity
import android.app.AlertDialog

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var enableButton: Button
    private lateinit var prefs: SharedPreferences
    private lateinit var firebaseConfig: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        window.statusBarColor = 0xFF2B5797.toInt()

        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("rickroll_prefs", Context.MODE_PRIVATE)
        firebaseConfig = getSharedPreferences("firebase_config", Context.MODE_PRIVATE)

        FirebaseSync.initConfig(this)

        if (!prefs.contains("first_launch_time")) {
            prefs.edit().putLong("first_launch_time", System.currentTimeMillis()).apply()
        }

        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        statusText = findViewById(R.id.statusText)
        enableButton = findViewById(R.id.enableButton)

        enableButton.setOnClickListener {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            startActivity(intent)
        }

        val firebaseBtn = findViewById<Button>(R.id.firebaseConfigButton)
        firebaseBtn.setOnClickListener {
            showFirebaseConfigDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        Updater.check(this)
    }

    private fun showFirebaseConfigDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }

        val urlInput = EditText(this).apply {
            hint = "Firebase Database URL"
            setText(firebaseConfig.getString("database_url", ""))
        }
        val keyInput = EditText(this).apply {
            hint = "API Key (optional)"
            setText(firebaseConfig.getString("api_key", ""))
        }
        val deviceInput = EditText(this).apply {
            hint = "Device ID"
            setText(firebaseConfig.getString("device_id", "default"))
        }

        layout.addView(urlInput)
        layout.addView(keyInput)
        layout.addView(deviceInput)

        AlertDialog.Builder(this)
            .setTitle("Firebase Config")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                firebaseConfig.edit()
                    .putString("database_url", urlInput.text.toString().trim())
                    .putString("api_key", keyInput.text.toString().trim())
                    .putString("device_id", deviceInput.text.toString().trim())
                    .apply()
                FirebaseSync.pushSettings(this)
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Test Connection") { _, _ ->
                firebaseConfig.edit()
                    .putString("database_url", urlInput.text.toString().trim())
                    .putString("api_key", keyInput.text.toString().trim())
                    .putString("device_id", deviceInput.text.toString().trim())
                    .apply()
                Thread {
                    try {
                        FirebaseSync.pushSettings(this)
                        runOnUiThread { statusText.text = "Firebase: Connected" }
                    } catch (e: Exception) {
                        runOnUiThread { statusText.text = "Firebase: Error" }
                    }
                }.start()
            }
            .show()
    }

    private fun updateStatus() {
        if (isAccessibilityServiceEnabled()) {
            statusText.text = "Ready"
            statusText.setTextColor(0xFF00AA00.toInt())
            enableButton.text = "Settings"
        } else {
            statusText.text = "Enable service to start"
            statusText.setTextColor(0xFFFF0000.toInt())
            enableButton.text = getString(R.string.enable_button)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val serviceName = "${packageName}/${RickrollAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(":").any { it.equals(serviceName, ignoreCase = true) }
    }
}
