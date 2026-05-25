package com.modernpager.controller.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.modernpager.controller.patterns.CustomPatternStore
import com.modernpager.controller.ui.components.ModernPagerScreen
import com.modernpager.controller.ui.components.PrimaryActionButton
import com.modernpager.controller.ui.components.SectionHeader
import com.modernpager.controller.ui.components.SecondaryActionButton

@Composable
fun PatternEditorScreen(
    onSave: (String, List<CustomPatternStore.PatternStep>) -> Unit,
    onBack: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var steps by remember {
        mutableStateOf(listOf(
            CustomPatternStore.PatternStep("vibrate", 250, 255, 255),
            CustomPatternStore.PatternStep("pause", 180),
            CustomPatternStore.PatternStep("vibrate", 250, 255, 255)
        ))
    }

    val totalDurationMs = steps.sumOf { it.durationMs }
    val hasVibrate = steps.any { it.type == "vibrate" }
    
    val isNameValid = name.trim().isNotEmpty()
    val hasValidSteps = hasVibrate
    val isDurationValid = totalDurationMs <= 10_000
    val areStepsValid = steps.size <= 12
    
    val isValid = isNameValid && hasValidSteps && isDurationValid && areStepsValid

    ModernPagerScreen(
        title = "Create Pattern",
        subtitle = "Compose vibration and pause steps to define a custom alert."
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionHeader(title = "Pattern Builder") {
            TextButton(onClick = onBack) { Text("Back") }
        }
        Spacer(modifier = Modifier.height(12.dp))
        
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.filter { c -> c.isLetterOrDigit() || c == ' ' || c == '_' || c == '-' }.take(24) },
            label = { Text("Pattern name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            isError = !isNameValid && name.isNotEmpty()
        )
        if (!isNameValid && name.isNotEmpty()) {
            Text("Name cannot be empty.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedCard {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Vibration Steps (${steps.size}/12) - ${"%.1f".format(totalDurationMs / 1000f)}s / 10.0s",
                    style = MaterialTheme.typography.titleMedium
                )
                if (!isDurationValid) {
                    Text("Total duration cannot exceed 10 seconds.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (!areStepsValid) {
                    Text("A pattern cannot have more than 12 steps.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (!hasValidSteps) {
                    Text("A pattern must have at least one vibrate step.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                
                Spacer(modifier = Modifier.height(12.dp))

                steps.forEachIndexed { index, s ->
                    StepEditor(
                        step = s,
                        onStepChange = { newStep ->
                            steps = steps.toMutableList().also { it[index] = newStep }
                        },
                        onRemove = {
                            if (steps.size > 1) {
                                steps = steps.toMutableList().also { it.removeAt(index) }
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (steps.size < 12) steps = steps + CustomPatternStore.PatternStep("vibrate", 220, 255, 255)
                    }) { Text("+ Vibrate") }
                    Button(onClick = {
                        if (steps.size < 12) steps = steps + CustomPatternStore.PatternStep("pause", 180)
                    }) { Text("+ Pause") }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryActionButton("Save", { onSave(name.trim(), steps) }, modifier = Modifier.weight(1f), enabled = isValid)
            SecondaryActionButton("Cancel", onBack, modifier = Modifier.weight(1f))
        }
        }
    }
}

@Composable
private fun StepEditor(
    step: CustomPatternStore.PatternStep,
    onStepChange: (CustomPatternStore.PatternStep) -> Unit,
    onRemove: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = step.type == "vibrate",
                    onClick = { onStepChange(step.copy(type = if (step.type == "vibrate") "pause" else "vibrate")) },
                    label = { Text(if (step.type == "vibrate") "Vibrate" else "Pause") }
                )
                
                OutlinedTextField(
                    value = step.durationMs.toString(),
                    onValueChange = { v ->
                        val d = v.toIntOrNull() ?: step.durationMs
                        onStepChange(step.copy(durationMs = d.coerceIn(20, 3000)))
                    },
                    label = { Text("Duration (ms)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove step")
                }
            }

            if (step.type == "vibrate") {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = step.start.toString(),
                        onValueChange = { v ->
                            val x = v.toIntOrNull() ?: step.start
                            onStepChange(step.copy(start = x.coerceIn(0, 255)))
                        },
                        label = { Text("Start Intensity") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = step.end.toString(),
                        onValueChange = { v ->
                            val x = v.toIntOrNull() ?: step.end
                            onStepChange(step.copy(end = x.coerceIn(0, 255)))
                        },
                        label = { Text("End Intensity") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
