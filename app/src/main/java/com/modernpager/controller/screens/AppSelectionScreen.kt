package com.modernpager.controller.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import com.modernpager.controller.ui.components.ModernPagerScreen
import com.modernpager.controller.ui.components.SectionCard

data class MonitoredApp(
    val name: String,
    val packageName: String,
    val icon: String,
    val description: String,
    val isEnabled: Boolean = false,
    val selectedPattern: String = "Short Pulse"
)

private data class OverrideRule(
    val target: String = "",
    val pattern: String = "Short Pulse"
)

@Composable
fun AppSelectionScreen(
    onAppsConfigured: (List<MonitoredApp>, Map<String, String>) -> Unit,
    selectedPatternResult: Pair<String, String>?,
    onPatternResultConsumed: () -> Unit,
    onOpenPatternPicker: (String, String) -> Unit,
    onOpenPlayground: () -> Unit
) {
    val context = LocalContext.current
    
    fun loadSavedSelections(): List<MonitoredApp> {
        val prefs = context.getSharedPreferences("app_selections", Context.MODE_PRIVATE)
        
        return listOf(
            MonitoredApp("WhatsApp", "com.whatsapp", "💬", "Messages, group chats, mentions", prefs.getBoolean("com.whatsapp", false), prefs.getString("com.whatsapp_pattern", "Short Pulse") ?: "Short Pulse"),
            MonitoredApp("Slack", "com.slack", "💼", "DMs, mentions, channels", prefs.getBoolean("com.slack", false), prefs.getString("com.slack_pattern", "Short Pulse") ?: "Short Pulse"),
            MonitoredApp("Gmail", "com.google.android.gm", "📧", "Important emails", prefs.getBoolean("com.google.android.gm", false), prefs.getString("com.google.android.gm_pattern", "Short Pulse") ?: "Short Pulse"),
            MonitoredApp("Telegram", "org.telegram.messenger", "✈️", "Messages and channels", prefs.getBoolean("org.telegram.messenger", false), prefs.getString("org.telegram.messenger_pattern", "Short Pulse") ?: "Short Pulse"),
            MonitoredApp("Discord", "com.discord", "🎮", "Messages and mentions", prefs.getBoolean("com.discord", false), prefs.getString("com.discord_pattern", "Short Pulse") ?: "Short Pulse"),
            MonitoredApp("Phone Calls", "com.google.android.dialer", "📞", "Incoming phone calls", prefs.getBoolean("com.google.android.dialer", false), prefs.getString("com.google.android.dialer_pattern", "Urgent") ?: "Urgent")
        )
    }
    
    var availableApps by remember { mutableStateOf(loadSavedSelections()) }
    
    fun parseOverrideRules(raw: String): List<OverrideRule> {
        return raw.lines().mapNotNull { line ->
            val parts = line.split('=', limit = 2)
            if (parts.size == 2 && parts[0].trim().isNotEmpty() && parts[1].trim().isNotEmpty()) {
                OverrideRule(parts[0].trim(), parts[1].trim())
            } else null
        }.ifEmpty { listOf(OverrideRule()) }
    }

    val prefs = context.getSharedPreferences("app_selections", Context.MODE_PRIVATE)
    var overrideRulesByApp by remember {
        mutableStateOf(loadSavedSelections().associate { app ->
            app.packageName to parseOverrideRules(prefs.getString("${app.packageName}_pattern_overrides", "") ?: "")
        })
    }
    var expandedRulesForApp by remember { mutableStateOf<String?>(null) }

    fun serializeRules(rules: List<OverrideRule>): String {
        return rules.filter { it.target.isNotEmpty() && it.pattern.isNotEmpty() }
            .joinToString("\n") { "${it.target}=${it.pattern}" }
    }

    LaunchedEffect(availableApps, overrideRulesByApp) {
        onAppsConfigured(availableApps, overrideRulesByApp.mapValues { serializeRules(it.value) })
    }

    LaunchedEffect(selectedPatternResult) {
        selectedPatternResult?.let { (target, pattern) ->
            when {
                target.startsWith("app:") -> {
                    val pkg = target.removePrefix("app:")
                    availableApps = availableApps.map { if (it.packageName == pkg) it.copy(selectedPattern = pattern) else it }
                }
                target.startsWith("rule:") -> {
                    val parts = target.split(":")
                    if (parts.size == 3) {
                        val pkg = parts[1]
                        val idx = parts[2].toIntOrNull()
                        if (idx != null) {
                            val rules = overrideRulesByApp[pkg] ?: emptyList()
                            if (idx in rules.indices) {
                                overrideRulesByApp = overrideRulesByApp.toMutableMap().apply {
                                    this[pkg] = rules.toMutableList().also { it[idx] = it[idx].copy(pattern = pattern) }
                                }
                            }
                        }
                    }
                }
            }
            onPatternResultConsumed()
        }
    }
    
    ModernPagerScreen(
        title = "App Rules",
        subtitle = "Pick your apps, tune your patterns, and make alerts feel like yours."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onOpenPlayground) {
                Text("Playground")
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        val sortedApps = availableApps.sortedBy { !it.isEnabled }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sortedApps) { app ->
                AppSelectionCard(
                    app = app,
                    onToggle = { enabled -> availableApps = availableApps.map { if (it.packageName == app.packageName) it.copy(isEnabled = enabled) else it } },
                    showAdvancedRules = expandedRulesForApp == app.packageName,
                    onToggleAdvancedRules = { expandedRulesForApp = if (expandedRulesForApp == app.packageName) null else app.packageName },
                    overrideRules = overrideRulesByApp[app.packageName] ?: listOf(OverrideRule()),
                    onRulesChange = { rules -> overrideRulesByApp = overrideRulesByApp.toMutableMap().also { it[app.packageName] = rules } },
                    onOpenPatternPicker = onOpenPatternPicker
                )
            }
        }
    }
}

