package com.modernpager.controller

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.text.TextUtils
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.modernpager.controller.haptic.HapticFeedbackManager
import com.modernpager.controller.navigation.Screen
import com.modernpager.controller.patterns.CustomPatternStore
import com.modernpager.controller.screens.AppSelectionScreen
import com.modernpager.controller.screens.AutoConnectScreen
import com.modernpager.controller.screens.PatternEditorScreen
import com.modernpager.controller.screens.PatternSelectionScreen
import com.modernpager.controller.screens.PermissionGateScreen
import com.modernpager.controller.screens.SplashPreviewScreen
import com.modernpager.controller.ui.theme.ModernPagerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PREFS = "modern_pager_prefs"

data class UiState(
    val connected: Boolean = false,
    val scanning: Boolean = false,
    val connecting: Boolean = false,
    val statusText: String = "Disconnected",
)

class MainActivity : ComponentActivity() {
    private val logs = mutableStateListOf<String>()
    private val uiState = mutableStateOf(UiState())

    private lateinit var prefs: SharedPreferences
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var hapticManager: HapticFeedbackManager
    
    private val bleStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.modernpager.BLE_STATE") {
                when (intent.getStringExtra("state")) {
                    "CONNECTED" -> uiState.value = uiState.value.copy(connecting = false, connected = true, statusText = "🎉 CONNECTED!")
                    "CONNECTING" -> uiState.value = uiState.value.copy(connecting = true, statusText = "Connecting...")
                    "DISCONNECTED" -> uiState.value = uiState.value.copy(connecting = false, connected = false, statusText = "Disconnected")
                }
            }
        }
    }
    
    private val permissionsGranted = mutableStateOf(false)
    private val permissionCheckCompleted = mutableStateOf(false)
    private val notificationAccessGranted = mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.all { it.value }) {
            permissionsGranted.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        hapticManager = HapticFeedbackManager(this)

        permissionsGranted.value = hasPermissions()
        notificationAccessGranted.value = hasNotificationListenerAccess()
        if (notificationAccessGranted.value) {
            NotificationListenerService.requestRebind(ComponentName(this, HapticNotificationService::class.java))
        }
        permissionCheckCompleted.value = true
        
        if (hasPermissions()) {
            tryAutoReconnect()
        }
    
        val stateFilter = IntentFilter("com.modernpager.BLE_STATE")
        registerReceiver(bleStateReceiver, stateFilter, Context.RECEIVER_NOT_EXPORTED)

        setContent {
            ModernPagerTheme {
                val permissionState by permissionsGranted
                val checkCompleted by permissionCheckCompleted
                val notificationReady by notificationAccessGranted
                var introDismissed by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    delay(1200)
                    introDismissed = true
                }

                if (!introDismissed) {
                    SplashPreviewScreen()
                    return@ModernPagerTheme
                }
                
                if (checkCompleted && permissionState && notificationReady) {
                    val navController = rememberNavController()
                    var patternPickerTarget by remember { mutableStateOf<String?>(null) }
                    var patternPickerCurrent by remember { mutableStateOf("Short Pulse") }
                    var selectedPatternResult by remember { mutableStateOf<Pair<String, String>?>(null) }

                    val basePatterns = listOf("Short Pulse", "Double Tap", "Long Buzz", "Heartbeat", "Urgent", "Emergency")
                    val customPatterns = remember { mutableStateListOf<String>() }
                    LaunchedEffect(Unit) {
                        customPatterns.clear()
                        customPatterns.addAll(CustomPatternStore.getAll(this@MainActivity).map { it.name })
                    }
                    val allPatternNames = basePatterns + customPatterns
                    
                    NavHost(navController = navController, startDestination = Screen.Welcome.route) {
                        composable(Screen.Welcome.route) {
                            LaunchedEffect(uiState.value.connected) {
                                if (uiState.value.connected) {
                                    navController.navigate(Screen.AppSelection.route) {
                                        popUpTo(Screen.Welcome.route) { inclusive = true }
                                    }
                                }
                            }

                            LaunchedEffect(uiState.value.connected, uiState.value.connecting, uiState.value.scanning) {
                                if (!uiState.value.connected && !uiState.value.connecting && !uiState.value.scanning) {
                                    if (hasPermissions() && bluetoothAdapter.isEnabled) {
                                        delay(1200)
                                        tryAutoReconnect()
                                    }
                                }
                            }

                            AutoConnectScreen(
                                isConnected = uiState.value.connected,
                                isBusy = uiState.value.scanning || uiState.value.connecting,
                                statusText = uiState.value.statusText,
                                notificationAccessGranted = notificationReady
                            )
                        }
                    
                        composable(Screen.AppSelection.route) {
                            LaunchedEffect(uiState.value.connected) {
                                if (!uiState.value.connected) {
                                    navController.navigate(Screen.Welcome.route) {
                                        popUpTo(Screen.AppSelection.route) { inclusive = true }
                                    }
                                }
                            }

                            AppSelectionScreen(
                                onAppsConfigured = { selectedApps, overrideRulesByApp ->
                                    val prefs = getSharedPreferences("app_selections", Context.MODE_PRIVATE)
                                    val editor = prefs.edit()
                                    editor.clear()
                                    selectedApps.forEach { app ->
                                        if (app.isEnabled) {
                                            editor.putBoolean(app.packageName, true)
                                            editor.putString("${app.packageName}_pattern", app.selectedPattern)
                                        }
                                    }
                                    overrideRulesByApp.forEach { (pkg, rules) ->
                                        editor.putString("${pkg}_pattern_overrides", rules)
                                    }
                                    editor.apply()
                                    startBackgroundServiceIfNeeded(selectedApps.filter { it.isEnabled })
                                },
                                selectedPatternResult = selectedPatternResult,
                                onPatternResultConsumed = { selectedPatternResult = null },
                                onOpenPatternPicker = { target, current ->
                                    patternPickerTarget = target
                                    patternPickerCurrent = current
                                    navController.navigate(Screen.PatternSelection.route)
                                },
                                onOpenPlayground = {
                                    patternPickerTarget = null
                                    patternPickerCurrent = "Short Pulse"
                                    navController.navigate(Screen.PatternSelection.route)
                                }
                            )
                        }

                        composable(Screen.PatternSelection.route) {
                            PatternSelectionScreen(
                                patterns = allPatternNames,
                                customPatternNames = customPatterns.toSet(),
                                currentPattern = patternPickerCurrent,
                                onPreview = { selected ->
                                    previewPattern(selected)
                                },
                                onConfirm = { selected ->
                                    patternPickerTarget?.let { t ->
                                        selectedPatternResult = t to selected
                                    }
                                    navController.popBackStack()
                                },
                                onCreateNew = {
                                    navController.navigate(Screen.PatternEditor.route)
                                },
                                onDeleteCustom = { name ->
                                    val usage = findPatternUsage(name)
                                    if (usage.isNotEmpty()) {
                                        "Cannot delete '$name'. In use by: ${usage.joinToString(", ")}" 
                                    } else {
                                        CustomPatternStore.delete(this@MainActivity, name)
                                        customPatterns.remove(name)
                                        null
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Screen.PatternEditor.route) {
                            PatternEditorScreen(
                                onSave = { name, steps ->
                                    CustomPatternStore.save(this@MainActivity, CustomPatternStore.CustomPattern(name, steps))
                                    if (!customPatterns.contains(name)) customPatterns.add(name)
                                    patternPickerTarget?.let { t ->
                                        selectedPatternResult = t to name
                                    }
                                    navController.popBackStack(Screen.AppSelection.route, false)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                } else if (checkCompleted) {
                    PermissionGateScreen(
                        onRequestPermissions = { requestBlePermissions() },
                        onOpenSettings = {
                            if (!notificationAccessGranted.value) {
                                openNotificationListenerSettings()
                            } else {
                                openAppSettings()
                            }
                        },
                        logs = logs
                    )
                } else {
                    SplashPreviewScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionsGranted.value = hasPermissions()
        notificationAccessGranted.value = hasNotificationListenerAccess()
        if (notificationAccessGranted.value) {
            NotificationListenerService.requestRebind(ComponentName(this, HapticNotificationService::class.java))
        }
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasPermissions(): Boolean = requiredPermissions().all {
        ActivityCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBlePermissions() {
        permissionLauncher.launch(requiredPermissions())
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun openNotificationListenerSettings() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun hasNotificationListenerAccess(): Boolean {
        val enabledListeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val expected = ComponentName(this, HapticNotificationService::class.java).flattenToString()
        return !TextUtils.isEmpty(enabledListeners) && enabledListeners.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun appendLog(msg: String) {
        logs.add(0, msg)
    }
    
    private fun findPatternUsage(patternName: String): List<String> {
        val p = getSharedPreferences("app_selections", Context.MODE_PRIVATE)
        val uses = mutableListOf<String>()
        val apps = listOf("com.whatsapp" to "WhatsApp", "com.slack" to "Slack", "com.google.android.gm" to "Gmail", "org.telegram.messenger" to "Telegram", "com.discord" to "Discord", "com.google.android.dialer" to "Phone Calls")
        apps.forEach { (pkg, label) ->
            if (p.getString("${pkg}_pattern", "") == patternName) uses.add(label)
            val rules = p.getString("${pkg}_pattern_overrides", "") ?: ""
            if (rules.lines().any { it.substringAfter('=', "").trim() == patternName }) {
                uses.add("$label rules")
            }
        }
        return uses.distinct()
    }
    
    private fun tryAutoReconnect() {
        if (!bluetoothAdapter.isEnabled) return
        
        try {
            val bleServiceIntent = Intent(this, BleBackgroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(bleServiceIntent)
            } else {
                startService(bleServiceIntent)
            }
        } catch (e: Exception) {
            Log.e("ModernPager", "Failed to start BLE service: ${e.message}")
        }
    }
    
    private fun startBackgroundServiceIfNeeded(enabledApps: List<com.modernpager.controller.screens.MonitoredApp>) {
        if (enabledApps.isNotEmpty()) {
            try {
                val bleServiceIntent = Intent(this, BleBackgroundService::class.java)
                startForegroundService(bleServiceIntent)
                
                val intent = Intent("com.modernpager.START_FOREGROUND_SERVICE")
                intent.setPackage(packageName)
                sendBroadcast(intent)
            } catch (e: Exception) {
                Log.e("ModernPager", "Failed to start background services: ${e.message}")
            }
        }
    }

    private fun previewPattern(patternName: String) {
        lifecycleScope.launch {
            hapticManager.playPatternSync(patternName)
        }

        try {
            val serviceIntent = Intent(this, BleBackgroundService::class.java).apply {
                action = BleBackgroundService.ACTION_SEND_PATTERN
                putExtra(BleBackgroundService.EXTRA_PATTERN_NAME, patternName)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e("ModernPager", "Pattern preview service send failed: ${e.message}")
        }

        // Do not also broadcast here; direct service action already sends the preview.
    }
}
