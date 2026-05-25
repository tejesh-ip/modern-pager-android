package com.modernpager.controller.haptic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.*

class HapticFeedbackManager(private val context: Context) {
    
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    
    private var currentJob: Job? = null
    
    /**
     * Play phone haptics synchronized with ESP32 pattern
     * This creates the dual haptic experience - ESP32 + phone
     */
    suspend fun playPatternSync(patternName: String) {
        // Cancel any existing vibration
        currentJob?.cancel()
        vibrator.cancel()
        
        val pattern = getPhoneHapticPattern(patternName)
        if (pattern.isEmpty()) {
            Log.w("HapticFeedback", "No phone haptic pattern found for: $patternName")
            return
        }
        
        Log.d("HapticFeedback", "📱 Playing phone haptics for: $patternName")
        
        currentJob = CoroutineScope(Dispatchers.Main).launch {
            executeHapticPattern(pattern)
        }
    }
    
    /**
     * Execute the haptic pattern with precise timing to match ESP32
     */
    private suspend fun executeHapticPattern(pattern: List<HapticStep>) {
        try {
            for (step in pattern) {
                when (step.type) {
                    HapticStepType.VIBRATE -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val intensity = mapIntensityToPhone(step.startIntensity, step.endIntensity)
                            val effect = VibrationEffect.createOneShot(step.duration, intensity)
                            vibrator.vibrate(effect)
                        } else {
                            @Suppress("DEPRECATION")
                            vibrator.vibrate(step.duration)
                        }
                        delay(step.duration)
                    }
                    HapticStepType.PAUSE -> {
                        // Ensure vibrator is stopped during pause
                        vibrator.cancel()
                        delay(step.duration)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("HapticFeedback", "Error playing haptic pattern: ${e.message}")
        } finally {
            vibrator.cancel()
        }
    }
    
    /**
     * Map ESP32 intensity (0-255) to phone vibrator intensity (1-255)
     */
    private fun mapIntensityToPhone(startIntensity: Int, endIntensity: Int): Int {
        // Use average intensity for phone (phones don't support intensity ramping like ESP32)
        val avgIntensity = (startIntensity + endIntensity) / 2
        // Map 0-255 ESP32 range to 1-255 phone range
        return (avgIntensity.coerceIn(0, 255) * 255 / 255).coerceAtLeast(1)
    }
    
    /**
     * Get phone-optimized haptic pattern that matches ESP32 patterns
     * These patterns closely mirror the ESP32 patterns for synchronized experience
     */
    private fun getPhoneHapticPattern(patternName: String): List<HapticStep> {
        return when (patternName) {
            // Match ESP32: Step("vibrate", 100, 255, 255)  
            "Short Pulse" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255)
            )
            
            // Match ESP32: vibrate 250ms + pause 300ms + vibrate 250ms
            "Double Tap" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 250, 255, 255),
                HapticStep(HapticStepType.PAUSE, 300),
                HapticStep(HapticStepType.VIBRATE, 250, 255, 255)
            )
            
            // Match ESP32: Step("vibrate", 600, 255, 255)
            "Long Buzz" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 600, 255, 255)
            )
            
            // Match ESP32: vibrate 200ms + pause 200ms + vibrate 200ms
            "Heartbeat" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.PAUSE, 200),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255)
            )
            
            // Match ESP32: vibrate 300ms + pause 150ms + vibrate 300ms + pause 150ms
            "Escalating" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 300, 255, 255),
                HapticStep(HapticStepType.PAUSE, 150),
                HapticStep(HapticStepType.VIBRATE, 300, 255, 255),
                HapticStep(HapticStepType.PAUSE, 150)
            )
            
            // Match ESP32: Complex fade pattern (simplified for phone)
            "Soft Fade" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 600, 60, 100),
                HapticStep(HapticStepType.VIBRATE, 600, 100, 140),
                HapticStep(HapticStepType.VIBRATE, 600, 140, 180),
                HapticStep(HapticStepType.PAUSE, 400),
                HapticStep(HapticStepType.VIBRATE, 800, 180, 255),
                HapticStep(HapticStepType.PAUSE, 300),
                HapticStep(HapticStepType.VIBRATE, 700, 255, 200),
                HapticStep(HapticStepType.VIBRATE, 600, 200, 150),
                HapticStep(HapticStepType.VIBRATE, 500, 150, 100),
                HapticStep(HapticStepType.VIBRATE, 300, 100, 40),
                HapticStep(HapticStepType.VIBRATE, 200, 40, 0),
                HapticStep(HapticStepType.PAUSE, 120)
            )
            
            // Extended patterns
            "Ocean Wave" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 2000, 60, 180),
                HapticStep(HapticStepType.VIBRATE, 1500, 180, 255),
                HapticStep(HapticStepType.PAUSE, 800),
                HapticStep(HapticStepType.VIBRATE, 3000, 255, 150),
                HapticStep(HapticStepType.VIBRATE, 1500, 150, 70)
            )
            
            "Triple Alert" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.PAUSE, 300),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 800, 255, 200)
            )
            
            "Gentle Rise" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 400, 40, 80),
                HapticStep(HapticStepType.VIBRATE, 300, 80, 40)
            )
            
            "Staccato" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255)
            )
            
            "Emergency Alert" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.PAUSE, 500),
                HapticStep(HapticStepType.VIBRATE, 1500, 200, 255),
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255)
            )
            
            // ===== URGENCY LEVELS (Match ESP32) =====
            
            // LEVEL 2: SUBTLE
            "Subtle" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 150, 60, 60)
            )
            
            "Subtle Fade" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 400, 40, 80),
                HapticStep(HapticStepType.VIBRATE, 300, 80, 40)
            )
            
            // LEVEL 4: URGENT  
            "Urgent" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255),
                HapticStep(HapticStepType.PAUSE, 80),
                HapticStep(HapticStepType.VIBRATE, 100, 255, 255),
                HapticStep(HapticStepType.PAUSE, 80),
                HapticStep(HapticStepType.VIBRATE, 300, 255, 255),
                HapticStep(HapticStepType.PAUSE, 150),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255)
            )
            
            // LEVEL 5: EMERGENCY
            "Emergency" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.PAUSE, 300),
                HapticStep(HapticStepType.VIBRATE, 800, 200, 255),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255),
                HapticStep(HapticStepType.VIBRATE, 200, 255, 255)
            )
            
            // ===== APP-SPECIFIC PATTERNS =====
            
            "WhatsApp Message" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 120, 180, 180),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 80, 150, 150)
            )
            
            "Slack Message" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 100, 160, 160),
                HapticStep(HapticStepType.PAUSE, 120),
                HapticStep(HapticStepType.VIBRATE, 180, 200, 200)
            )
            
            "WhatsApp Mention" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 150, 255, 255),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 100, 200, 200),
                HapticStep(HapticStepType.PAUSE, 100),
                HapticStep(HapticStepType.VIBRATE, 200, 220, 220)
            )
            
            "Slack Mention" -> listOf(
                HapticStep(HapticStepType.VIBRATE, 80, 255, 255),
                HapticStep(HapticStepType.PAUSE, 80),
                HapticStep(HapticStepType.VIBRATE, 200, 200, 200)
            )
            
            else -> {
                Log.w("HapticFeedback", "Unknown pattern: $patternName, using default")
                listOf(HapticStep(HapticStepType.VIBRATE, 200, 200, 200))
            }
        }
    }
    
    /**
     * Stop all haptic feedback
     */
    fun stop() {
        currentJob?.cancel()
        vibrator.cancel()
        Log.d("HapticFeedback", "📱 Stopped phone haptic feedback")
    }
    
    /**
     * Quick haptic feedback for UI interactions
     */
    fun playUIFeedback(type: UIFeedbackType = UIFeedbackType.LIGHT) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = when (type) {
                UIFeedbackType.LIGHT -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                UIFeedbackType.MEDIUM -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                UIFeedbackType.HEAVY -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            }
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(when (type) {
                UIFeedbackType.LIGHT -> 10
                UIFeedbackType.MEDIUM -> 20
                UIFeedbackType.HEAVY -> 50
            })
        }
    }
}

data class HapticStep(
    val type: HapticStepType,
    val duration: Long,
    val startIntensity: Int = 255,
    val endIntensity: Int = 255
)

enum class HapticStepType {
    VIBRATE,
    PAUSE
}

enum class UIFeedbackType {
    LIGHT,   // Subtle tick for small interactions
    MEDIUM,  // Click for button presses  
    HEAVY    // Strong feedback for important actions
}