@Composable
private fun AppSelectionCard(
    app: MonitoredApp,
    onToggle: (Boolean) -> Unit,
    showAdvancedRules: Boolean,
    onToggleAdvancedRules: () -> Unit,
    overrideRules: List<OverrideRule>,
    onRulesChange: (List<OverrideRule>) -> Unit,
    onOpenPatternPicker: (String, String) -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (app.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        label = "app_card_border"
    )
    SectionCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .padding(2.dp)
                .border(BorderStroke(1.5.dp, borderColor), RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            if (app.isEnabled) {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                            },
                            if (app.isEnabled) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
                            }
                        )
                    ),
                    RoundedCornerShape(14.dp)
                )
                .padding(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = app.icon, style = MaterialTheme.typography.headlineLarge)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = app.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (app.isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        if (app.packageName == "com.whatsapp" || app.packageName == "com.google.android.gm") {
                            Spacer(modifier = Modifier.width(6.dp))
                            SuggestionChip(
                                onClick = {},
                                label = { Text("Popular") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = if (app.isEnabled) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
                                    labelColor = if (app.isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                    Text(
                        text = app.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (app.isEnabled) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = app.isEnabled, onCheckedChange = onToggle)
            }
            
            if (app.isEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onOpenPatternPicker("app:${app.packageName}", app.selectedPattern) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Text("Pattern: ${app.selectedPattern}")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Rules",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    )
                    TextButton(onClick = onToggleAdvancedRules, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                        Text(
                            if (showAdvancedRules) "Hide" else "Show",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showAdvancedRules,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${app.name} rules", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                            overrideRules.forEachIndexed { index, rule ->
                                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = rule.target,
                                            onValueChange = { value -> onRulesChange(overrideRules.toMutableList().also { it[index] = it[index].copy(target = value.filter { c -> c.isLetterOrDigit() || c == ' ' }.take(24)) }) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("Name or keyword") },
                                            singleLine = true
                                        )
                                        OutlinedButton(
                                            onClick = { onOpenPatternPicker("rule:${app.packageName}:$index", rule.pattern) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Pattern: ${rule.pattern}")
                                        }
                                        TextButton(
                                            onClick = { onRulesChange(if (overrideRules.size == 1) listOf(OverrideRule()) else overrideRules.toMutableList().also { it.removeAt(index) }) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text("Remove", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onRulesChange(overrideRules + OverrideRule()) }) { Text("+ Add") }
                                TextButton(onClick = onToggleAdvancedRules) { Text("Close") }
                            }
                        }
                    }
                }
            }
        }
    }
}
