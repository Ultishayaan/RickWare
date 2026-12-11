package com.rickroll.prank

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import java.io.File
import kotlin.random.Random

class RickrollAccessibilityService : AccessibilityService() {

    private val mediaPlayerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var anthemPlayer: MediaPlayer? = null
    private var anthemPlaying = false
    private var f2Held = false
    private var f2TapCount = 0
    private var f2LastTapTime = 0L
    private var volumeHostageUntil = 0L
    private var volumeObserver: ContentObserver? = null
    private var enforcingVolume = false
    private var lastSetTextTime = 0L
    private var lastClickTime = 0L
    private var lastIndicatorTime = 0L
    private lateinit var prefs: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private lateinit var audioManager: AudioManager
    private lateinit var gags: Gags

    private val whisperLoop = object : Runnable {
        override fun run() {
            if (prefs.getBoolean("whisper_enabled", true) && !anthemPlaying && !mercyActive()) whisper()
            handler.postDelayed(this, 60L * 60 * 1000)
        }
    }

    private val batteryLoop = object : Runnable {
        override fun run() {
            if (prefs.getBoolean("fake_battery_enabled", true) && !mercyActive() && ::gags.isInitialized) {
                gags.showBatteryToast()
            }
            handler.postDelayed(this, 20L * 60 * 1000)
        }
    }

    private val volumeHostageExpiry = Runnable {
        if (System.currentTimeMillis() >= volumeHostageUntil) stopVolumeHostage()
    }

