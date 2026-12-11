package com.rickroll.prank

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SecretMenuActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        window.statusBarColor = 0xFF1A1A2E.toInt()

        setContentView(R.layout.activity_secret_menu)

        prefs = getSharedPreferences("rickroll_prefs", Context.MODE_PRIVATE)

        val rickrollToggle = findViewById<Switch>(R.id.rickrollToggle)
        val textReplaceToggle = findViewById<Switch>(R.id.textReplaceToggle)
        val rickrollManualToggle = findViewById<Switch>(R.id.rickrollManualToggle)
        val textManualToggle = findViewById<Switch>(R.id.textManualToggle)
        val maxVolumeToggle = findViewById<Switch>(R.id.maxVolumeToggle)
        val blockIrToggle = findViewById<Switch>(R.id.blockIrToggle)
        val escalateToggle = findViewById<Switch>(R.id.escalateToggle)
        val wordGagToggle = findViewById<Switch>(R.id.wordGagToggle)
        val whisperToggle = findViewById<Switch>(R.id.whisperToggle)
        val fakeBatteryToggle = findViewById<Switch>(R.id.fakeBatteryToggle)
        val autoUpdateToggle = findViewById<Switch>(R.id.autoUpdateToggle)
        val updateStatusText = findViewById<TextView>(R.id.updateStatusText)
        val updateNowButton = findViewById<Button>(R.id.updateNowButton)
        val mercyStatusText = findViewById<TextView>(R.id.mercyStatusText)
        val mercyButton = findViewById<Button>(R.id.mercyButton)
        val todayCountText = findViewById<TextView>(R.id.todayCountText)
        val statusText = findViewById<TextView>(R.id.statusText)
        val textStatusText = findViewById<TextView>(R.id.textStatusText)
        val rickrollDelayText = findViewById<TextView>(R.id.rickrollDelayText)
        val textDelayText = findViewById<TextView>(R.id.textDelayText)
        val audioChanceSeekbar = findViewById<SeekBar>(R.id.audioChanceSeekbar)
        val audioChanceText = findViewById<TextView>(R.id.audioChanceText)
        val videoChanceText = findViewById<TextView>(R.id.videoChanceText)
        val textChanceSeekbar = findViewById<SeekBar>(R.id.textChanceSeekbar)
        val textChanceText = findViewById<TextView>(R.id.textChanceText)
        val countdownSeekbar = findViewById<SeekBar>(R.id.countdownSeekbar)
        val countdownText = findViewById<TextView>(R.id.countdownText)
        val customTextEntry = findViewById<EditText>(R.id.customTextEntry)
        val saveTextButton = findViewById<Button>(R.id.saveTextButton)
        val closeButton = findViewById<Button>(R.id.closeButton)

        rickrollToggle.isChecked = prefs.getBoolean("rickroll_enabled", true)
        textReplaceToggle.isChecked = prefs.getBoolean("text_replace_enabled", false)
        rickrollManualToggle.isChecked = prefs.getBoolean("rickroll_manual_override", false)
        textManualToggle.isChecked = prefs.getBoolean("text_manual_override", false)
        maxVolumeToggle.isChecked = prefs.getBoolean("max_volume_enabled", true)
        blockIrToggle.isChecked = prefs.getBoolean("block_ir_enabled", true)
        escalateToggle.isChecked = prefs.getBoolean("escalate_enabled", true)
        wordGagToggle.isChecked = prefs.getBoolean("word_gag_enabled", true)
        whisperToggle.isChecked = prefs.getBoolean("whisper_enabled", true)
        fakeBatteryToggle.isChecked = prefs.getBoolean("fake_battery_enabled", true)
        autoUpdateToggle.isChecked = prefs.getBoolean("auto_update_enabled", true)
        updateUpdateStatus(updateStatusText)
        updateTodayCount(todayCountText)
        val audioChance = prefs.getInt("audio_chance", 250)
        val textChance = prefs.getInt("text_chance", 250)
        val countdownSeconds = prefs.getInt("countdown_seconds", 0)
        val customText = prefs.getString("custom_replacement_text", "ABHISHEK SHAWARMA") ?: "ABHISHEK SHAWARMA"

        audioChanceSeekbar.progress = audioChance
        textChanceSeekbar.progress = textChance
        countdownSeekbar.progress = countdownSeconds
        customTextEntry.setText(customText)
        updateChanceTexts(audioChanceText, videoChanceText, audioChance)
        updateTextChanceText(textChanceText, textChance)
        updateCountdownText(countdownText, countdownSeconds)
        updateStatusText(statusText, rickrollToggle.isChecked)
        updateTextStatusText(textStatusText, textReplaceToggle.isChecked)
        updateDelayText(rickrollDelayText, "Sound", SOUND_DELAY_MS, rickrollManualToggle.isChecked)
        updateDelayText(textDelayText, "Text", TEXT_DELAY_MS, textManualToggle.isChecked)
        updateMercyStatus(mercyStatusText, mercyButton)

        mercyButton.setOnClickListener {
            val until = prefs.getLong("mercy_until", 0L)
            val newUntil = if (System.currentTimeMillis() < until) {
                0L
            } else {
                System.currentTimeMillis() + MERCY_MS
            }
            prefs.edit().putLong("mercy_until", newUntil).apply()
            updateMercyStatus(mercyStatusText, mercyButton)
        }

        rickrollToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("rickroll_enabled", isChecked).apply()
            updateStatusText(statusText, isChecked)
        }

        textReplaceToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("text_replace_enabled", isChecked).apply()
            updateTextStatusText(textStatusText, isChecked)
        }

        rickrollManualToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("rickroll_manual_override", isChecked).apply()
            updateDelayText(rickrollDelayText, "Sound", SOUND_DELAY_MS, isChecked)
        }

        textManualToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("text_manual_override", isChecked).apply()
            updateDelayText(textDelayText, "Text", TEXT_DELAY_MS, isChecked)
        }

        maxVolumeToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("max_volume_enabled", isChecked).apply()
        }

        blockIrToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("block_ir_enabled", isChecked).apply()
        }

        escalateToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("escalate_enabled", isChecked).apply()
        }

        wordGagToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("word_gag_enabled", isChecked).apply()
        }

        whisperToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("whisper_enabled", isChecked).apply()
        }

        fakeBatteryToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("fake_battery_enabled", isChecked).apply()
        }

        autoUpdateToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("auto_update_enabled", isChecked).apply()
        }

        updateNowButton.setOnClickListener {
            if (!prefs.getBoolean("auto_update_enabled", true)) {
                autoUpdateToggle.isChecked = true
            }
            Updater.check(this, force = true)
            Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()
        }

        val lockdownToggle = findViewById<Switch>(R.id.lockdownToggle)
        lockdownToggle.isChecked = prefs.getBoolean("lockdown_enabled", false)
        lockdownToggle.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                lockdownToggle.isChecked = false
                AlertDialog.Builder(this)
                    .setTitle("Enable Lockdown Mode?")
                    .setMessage("This will hide the Word icon from your home screen and app library.\n\nTo unhide later:\n- Press F11 again, OR\n- Push lockdown OFF from admin panel, OR\n- Go to Settings > Apps > Word > Enable")
                    .setPositiveButton("Enable") { _, _ ->
                        lockdownToggle.isChecked = true
                        prefs.edit().putBoolean("lockdown_enabled", true).apply()
                        toggleLauncherIcon(true)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } else {
                prefs.edit().putBoolean("lockdown_enabled", false).apply()
                toggleLauncherIcon(false)
            }
        }

        saveTextButton.setOnClickListener {
            val newText = customTextEntry.text.toString().trim()
            if (newText.equals("uncle", ignoreCase = true)) {
                // Hidden mercy gesture: "uncle" + Save pauses everything for 24h.
                val until = prefs.getLong("mercy_until", 0L)
                val newUntil = if (System.currentTimeMillis() < until) {
                    0L
                } else {
                    System.currentTimeMillis() + MERCY_MS
                }
                prefs.edit().putLong("mercy_until", newUntil).apply()
                customTextEntry.setText(customText)
                updateMercyStatus(mercyStatusText, mercyButton)
            } else if (newText.isNotEmpty()) {
                prefs.edit().putString("custom_replacement_text", newText).apply()
            }
        }

        audioChanceSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    prefs.edit().putInt("audio_chance", progress).apply()
                    updateChanceTexts(audioChanceText, videoChanceText, progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        textChanceSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    prefs.edit().putInt("text_chance", progress).apply()
                    updateTextChanceText(textChanceText, progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        countdownSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    prefs.edit().putInt("countdown_seconds", progress).apply()
                    updateCountdownText(countdownText, progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        closeButton.setOnClickListener {
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) {
            updateTodayCount(findViewById(R.id.todayCountText))
            updateMercyStatus(findViewById(R.id.mercyStatusText), findViewById(R.id.mercyButton))
            updateUpdateStatus(findViewById(R.id.updateStatusText))
        }
    }

    private fun updateTodayCount(textView: TextView) {
        val day = (System.currentTimeMillis() / 86_400_000L).toInt()
        val today = if (prefs.getInt("today_rickroll_day", -1) == day) {
            prefs.getInt("today_rickrolls", 0)
        } else {
            0
        }
        val lifetime = prefs.getInt("lifetime_rickrolls", 0)
        textView.text = "Today: $today rickrolls  •  lifetime: $lifetime"
    }

    private fun updateDelayText(textView: TextView, label: String, delayMs: Long, manualOverride: Boolean) {
        if (manualOverride) {
            textView.text = "$label: Active now (manual)"
            textView.setTextColor(0xFF00AA00.toInt())
            return
        }
        val firstLaunch = prefs.getLong("first_launch_time", System.currentTimeMillis())
        val elapsed = System.currentTimeMillis() - firstLaunch
        val remaining = delayMs - elapsed
        if (remaining <= 0) {
            textView.text = "$label: Active now"
            textView.setTextColor(0xFF00AA00.toInt())
        } else {
            val days = remaining / (24 * 60 * 60 * 1000)
            val hours = (remaining % (24 * 60 * 60 * 1000)) / (60 * 60 * 1000)
            textView.text = "$label: Active in ${days}d ${hours}h"
            textView.setTextColor(0xFFFFAA00.toInt())
        }
    }

    private fun updateChanceTexts(audioText: TextView, videoText: TextView, audioPermille: Int) {
        val audioPercent = audioPermille / 10.0
        val videoPercent = 100.0 - audioPercent
        audioText.text = "${audioPercent}%"
        videoText.text = "Video: ${videoPercent}%"
    }

    private fun updateTextChanceText(textView: TextView, permille: Int) {
        textView.text = "${permille / 10.0}%"
    }

    private fun updateCountdownText(textView: TextView, seconds: Int) {
        textView.text = "${seconds}s"
    }

    private fun updateMercyStatus(textView: TextView, button: Button) {
        val remaining = prefs.getLong("mercy_until", 0L) - System.currentTimeMillis()
        if (remaining > 0) {
            val hours = remaining / (60 * 60 * 1000)
            val minutes = (remaining % (60 * 60 * 1000)) / (60 * 1000)
            textView.text = "Mercy: paused for ${hours}h ${minutes}m"
            textView.setTextColor(0xFFFFAA00.toInt())
            button.text = "Resume now"
        } else {
            textView.text = "Mercy: off"
            textView.setTextColor(0xFF888888.toInt())
            button.text = "Pause everything (24h)"
        }
    }

    private fun updateUpdateStatus(textView: TextView) {
        val last = prefs.getString("last_update_status", "") ?: ""
        if (last.isNotEmpty()) {
            textView.text = last
            return
        }
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            null
        } ?: "?"
        textView.text = "v$version • checks GitHub every 6h"
    }

    private fun updateStatusText(textView: TextView, enabled: Boolean) {
        if (enabled) {
            textView.text = "Rickroll: ON"
            textView.setTextColor(0xFF00AA00.toInt())
        } else {
            textView.text = "Rickroll: OFF"
            textView.setTextColor(0xFFFF4444.toInt())
        }
    }

    private fun updateTextStatusText(textView: TextView, enabled: Boolean) {
        if (enabled) {
            textView.text = "Text Replace: ON"
            textView.setTextColor(0xFF00AA00.toInt())
        } else {
            textView.text = "Text Replace: OFF"
            textView.setTextColor(0xFFFF4444.toInt())
        }
    }

    private fun toggleLauncherIcon(hide: Boolean) {
        val componentName = ComponentName(this, MainActivity::class.java)
        val newState = if (hide) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        packageManager.setComponentEnabledSetting(
            componentName,
            newState,
            PackageManager.DONT_KILL_APP
        )
    }

    companion object {
        private const val SOUND_DELAY_MS = 3L * 24 * 60 * 60 * 1000
        private const val TEXT_DELAY_MS = 7L * 24 * 60 * 60 * 1000
        private const val MERCY_MS = 24L * 60 * 60 * 1000
    }
}
