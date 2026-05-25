package com.modernpager.controller.patterns

import android.content.Context

object CustomPatternStore {
    private const val PREFS = "app_selections"
    private const val KEY = "custom_patterns"

    data class PatternStep(
        val type: String,
        val durationMs: Int,
        val start: Int = 0,
        val end: Int = 0
    )

    data class CustomPattern(val name: String, val steps: List<PatternStep>)

    private val defaultStepsByBase = mapOf(
        "Short Pulse" to listOf(PatternStep("vibrate", 280, 255, 255), PatternStep("pause", 180), PatternStep("vibrate", 200, 255, 255)),
        "Double Tap" to listOf(PatternStep("vibrate", 220, 255, 255), PatternStep("pause", 220), PatternStep("vibrate", 220, 255, 255)),
        "Long Buzz" to listOf(PatternStep("vibrate", 650, 255, 255)),
        "Heartbeat" to listOf(PatternStep("vibrate", 180, 255, 255), PatternStep("pause", 150), PatternStep("vibrate", 220, 255, 255)),
        "Urgent" to listOf(PatternStep("vibrate", 120, 255, 255), PatternStep("pause", 120), PatternStep("vibrate", 120, 255, 255), PatternStep("pause", 120), PatternStep("vibrate", 240, 255, 220)),
        "Emergency" to listOf(PatternStep("vibrate", 160, 255, 255), PatternStep("pause", 110), PatternStep("vibrate", 160, 255, 255), PatternStep("pause", 110), PatternStep("vibrate", 160, 255, 255))
    )

    fun getAll(context: Context): List<CustomPattern> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        return raw.lines()
            .map { it.trim() }
            .filter { it.contains("=") }
            .mapNotNull {
                val parts = it.split('=', limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val n = parts[0].trim()
                val encoded = parts[1].trim()
                if (n.isEmpty() || encoded.isEmpty()) return@mapNotNull null
                val parsed = decodeSteps(encoded)
                if (parsed.isNotEmpty()) {
                    CustomPattern(n, parsed)
                } else {
                    val migrated = defaultStepsByBase[encoded]
                    if (migrated.isNullOrEmpty()) null else CustomPattern(n, migrated)
                }
            }
    }

    fun save(context: Context, pattern: CustomPattern) {
        val current = getAll(context).filterNot { it.name.equals(pattern.name, ignoreCase = true) }
        val updated = current + pattern
        val serialized = updated.joinToString("\n") { "${it.name}=${encodeSteps(it.steps)}" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, serialized).apply()
    }

    fun delete(context: Context, name: String) {
        val updated = getAll(context).filterNot { it.name == name }
        val serialized = updated.joinToString("\n") { "${it.name}=${encodeSteps(it.steps)}" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, serialized).apply()
    }

    fun getStepsByName(context: Context, name: String): List<PatternStep>? {
        return getAll(context).firstOrNull { it.name == name }?.steps
    }

    fun resolveBasePattern(context: Context, selectedPattern: String): String {
        return if (getAll(context).any { it.name == selectedPattern }) "__custom__" else selectedPattern
    }

    private fun encodeSteps(steps: List<PatternStep>): String {
        return steps.joinToString(";") { "${it.type},${it.durationMs},${it.start},${it.end}" }
    }

    private fun decodeSteps(raw: String): List<PatternStep> {
        return raw.split(';').mapNotNull { token ->
            val p = token.split(',')
            if (p.size != 4) return@mapNotNull null
            val type = p[0]
            val duration = p[1].toIntOrNull() ?: return@mapNotNull null
            val start = p[2].toIntOrNull() ?: return@mapNotNull null
            val end = p[3].toIntOrNull() ?: return@mapNotNull null
            PatternStep(type, duration, start, end)
        }
    }
}