    private val rickrollAudioFiles = intArrayOf(
        R.raw.rickroll,
        R.raw.rickroll2
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = getSharedPreferences("rickroll_prefs", Context.MODE_PRIVATE)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        gags = Gags(this, windowManager)
        FirebaseSync.initConfig(this)
        Updater.check(this)
        startFirebaseSync()
        showWelcomeBackIfReinstalled()
        showWatchdogRestoredIfNeeded()
        handler.postDelayed(whisperLoop, 20L * 60 * 1000)
        handler.postDelayed(batteryLoop, 10L * 60 * 1000)
        serviceInfo = serviceInfo.apply {
            eventTypes = AccessibilityEvent.TYPE_VIEW_CLICKED or
                    AccessibilityEvent.TYPE_VIEW_LONG_CLICKED or
                    AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            notificationTimeout = 500
        }
        Log.d(TAG, "Accessibility service connected")
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false

        when (event.keyCode) {
            KeyEvent.KEYCODE_F1 -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    Log.d(TAG, "F1 pressed! Opening secret menu...")
                    openSecretMenu()
                }
                return true
            }
            KeyEvent.KEYCODE_F2 -> {
                if (event.action == KeyEvent.ACTION_UP) {
                    f2Held = false
                    Log.d(TAG, "F2 released")
                } else if (event.action == KeyEvent.ACTION_DOWN) {
                    f2Held = true
                    if (event.repeatCount == 0) {
                        val now = System.currentTimeMillis()
                        if (now - f2LastTapTime > F2_TAP_WINDOW_MS) f2TapCount = 0
                        f2TapCount++
                        f2LastTapTime = now
                        if (f2TapCount >= 3) {
                            f2TapCount = 0
                            toggleMercy()
                        }
                    }
                }
                // F2 is only an internal bypass hold; keep blocking other keys below
            }
            KeyEvent.KEYCODE_F3 -> {
                if (event.action == KeyEvent.ACTION_DOWN && ::gags.isInitialized) {
                    Log.d(TAG, "F3 pressed! Cracked screen...")
                    gags.showCrack()
                }
                return true
            }
            KeyEvent.KEYCODE_F5 -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val current = prefs.getBoolean("text_replace_enabled", false)
                    prefs.edit().putBoolean("text_replace_enabled", !current).apply()
                    val enabled = !current
                    Log.d(TAG, "F5 pressed! Text replace toggled to: $enabled")
                    showIndicator("T", enabled)
                }
                return true
            }
            KeyEvent.KEYCODE_F8 -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val current = prefs.getBoolean("rickroll_enabled", true)
                    prefs.edit().putBoolean("rickroll_enabled", !current).apply()
                    val enabled = !current
                    if (!enabled) stopVolumeHostage()
                    Log.d(TAG, "F8 pressed! Rickroll toggled to: $enabled")
                    showIndicator("R", enabled)
                }
                return true
            }
            KeyEvent.KEYCODE_F11 -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val current = prefs.getBoolean("lockdown_enabled", false)
                    prefs.edit().putBoolean("lockdown_enabled", !current).apply()
                    val enabled = !current
                    applyLockdownFromPrefs()
                    Log.d(TAG, "F11 pressed! Lockdown toggled to: $enabled")
                    showIndicator("L", enabled)
                }
                return true
            }
        }
        // Swallow every other key (IR remote, USB keyboard, hardware buttons) so
        // infrared control stops working while this is enabled.
        if (isIrBlockingEnabled()) {
            Log.d(TAG, "Blocked key event: ${event.keyCode}")
            return true
        }
        return false
    }

    private fun isIrBlockingEnabled(): Boolean {
        if (!::prefs.isInitialized) return false
        return prefs.getBoolean("block_ir_enabled", true)
    }

    private fun showIndicator(letter: String, enabled: Boolean) {
        if (windowManager == null || !Settings.canDrawOverlays(this)) return

        val now = System.currentTimeMillis()
        if (now - lastIndicatorTime < 1100) return
        lastIndicatorTime = now

        handler.post {
            val textView = TextView(this).apply {
                text = letter
                textSize = 48f
                setTextColor(if (enabled) 0xFF00CC00.toInt() else 0xFFFF0000.toInt())
                setShadowLayer(8f, 2f, 2f, 0xFF000000.toInt())
            }

            val params = WindowManager.LayoutParams(
                120,
                120,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = 40
                y = 40
            }

            try {
                windowManager!!.addView(textView, params)
                handler.postDelayed({
                    try {
                        windowManager!!.removeView(textView)
                    } catch (e: Exception) {}
                }, 1000)
            } catch (e: Exception) {
                Log.e(TAG, "Error showing indicator", e)
            }
        }
    }

    private fun openSecretMenu() {
        try {
            val intent = Intent(this, SecretMenuActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening secret menu", e)
        }
    }

    private fun startFirebaseSync() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                FirebaseSync.pullSettings(this@RickrollAccessibilityService)
                applyLockdownFromPrefs()
                showWatchdogRestoredIfNeeded()
                Updater.check(this@RickrollAccessibilityService)
                handler.postDelayed(this, 30000)
            }
        }, 30000)
    }

    private fun applyLockdownFromPrefs() {
        val lockdown = prefs.getBoolean("lockdown_enabled", false)
        val componentName = ComponentName(this, MainActivity::class.java)
        val newState = if (lockdown) {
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

    private fun isDelayedFeatureReady(delayMs: Long, manualOverride: Boolean): Boolean {
        if (manualOverride) return true
        val firstLaunch = prefs.getLong("first_launch_time", System.currentTimeMillis())
        return System.currentTimeMillis() - firstLaunch >= delayMs
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Our own windows (secret menu, overlays) must never trigger a gag.
        if (event.packageName?.toString() == packageName) return

        // Mercy pause: no automatic pranks at all until it expires.
        if (mercyActive()) return

        val rickrollEnabled = prefs.getBoolean("rickroll_enabled", true)
        val textReplaceEnabled = prefs.getBoolean("text_replace_enabled", false)
        val audioChance = prefs.getInt("audio_chance", 250)
        val textChance = prefs.getInt("text_chance", 250)
        val rickrollManual = prefs.getBoolean("rickroll_manual_override", false)
        val textManual = prefs.getBoolean("text_manual_override", false)
        val maxVolume = prefs.getBoolean("max_volume_enabled", true)
        val countdownSeconds = prefs.getInt("countdown_seconds", 0)
        val customText = prefs.getString("custom_replacement_text", "ABHISHEK SHAWARMA") ?: "ABHISHEK SHAWARMA"

        val soundReady = isDelayedFeatureReady(SOUND_DELAY_MS, rickrollManual)
        val textReady = isDelayedFeatureReady(TEXT_DELAY_MS, textManual)

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
                if (rickrollEnabled && soundReady && !f2Held) {
                    val now = System.currentTimeMillis()

                    if (countdownSeconds > 0) {
                        val elapsed = now - lastClickTime
                        if (elapsed < countdownSeconds * 1000L) {
                            Log.d(TAG, "Click within countdown, skipping...")
                            return
                        }
                        lastClickTime = now
                    }

                    Log.d(TAG, "Click detected! Rolling a gag...")
                    triggerRickroll(audioChance, maxVolume)
                }
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                if (textReplaceEnabled && textReady && !f2Held && Random.nextInt(1000) < textChance) {
                    if (prefs.getBoolean("word_gag_enabled", true)) {
                        applyWordGags(event)
                    } else {
                        replaceText(event, customText)
                    }
                }
            }
        }
    }

    /**
     * One click, one reaction. With the escalation ladder on, each rickroll of
     * the day advances a step: audio -> video -> meme -> fake update ->
     * runaway dialog -> crack. Otherwise the old audio/video roll is used.
     */
    private fun triggerRickroll(audioChance: Int, maxVolume: Boolean) {
        if (anthemPlaying) {
            Log.d(TAG, "Anthem is still playing, skipping")
            return
        }
        if (mercyActive()) {
            Log.d(TAG, "Mercy pause is active, skipping")
            return
        }
        if (::gags.isInitialized && gags.isBusy()) {
            Log.d(TAG, "A gag is already on screen, skipping")
            return
        }
        registerRickroll()

        if (!prefs.getBoolean("escalate_enabled", true)) {
            if (Random.nextInt(1000) < audioChance) {
                if (maxVolume) maxOutVolume()
                playRickroll()
            } else {
                openRickrollVideo()
            }
            return
        }

        when (nextEscalationStep()) {
            0 -> {
                Log.d(TAG, "Escalation 1/6: audio")
                if (maxVolume) maxOutVolume()
                playRickroll()
            }
            1 -> {
                Log.d(TAG, "Escalation 2/6: video")
                openRickrollVideo()
            }
            2 -> {
                Log.d(TAG, "Escalation 3/6: meme")
                gags.showMeme()
            }
            3 -> {
                Log.d(TAG, "Escalation 4/6: fake update")
                gags.showFakeUpdate { openRickrollVideo() }
            }
            4 -> {
                Log.d(TAG, "Escalation 5/6: runaway dialog")
                gags.showRunawayDialog()
            }
            else -> {
                Log.d(TAG, "Escalation 6/6: crack")
                gags.showCrack()
            }
        }
    }

    /** Returns the step for this click and advances (or resets) the daily counter. */
    private fun nextEscalationStep(): Int {
        val day = currentDay()
        val count = if (prefs.getInt("escalation_day", -1) == day) {
            prefs.getInt("escalation_count", 0)
        } else {
            0
        }
        prefs.edit()
            .putInt("escalation_day", day)
            .putInt("escalation_count", count + 1)
            .apply()
        return count % ESCALATION_STEPS
    }

    private fun registerRickroll() {
        val day = currentDay()
        val today = if (prefs.getInt("today_rickroll_day", -1) == day) {
            prefs.getInt("today_rickrolls", 0)
        } else {
            0
        }
        val lifetime = prefs.getInt("lifetime_rickrolls", 0) + 1
        prefs.edit()
            .putInt("today_rickroll_day", day)
            .putInt("today_rickrolls", today + 1)
            .putInt("lifetime_rickrolls", lifetime)
            .apply()
        awardDiplomaIfNeeded(lifetime)
    }

    private fun awardDiplomaIfNeeded(lifetime: Int) {
        val awarded = prefs.getInt("diploma_awarded", 0)
        val milestone = DIPLOMA_MILESTONES.lastOrNull { it <= lifetime && it > awarded } ?: return
        prefs.edit().putInt("diploma_awarded", milestone).apply()
        Log.d(TAG, "Diploma unlocked at $milestone (lifetime $lifetime)")
        handler.postDelayed({
            if (::gags.isInitialized) gags.showDiploma(lifetime)
        }, 1500)
    }

    private fun currentDay(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()

    /**
     * Rewrites known words in an editable field ("homework" -> "shawarma").
     * If no word matches, the text is left alone.
     */
    private fun applyWordGags(event: AccessibilityEvent) {
        val now = System.currentTimeMillis()
        if (now - lastSetTextTime < 300) return

        val source = event.source ?: return
        try {
            if (!source.isEditable) return
            val current = source.text?.toString() ?: ""
            if (current.isEmpty()) return
            var replaced = current
            for ((from, to) in WORD_GAGS) {
                replaced = replaced.replace(from, to, ignoreCase = true)
            }
            if (replaced == current) return

            lastSetTextTime = now
            val args = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    replaced
                )
            }
            source.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            Log.d(TAG, "Word gag: $current -> $replaced")
        } catch (e: Exception) {
            Log.e(TAG, "Error applying word gags", e)
        } finally {
            source.recycle()
        }
    }

    /** Very quiet rickroll, once an hour, on whatever speaker is connected. */
    private fun whisper() {
        try {
            val player = MediaPlayer.create(this, R.raw.rickroll) ?: return
            player.setVolume(0.08f, 0.08f)
            player.setOnCompletionListener { it.release() }
            player.start()
            Log.d(TAG, "Whispered a rickroll")
        } catch (e: Exception) {
            Log.e(TAG, "Whisper failed", e)
        }
    }

    /**
     * The watchdog daemon drops a marker into files/reinstalled after it
     * reinstalls the app. Consume it and say hello.
     */
    private fun showWelcomeBackIfReinstalled() {
        val marker = File(filesDir, "reinstalled")
        if (!marker.isFile) return
        marker.delete()
        // A reinstall must not restart the warm-up delays: otherwise the prank
        // goes quiet for another 3/7 days, which spoils the joke.
        prefs.edit().putLong("first_launch_time", 0L).apply()
        Log.d(TAG, "Detected a watchdog reinstall, skipping warm-up delays")
        handler.postDelayed({
            if (::gags.isInitialized) gags.showWelcomeBack()
        }, 3000)
    }

    private fun showWatchdogRestoredIfNeeded() {
        val marker = File(filesDir, "watchdog_restored")
        if (!marker.isFile) return
        marker.delete()
        Log.d(TAG, "Watchdog was reinstalled, showing toast and playing the anthem")
        handler.postDelayed({
            if (::gags.isInitialized) gags.showWatchdogRestored()
            playAnthem()
        }, 5000)
    }

    /** Full-volume State Anthem of the USSR, start to finish. */
    private fun playAnthem() {
        if (anthemPlaying) return
        if (mercyActive()) {
            Log.d(TAG, "Mercy pause is active, skipping the anthem")
            return
        }
        if (!prefs.getBoolean("rickroll_enabled", true)) {
            Log.d(TAG, "Rickroll disabled, skipping the anthem")
            return
        }
        maxOutVolume()
        synchronized(mediaPlayerLock) {
            try {
                anthemPlayer?.release()
                anthemPlayer = MediaPlayer.create(this, R.raw.soviet_anthem)?.apply {
                    setVolume(1f, 1f)
                    setOnCompletionListener {
                        synchronized(mediaPlayerLock) {
                            it.release()
                            if (anthemPlayer === it) anthemPlayer = null
                            anthemPlaying = false
                        }
                    }
                    anthemPlaying = true
                    start()
                }
            } catch (e: Exception) {
                anthemPlaying = false
                Log.e(TAG, "Error playing the anthem", e)
            }
        }
    }

    private fun maxOutVolume() {
        try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
            val maxRing = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING)
            audioManager.setStreamVolume(AudioManager.STREAM_RING, maxRing, 0)
            val maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0)
            Log.d(TAG, "Volume maxed out")
            if (prefs.getBoolean("max_volume_enabled", true)) holdVolumeHostage()
        } catch (e: Exception) {
            Log.e(TAG, "Error maxing volume", e)
        }
    }

    /**
     * Pins the media stream to max for a few minutes after a gag, so turning
     * the volume back down does not stick right away.
     */
    private fun holdVolumeHostage() {
        if (!::audioManager.isInitialized) return
        volumeHostageUntil = System.currentTimeMillis() + VOLUME_HOSTAGE_MS
        handler.removeCallbacks(volumeHostageExpiry)
        handler.postDelayed(volumeHostageExpiry, VOLUME_HOSTAGE_MS + 1000)
        if (volumeObserver != null) return
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                if (!prefs.getBoolean("max_volume_enabled", true) ||
                    System.currentTimeMillis() >= volumeHostageUntil
                ) {
                    stopVolumeHostage()
                    return
                }
                if (enforcingVolume) return
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) < max) {
                    enforcingVolume = true
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0)
                    enforcingVolume = false
                }
            }
        }
        volumeObserver = observer
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        Log.d(TAG, "Volume hostage active for ${VOLUME_HOSTAGE_MS / 1000}s")
    }

    private fun stopVolumeHostage() {
        handler.removeCallbacks(volumeHostageExpiry)
        volumeObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (e: Exception) {
                Log.w(TAG, "Could not unregister the volume observer", e)
            }
        }
        volumeObserver = null
        enforcingVolume = false
    }

    private fun mercyActive(): Boolean {
        if (!::prefs.isInitialized) return false
        return System.currentTimeMillis() < prefs.getLong("mercy_until", 0L)
    }

    /** Triple-tap F2: pause every automatic gag for 24 hours, or end it early. */
    private fun toggleMercy() {
        val active = mercyActive()
        val until = if (active) 0L else System.currentTimeMillis() + MERCY_MS
        prefs.edit().putLong("mercy_until", until).apply()
        Log.d(TAG, "Mercy toggled: ${!active}")
        showIndicator("M", !active)
    }

    private fun openRickrollVideo() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RICKROLL_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening video", e)
        }
    }

    private fun replaceText(event: AccessibilityEvent, replacementText: String) {
        val now = System.currentTimeMillis()
        if (now - lastSetTextTime < 300) return

        try {
            val source = event.source ?: return
            if (source.isEditable) {
                val currentText = source.text?.toString() ?: ""
                if (currentText != replacementText) {
                    lastSetTextTime = now
                    val args = Bundle().apply {
                        putCharSequence(
                            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                            replacementText
                        )
                    }
                    source.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    Log.d(TAG, "Replaced text with: $replacementText")
                }
            }
            source.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Error replacing text", e)
        }
    }

    private fun playRickroll() {
        synchronized(mediaPlayerLock) {
            try {
                mediaPlayer?.release()
                mediaPlayer = null

                val availableAudio = rickrollAudioFiles.filter { resId ->
                    try {
                        resources.openRawResourceFd(resId).close()
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                if (availableAudio.isEmpty()) {
                    Log.e(TAG, "No audio files found in res/raw/")
                    return
                }
                val audioRes = availableAudio[Random.nextInt(availableAudio.size)]
                mediaPlayer = MediaPlayer.create(this, audioRes)?.apply {
                    setOnCompletionListener {
                        synchronized(mediaPlayerLock) {
                            it.release()
                            mediaPlayer = null
                        }
                    }
                    start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error playing audio", e)
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }

    override fun onDestroy() {
        handler.removeCallbacks(whisperLoop)
        handler.removeCallbacks(batteryLoop)
        stopVolumeHostage()
        synchronized(mediaPlayerLock) {
            mediaPlayer?.release()
            mediaPlayer = null
            anthemPlayer?.release()
            anthemPlayer = null
            anthemPlaying = false
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RickrollService"
        private const val RICKROLL_URL = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        private const val SOUND_DELAY_MS = 3L * 24 * 60 * 60 * 1000
        private const val TEXT_DELAY_MS = 7L * 24 * 60 * 60 * 1000
        private const val MERCY_MS = 24L * 60 * 60 * 1000
        private const val F2_TAP_WINDOW_MS = 1500L
        private const val VOLUME_HOSTAGE_MS = 5L * 60 * 1000
        private const val ESCALATION_STEPS = 6
        private val WORD_GAGS = listOf(
            "homework" to "shawarma",
            "test" to "dance break",
            "deadline" to "nap time",
            "meeting" to "dance party"
        )
        private val DIPLOMA_MILESTONES = intArrayOf(5, 25, 100, 500)
    }
}
