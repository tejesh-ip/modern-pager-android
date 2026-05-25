package com.modernpager.controller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.TelephonyManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat

class HapticNotificationService : NotificationListenerService() {
    
    private val TAG = "HapticNotificationService"
    
    // Connection to MainActivity for sending haptic patterns
    private var mainActivity: MainActivity? = null
    private var isBound = false
    
    // Phone vibrator for direct haptic feedback when app is killed
    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private val ringRelayHandler = Handler(Looper.getMainLooper())
    private var ringingRelayActive = false
    private var ringingRelayPattern: String = "Urgent"
    private val ringingRelayRunnable = object : Runnable {
        override fun run() {
            if (!ringingRelayActive) return
            val stillRinging = try {
                val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                tm.callState == TelephonyManager.CALL_STATE_RINGING
            } catch (_: Exception) {
                false
            }
            if (!stillRinging) {
                stopRingingRelay()
                return
            }
            sendHapticPattern(ringingRelayPattern)
            ringRelayHandler.postDelayed(this, 1800)
        }
    }
    
    // Broadcast receiver for foreground service control
    private val foregroundServiceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.modernpager.START_FOREGROUND_SERVICE") {
                Log.d(TAG, "🚀 Received request to start foreground service")
                startForegroundServiceIfNeeded()
            }
        }
    }
    
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            // For now, we'll use static methods or broadcast approach
            Log.d(TAG, "Service connected")
        }
        
        override fun onServiceDisconnected(name: ComponentName?) {
            Log.d(TAG, "Service disconnected")
            isBound = false
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "📡 Haptic Notification Service created")
        
        // Register broadcast receiver for foreground service control
        val filter = IntentFilter("com.modernpager.START_FOREGROUND_SERVICE")
        registerReceiver(foregroundServiceReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        
        // Start as foreground service to ensure survival when app is killed
        startForegroundServiceIfNeeded()
        
        // Start BLE background service to maintain ESP32 connection
        startBleBackgroundService()
        
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "✅ Notification listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "⚠️ Notification listener disconnected")
    }
    
    private fun startForegroundServiceIfNeeded() {
        val channelId = "haptic_service_channel_v2" // Updated channel for proper importance
        
        // Create notification channel for Android 8.0+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ModernPager Background Service",
                NotificationManager.IMPORTANCE_DEFAULT // Default importance for persistent service
            ).apply {
                description = "Keeps ModernPager running to detect notifications"
                setShowBadge(false)
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
        
        // Create intent to open main activity when notification is tapped
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, 
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )
        
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("ModernPager Active")
            .setContentText("Monitoring notifications for haptic feedback")
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Using system icon for now
            .setContentIntent(pendingIntent)
            .setOngoing(true) // Persistent notification
            .setPriority(NotificationCompat.PRIORITY_DEFAULT) // Match channel importance
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setShowWhen(false)
            .setAutoCancel(false)
            .build()
            
        startForeground(1001, notification)
        Log.d(TAG, "🔄 Started foreground service for reliable background operation")
    }
    
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification
        val packageName = sbn.packageName
        
        // Check if this app is enabled in user preferences
        if (!isAppEnabledForHaptics(packageName)) {
            return
        }
        
        val extras = notification.extras
        
        // Extract notification details
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""

        if (isDialerPackage(packageName) && !isIncomingCallNotification(notification, title, text, subText)) {
            Log.d(TAG, "📵 Ignoring non-incoming call dialer notification")
            return
        }

        // Determine haptic pattern based on app default + per-app override rules
        val patternName = selectPatternForNotification(packageName, title, text, subText, notification)
        
        if (patternName != null) {
            Log.d(TAG, "🎵 Relay: $packageName -> $patternName")
            sendHapticPattern(patternName)
            if (isDialerPackage(packageName) && isIncomingCallNotification(notification, title, text, subText)) {
                startRingingRelay(patternName)
            }
        }
    }

    
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (isDialerPackage(sbn.packageName)) {
            stopRingingRelay()
        }
    }
    
    private fun startBleBackgroundService() {
        try {
            val bleServiceIntent = Intent(this, BleBackgroundService::class.java)
            startForegroundService(bleServiceIntent)
            Log.d(TAG, "🚀 Started BLE background service for ESP32 connection")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start BLE background service: ${e.message}", e)
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        stopRingingRelay()
        try {
            unregisterReceiver(foregroundServiceReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unregister receiver: ${e.message}")
        }
        Log.d(TAG, "📡 Haptic Notification Service destroyed")
    }

    private fun startRingingRelay(patternName: String) {
        ringingRelayPattern = patternName
        if (ringingRelayActive) return
        ringingRelayActive = true
        ringRelayHandler.postDelayed(ringingRelayRunnable, 1800)
    }

    private fun stopRingingRelay() {
        ringingRelayActive = false
        ringRelayHandler.removeCallbacks(ringingRelayRunnable)
    }
    
    private fun selectPatternForNotification(
        packageName: String,
        title: String, 
        text: String,
        subText: String,
        notification: Notification
    ): String? {
        val overridePattern = getOverridePattern(packageName, title, text, subText)
        if (overridePattern != null) {
            Log.d(TAG, "   → Rule override matched, pattern: $overridePattern")
            return overridePattern
        }

        if (packageName == "com.google.android.dialer" || packageName == "com.android.dialer" || packageName == "com.android.server.telecom") {
            return "Urgent"
        }

        return getUserPreferredPattern(packageName)
    }

    private fun getOverridePattern(packageName: String, title: String, text: String, subText: String): String? {
        val prefs = getSharedPreferences("app_selections", Context.MODE_PRIVATE)
        val key = "${normalizedPackageKey(packageName)}_pattern_overrides"
        val raw = prefs.getString(key, "") ?: ""
        if (raw.isBlank()) return null

        val haystack = "${title.lowercase()} ${text.lowercase()} ${subText.lowercase()}"
        val rules = raw.lines().map { it.trim() }.filter { it.contains("=") }

        for (rule in rules) {
            val parts = rule.split('=', limit = 2)
            if (parts.size != 2) continue
            val key = parts[0].trim().lowercase()
            val pattern = parts[1].trim()
            if (key.isNotEmpty() && pattern.isNotEmpty() && haystack.contains(key)) {
                return pattern
            }
        }
        return null
    }
    
    private fun sendHapticPattern(patternName: String) {
        // Ensure BLE service is alive and deliver pattern directly
        val bleIntent = Intent(this, BleBackgroundService::class.java).apply {
            action = BleBackgroundService.ACTION_SEND_PATTERN
            putExtra(BleBackgroundService.EXTRA_PATTERN_NAME, patternName)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(bleIntent)
        } else {
            startService(bleIntent)
        }
        
        Log.d(TAG, "📡 Sent haptic pattern to BLE service: $patternName")
        
        // Do not vibrate phone for real notifications.
        // Phone haptics are reserved for explicit in-app playground/tests only.
    }

    private fun isDialerPackage(packageName: String): Boolean {
        return packageName == "com.google.android.dialer" ||
            packageName == "com.android.dialer" ||
            packageName == "com.android.server.telecom"
    }

    private fun isIncomingCallNotification(
        notification: Notification,
        title: String,
        text: String,
        subText: String
    ): Boolean {
        val category = notification.category
        val extrasText = "${title.lowercase()} ${text.lowercase()} ${subText.lowercase()}"

        val hasIncomingKeyword = listOf("incoming", "calling", "is calling", "ringing", "answer", "decline")
            .any { extrasText.contains(it) }
        val hasOutgoingKeyword = listOf("ongoing", "in call", "speaker", "mute", "unmute", "dialing", "call ended")
            .any { extrasText.contains(it) }

        val telephonyRinging = try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            tm.callState == TelephonyManager.CALL_STATE_RINGING
        } catch (_: Exception) {
            false
        }

        if (telephonyRinging) return true
        if (hasOutgoingKeyword) return false
        if (category == Notification.CATEGORY_CALL && hasIncomingKeyword) return true
        return false
    }
    
    private fun playPhoneHapticPattern(patternName: String) {
        try {
            Log.d(TAG, "📱 Starting phone vibration for pattern: $patternName")
            
            // Check if vibrator is available
            if (!vibrator.hasVibrator()) {
                Log.e(TAG, "📱 Device has no vibrator!")
                return
            }
            
            val pattern = getPhoneVibratorPattern(patternName)
            Log.d(TAG, "📱 Pattern timing: ${pattern.first.joinToString()}")
            Log.d(TAG, "📱 Pattern amplitude: ${pattern.second.joinToString()}")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (pattern.first.isNotEmpty()) {
                    Log.d(TAG, "📱 Using VibrationEffect.createWaveform")
                    val effect = VibrationEffect.createWaveform(pattern.first, pattern.second, -1)
                    vibrator.vibrate(effect)
                    Log.d(TAG, "📱 VibrationEffect.vibrate() called successfully")
                } else {
                    Log.d(TAG, "📱 Using fallback VibrationEffect.createOneShot")
                    vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                    Log.d(TAG, "📱 Fallback vibration called successfully")
                }
            } else {
                Log.d(TAG, "📱 Using legacy vibrator.vibrate")
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern.first, -1)
                Log.d(TAG, "📱 Legacy vibration called successfully")
            }
            
            Log.d(TAG, "📱 Phone vibration completed for: $patternName")
        } catch (e: SecurityException) {
            Log.e(TAG, "📱 Phone haptic SecurityException: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "📱 Phone haptic failed: ${e.message}", e)
        }
    }
    
    private fun getPhoneVibratorPattern(patternName: String): Pair<LongArray, IntArray> {
        return when (patternName) {
            "Short Pulse" -> Pair(longArrayOf(0, 100), intArrayOf(0, 255))
            
            "Double Tap" -> Pair(
                longArrayOf(0, 250, 300, 250), 
                intArrayOf(0, 255, 0, 255)
            )
            
            "Long Buzz" -> Pair(longArrayOf(0, 600), intArrayOf(0, 255))
            
            "Heartbeat" -> Pair(
                longArrayOf(0, 200, 200, 200), 
                intArrayOf(0, 255, 0, 255)
            )
            
            "WhatsApp Message" -> Pair(
                longArrayOf(0, 120, 100, 80), 
                intArrayOf(0, 180, 0, 150)
            )
            
            "WhatsApp Mention" -> Pair(
                longArrayOf(0, 150, 100, 100, 100, 200), 
                intArrayOf(0, 255, 0, 200, 0, 220)
            )
            
            "Slack Message" -> Pair(
                longArrayOf(0, 100, 120, 180), 
                intArrayOf(0, 160, 0, 200)
            )
            
            "Slack Mention" -> Pair(
                longArrayOf(0, 80, 80, 200), 
                intArrayOf(0, 255, 0, 200)
            )
            
            "Urgent" -> Pair(
                longArrayOf(0, 100, 80, 100, 80, 300), 
                intArrayOf(0, 255, 0, 255, 0, 255)
            )
            
            // Missing patterns that might be returned by pattern selection
            "Emergency" -> Pair(
                longArrayOf(0, 150, 100, 150, 100, 150), 
                intArrayOf(0, 255, 0, 255, 0, 255)
            )
            
            "WhatsApp Group" -> Pair(
                longArrayOf(0, 120, 100, 80), 
                intArrayOf(0, 180, 0, 150)
            )
            
            "WhatsApp Important Group" -> Pair(
                longArrayOf(0, 150, 80, 150, 80, 150), 
                intArrayOf(0, 255, 0, 220, 0, 255)
            )
            
            else -> Pair(longArrayOf(0, 200), intArrayOf(0, 200)) // Default fallback
        }
    }
    
    private fun isAppEnabledForHaptics(packageName: String): Boolean {
        val prefs = getSharedPreferences("app_selections", Context.MODE_PRIVATE)
        return prefs.getBoolean(normalizedPackageKey(packageName), false)
    }
    
    private fun getUserPreferredPattern(packageName: String): String {
        val prefs = getSharedPreferences("app_selections", Context.MODE_PRIVATE)
        return prefs.getString("${normalizedPackageKey(packageName)}_pattern", "Short Pulse") ?: "Short Pulse"
    }

    private fun normalizedPackageKey(packageName: String): String {
        return when (packageName) {
            "com.whatsapp.w4b" -> "com.whatsapp"
            "com.android.dialer", "com.android.server.telecom" -> "com.google.android.dialer"
            else -> packageName
        }
    }
}
