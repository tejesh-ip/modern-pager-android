package com.modernpager.controller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.modernpager.controller.patterns.CustomPatternStore
import androidx.core.app.NotificationCompat

// Local Step data class for BLE service
private data class BleStep(
    val type: String,       // "vibrate" or "pause"
    val duration: Int,      // Duration in milliseconds
    val start: Int = 0,     // Start intensity (0-255, for vibrate only)
    val end: Int = 0        // End intensity (0-255, for vibrate only)
)

class BleBackgroundService : Service() {
    
    companion object {
        private const val TAG = "BleBackgroundService"
        private const val FOREGROUND_ID = 1002
        private const val CHANNEL_ID = "ble_background_channel"
        const val ACTION_SEND_PATTERN = "com.modernpager.action.SEND_PATTERN"
        const val ACTION_SEND_PAYLOAD = "com.modernpager.action.SEND_PAYLOAD"
        const val EXTRA_PATTERN_NAME = "pattern_name"
        const val EXTRA_PAYLOAD = "payload"
        
        // ESP32 UUIDs
        private const val HAPTIC_UUID = "12345678-1234-5678-1234-56789abcdef1"
        private const val STATUS_UUID = "12345678-1234-5678-1234-56789abcdef2"
    }
    
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var gatt: BluetoothGatt? = null
    private var hapticCharacteristic: BluetoothGattCharacteristic? = null
    private var statusCharacteristic: BluetoothGattCharacteristic? = null
    private var isConnected = false
    private var isConnecting = false
    private var reconnectScheduled = false
    private val reconnectHandler = Handler(Looper.getMainLooper())
    private val connectTimeoutMs = 12000L
    private var pendingPayload: ByteArray? = null
    private var retryCount = 0
    private val maxRetryCount = 3
    private var isScanning = false
    private val connectTimeoutRunnable = Runnable {
        if (isConnecting && !isConnected) {
            Log.w(TAG, "Connect timeout reached; resetting GATT and retrying")
            isConnecting = false
            try {
                gatt?.disconnect()
                gatt?.close()
            } catch (_: Exception) {
            }
            gatt = null
            hapticCharacteristic = null
            statusCharacteristic = null
            broadcastConnectionState("DISCONNECTED")
            scheduleReconnect(3000)
        }
    }

    private val discoveryNameHints = listOf("esp32", "modern", "pager", "haptic")

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = (device.name ?: result.scanRecord?.deviceName ?: "").trim()
            val nameLower = name.lowercase()
            val looksLikePager = nameLower.isNotEmpty() && discoveryNameHints.any { nameLower.contains(it) }
            val hasStrongSignal = result.rssi > -65
            if (!looksLikePager && !hasStrongSignal) return

            Log.d(TAG, "🔎 Found candidate BLE device: $name (${device.address})")
            stopDeviceDiscovery()

            val prefs = getSharedPreferences("modern_pager_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString("last_device_address", device.address).apply()

            connectToAddress(device.address)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            Log.e(TAG, "BLE discovery failed: code=$errorCode")
            scheduleReconnect(5000)
        }
    }
    
    // Broadcast receiver for haptic pattern requests
    private val hapticPatternReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.modernpager.HAPTIC_PATTERN") {
                val patternName = intent.getStringExtra("pattern_name")
                if (patternName != null) {
                    Log.d(TAG, "🎯 Received haptic pattern request: $patternName")
                    sendHapticPattern(patternName)
                }
            } else if (intent?.action == "com.modernpager.HAPTIC_PAYLOAD") {
                val payload = intent.getByteArrayExtra("payload")
                if (payload != null) {
                    Log.d(TAG, "🎯 Received raw haptic payload request")
                    sendRawPayload(payload)
                }
            }
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "🚀 BLE Background Service created")
        
        // Initialize Bluetooth
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        
        // Register for haptic pattern broadcasts
        val filter = IntentFilter()
        filter.addAction("com.modernpager.HAPTIC_PATTERN")
        filter.addAction("com.modernpager.HAPTIC_PAYLOAD")
        registerReceiver(hapticPatternReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        
        // Create foreground notification
        createNotificationChannel()
        val notification = createNotification()
        startForeground(FOREGROUND_ID, notification)
        
        // Connect to ESP32
        connectToLastDevice()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "📡 Service started")

        when (intent?.action) {
            ACTION_SEND_PATTERN -> {
                val patternName = intent.getStringExtra(EXTRA_PATTERN_NAME)
                if (!patternName.isNullOrBlank()) {
                    Log.d(TAG, "📨 Received direct pattern action: $patternName")
                    sendHapticPattern(patternName)
                }
            }
            ACTION_SEND_PAYLOAD -> {
                val payload = intent.getByteArrayExtra(EXTRA_PAYLOAD)
                if (payload != null) {
                    Log.d(TAG, "📨 Received direct payload action (${payload.size} bytes)")
                    sendRawPayload(payload)
                }
            }
        }
        
        // Always broadcast current state when someone starts or pings the service
        if (isConnected) {
            broadcastConnectionState("CONNECTED")
        } else {
            if (gatt == null && !isConnecting) {
                broadcastConnectionState("CONNECTING")
                connectToLastDevice()
            } else {
                broadcastConnectionState("DISCONNECTED")
            }
        }
        
        return START_STICKY // Restart if killed
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "💀 BLE Background Service destroyed")
        
        try {
            unregisterReceiver(hapticPatternReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unregister receiver: ${e.message}")
        }

        stopDeviceDiscovery()
        
        gatt?.disconnect()
        gatt?.close()
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ESP32 Connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Maintains connection to ESP32 haptic device"
                setShowBadge(false)
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ESP32 Connected")
            .setContentText("Haptic device ready for notifications")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setShowWhen(false)
            .setAutoCancel(false)
            .build()
    }
    
    private fun connectToLastDevice() {
        if (isConnected || isConnecting) {
            Log.d(TAG, "Skipping connect: isConnected=$isConnected isConnecting=$isConnecting")
            return
        }

        val prefs = getSharedPreferences("modern_pager_prefs", Context.MODE_PRIVATE)
        val deviceAddress = prefs.getString("bound_device_address", null)
            ?: prefs.getString("last_device_address", null)
        
        if (deviceAddress == null) {
            Log.w(TAG, "No saved device to connect to; starting BLE discovery")
            discoverAndConnect()
            return
        }

        connectToAddress(deviceAddress)
    }

    private fun connectToAddress(deviceAddress: String) {
        try {
            reconnectHandler.removeCallbacksAndMessages(null)
            reconnectScheduled = false
            isConnecting = true

            getSharedPreferences("modern_pager_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("last_device_address", deviceAddress)
                .apply()

            gatt?.close()
            gatt = null
            hapticCharacteristic = null
            statusCharacteristic = null

            val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
            Log.d(TAG, "🔌 Connecting to ESP32: ${device.address}")
            gatt = device.connectGatt(this, false, gattCallback)
            reconnectHandler.postDelayed(connectTimeoutRunnable, connectTimeoutMs)
        } catch (e: Exception) {
            isConnecting = false
            Log.e(TAG, "Failed to connect to ESP32: ${e.message}", e)
            scheduleReconnect(5000)
        }
    }

    private fun discoverAndConnect() {
        if (isScanning || isConnected || isConnecting) return
        val scanner = bluetoothAdapter.bluetoothLeScanner
        if (scanner == null) {
            Log.e(TAG, "BLE scanner unavailable")
            scheduleReconnect(5000)
            return
        }

        try {
            isScanning = true
            broadcastConnectionState("CONNECTING")
            scanner.startScan(scanCallback)
            Log.d(TAG, "🔎 BLE discovery started for ESP32-like names")
            reconnectHandler.postDelayed({
                if (isScanning && !isConnected && !isConnecting) {
                    stopDeviceDiscovery()
                    Log.w(TAG, "BLE discovery timed out without candidate device")
                    scheduleReconnect(5000)
                }
            }, 10000)
        } catch (e: Exception) {
            isScanning = false
            Log.e(TAG, "Failed to start BLE discovery: ${e.message}", e)
            scheduleReconnect(5000)
        }
    }

    private fun stopDeviceDiscovery() {
        if (!isScanning) return
        try {
            bluetoothAdapter.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        isScanning = false
    }
    
    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (gatt != this@BleBackgroundService.gatt) {
                Log.w(TAG, "Ignoring stale GATT callback")
                gatt.close()
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    reconnectHandler.removeCallbacks(connectTimeoutRunnable)
                    isConnected = true
                    isConnecting = false
                    reconnectScheduled = false
                    retryCount = 0
                    getSharedPreferences("modern_pager_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .putString("bound_device_address", gatt.device.address)
                        .putString("last_device_address", gatt.device.address)
                        .apply()
                    Log.d(TAG, "✅ ESP32 connected! Requesting MTU 512...")
                    // Request maximum MTU (Android clamps to 247 max) to allow large haptic payloads (>20 bytes)
                    gatt.requestMtu(512)
                    broadcastConnectionState("CONNECTING")
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    reconnectHandler.removeCallbacks(connectTimeoutRunnable)
                    isConnected = false
                    isConnecting = false
                    hapticCharacteristic = null
                    statusCharacteristic = null
                    Log.w(TAG, "❌ ESP32 disconnected")
                    broadcastConnectionState("DISCONNECTED")
                    scheduleReconnect(5000)
                }
            }
        }
        
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            super.onMtuChanged(gatt, mtu, status)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "✅ MTU negotiated successfully: $mtu bytes. Discovering services...")
            } else {
                Log.e(TAG, "❌ MTU negotiation failed (status $status), attempting service discovery anyway...")
            }
            gatt.discoverServices()
        }
        
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "🔍 Services discovered")
                
                // Find our custom service and characteristics
                for (service in gatt.services) {
                    Log.d(TAG, "🔍 Service: ${service.uuid}")
                    
                    for (characteristic in service.characteristics) {
                        when (characteristic.uuid.toString().uppercase()) {
                            HAPTIC_UUID.uppercase() -> {
                                hapticCharacteristic = characteristic
                                Log.d(TAG, "✅ Found haptic characteristic")
                            }
                            STATUS_UUID.uppercase() -> {
                                statusCharacteristic = characteristic
                                Log.d(TAG, "✅ Found status characteristic")
                                // Enable notifications for status updates
                                enableNotifications(characteristic)
                            }
                        }
                    }
                }
                
                if (hapticCharacteristic != null) {
                    Log.d(TAG, "🎉 ESP32 fully connected and ready!")
                    broadcastConnectionState("CONNECTED")
                    pendingPayload?.let {
                        Log.d(TAG, "🔁 Sending pending payload after reconnect")
                        val payloadToRetry = it
                        pendingPayload = null
                        sendRawPayload(payloadToRetry)
                    }
                }
            }
        }
        
        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "✅ Haptic pattern sent successfully")
                retryCount = 0
            } else {
                Log.e(TAG, "❌ Failed to send haptic pattern: $status")
                scheduleReconnectAndRetry()
            }
        }
    }
    
    private fun broadcastConnectionState(state: String) {
        val intent = Intent("com.modernpager.BLE_STATE")
        intent.putExtra("state", state)
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }
    
    private fun enableNotifications(characteristic: BluetoothGattCharacteristic) {
        val descriptor = characteristic.getDescriptor(
            java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        )
        descriptor?.let {
            it.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt?.writeDescriptor(it)
        }
    }
    
    private fun sendHapticPattern(patternName: String) {
        val payload = patternToPayload(patternName)
        sendRawPayload(payload)
    }

    private fun sendRawPayload(payload: ByteArray) {
        if (!isConnected || hapticCharacteristic == null) {
            Log.w(TAG, "ESP32 not connected, cannot send haptic payload")
            pendingPayload = payload
            scheduleReconnectAndRetry()
            return
        }
        
        try {
            hapticCharacteristic?.let { characteristic ->
                val payloadPreview = payload.take(16).joinToString(" ") { b -> "%02X".format(b) }
                Log.d(
                    TAG,
                    "🧪 Write attempt -> uuid=${characteristic.uuid}, bytes=${payload.size}, preview=$payloadPreview"
                )
                characteristic.value = payload
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                val success = gatt?.writeCharacteristic(characteristic) ?: false
                Log.d(TAG, "📤 Sent haptic payload: ${if (success) "success" else "failed"}")
                if (!success) {
                    pendingPayload = payload
                    scheduleReconnectAndRetry()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send haptic payload: ${e.message}", e)
            pendingPayload = payload
            scheduleReconnectAndRetry()
        }
    }

    private fun scheduleReconnectAndRetry() {
        if (retryCount >= maxRetryCount) {
            Log.e(TAG, "❌ Max reconnect retry attempts reached; dropping pending payload")
            pendingPayload = null
            return
        }

        retryCount += 1
        val delayMs = (retryCount * 2000L).coerceAtMost(6000L)
        Log.w(TAG, "🔄 Scheduling reconnect attempt $retryCount/$maxRetryCount in ${delayMs}ms")

        scheduleReconnect(delayMs)
    }

    private fun scheduleReconnect(delayMs: Long) {
        if (isConnected || isConnecting || reconnectScheduled) {
            return
        }
        reconnectScheduled = true
        reconnectHandler.postDelayed({
            reconnectScheduled = false
            connectToLastDevice()
        }, delayMs)
    }
    
    // Build payload function matching MainActivity format
    private fun buildPayload(steps: List<BleStep>): ByteArray {
        val out = mutableListOf<Byte>()
        val normalizedSteps = steps + listOf(
            BleStep("vibrate", 60, 0, 0),
            BleStep("pause", 40)
        )

        normalizedSteps.forEach { step ->
            if (step.type == "vibrate") {
                out.add(0)  // STEP_VIBRATE = 0
                out.add((step.duration and 0xFF).toByte())         // duration low byte
                out.add(((step.duration shr 8) and 0xFF).toByte()) // duration high byte
                out.add((step.start and 0xFF).toByte())            // start intensity
                out.add((step.end and 0xFF).toByte())              // end intensity
            } else { // pause
                out.add(1)  // STEP_PAUSE = 1
                out.add((step.duration and 0xFF).toByte())         // duration low byte
                out.add(((step.duration shr 8) and 0xFF).toByte()) // duration high byte
            }
        }
        return out.toByteArray()
    }
    
    private fun patternToPayload(patternName: String): ByteArray {
        val customSteps = CustomPatternStore.getStepsByName(this, patternName)
        if (!customSteps.isNullOrEmpty()) {
            val steps = customSteps.map {
                BleStep(
                    type = it.type,
                    duration = it.durationMs,
                    start = it.start,
                    end = it.end
                )
            }
            return buildPayload(steps)
        }
        
        Log.d(TAG, "🎵 Converting built-in pattern '$patternName' to payload")
        
        val payload = when (patternName) {
            "Short Pulse" -> shortPulsePayload()
            "Emergency" -> emergencyPayload()
            "Urgent" -> urgentPayload()
            "Double Tap" -> doubleTapPayload()
            "Long Buzz" -> longBuzzPayload()
            "Heartbeat" -> heartbeatPayload()
            "Subtle" -> subtlePayload()
            else -> shortPulsePayload() // Default fallback
        }
        
        Log.d(TAG, "📤 Generated payload: ${payload.size} bytes - ${payload.joinToString(" ") { "%02X".format(it) }}")
        return payload
    }
    
    private fun longBuzzPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 650, 255, 255)
    ))

    private fun heartbeatPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 180, 255, 255),
        BleStep("pause", 150),
        BleStep("vibrate", 220, 255, 255)
    ))

    private fun shortPulsePayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 300, 255, 255),    // Short but noticeable (0.3 seconds)
        BleStep("pause", 400),                // Long pause to make it distinct
        BleStep("vibrate", 300, 255, 255),    // Another clear pulse
    ))
    
    private fun emergencyPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 150, 255, 255),    // Alarm pattern
        BleStep("pause", 100),
        BleStep("vibrate", 150, 255, 255),    
        BleStep("pause", 100),
        BleStep("vibrate", 150, 255, 255),    
        BleStep("pause", 300),
        BleStep("vibrate", 800, 255, 240),    // Sustained alarm
        BleStep("vibrate", 200, 240, 255),    // Rising alarm
        BleStep("vibrate", 200, 255, 240),    // Pulsing
        BleStep("vibrate", 200, 240, 255)     // Continue urgency
    ))
    
    private fun urgentPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 100, 255, 255),    // Sharp start
        BleStep("pause", 150),
        BleStep("vibrate", 100, 255, 255),    // Repeat
        BleStep("pause", 150), 
        BleStep("vibrate", 300, 255, 200),    // Longer emphasis
        BleStep("vibrate", 200, 200, 150)     // Fade out
    ))
    
    private fun whatsAppGroupPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 100, 150, 180),    // Group conversation feel
        BleStep("pause", 80),
        BleStep("vibrate", 100, 180, 150),    // Back and forth
        BleStep("pause", 80),
        BleStep("vibrate", 150, 180, 200)     // Group activity
    ))
    
    private fun slackMessagePayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 100, 160, 160),    // Professional tone
        BleStep("pause", 120),
        BleStep("vibrate", 180, 180, 200)     // Work context
    ))
    
    private fun doubleTapPayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 250, 255, 255),    // Clear first tap (0.25s)
        BleStep("pause", 300),                // Distinct pause
        BleStep("vibrate", 250, 255, 255)     // Clear second tap (0.25s)
    ))
    
    private fun subtlePayload(): ByteArray = buildPayload(listOf(
        BleStep("vibrate", 150, 60, 60),      // Very gentle single pulse
    ))
}
