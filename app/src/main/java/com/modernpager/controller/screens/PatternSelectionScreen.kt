package com.modernpager.controller.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.modernpager.controller.ui.components.ModernPagerScreen
import com.modernpager.controller.ui.components.SectionHeader

@Composable
fun PatternSelectionScreen(
    patterns: List<String>,
    customPatternNames: Set<String>,
    currentPattern: String,
    onPreview: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onCreateNew: () -> Unit,
    onDeleteCustom: (String) -> String?,
    onBack: () -> Unit
) {
    val deleteErrorState = remember { mutableStateOf<String?>(null) }
    var pendingPattern by remember(currentPattern) { mutableStateOf(currentPattern) }
    
    fun patternMeta(pattern: String): Pair<String, String> {
        return when (pattern) {
            "Short Pulse" -> "⚡" to "Quick single alert"
            "Double Tap" -> "👆" to "Two crisp pulses"
            "Long Buzz" -> "📳" to "Sustained vibration"
            "Heartbeat" -> "❤️" to "Two-beat cadence"
            "Urgent" -> "🚨" to "High-priority attention"
            "Emergency" -> "🆘" to "Strong emergency alert"
            else -> "✨" to "Custom pattern"
        }
    }

    ModernPagerScreen(
        title = "Select Pattern",
        subtitle = "Choose the vibe you want to feel for each alert."
    ) {
        SectionHeader(title = "Patterns") {
            TextButton(onClick = onBack) { Text("Back") }
        }
        deleteErrorState.value?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(patterns) { pattern ->
                val isSelected = pattern == currentPattern
                val isPending = pattern == pendingPattern
                val selectedScale = animateFloatAsState(if (isSelected) 1.02f else 1f, label = "pattern_scale")
                OutlinedCard(
                    onClick = {
                        pendingPattern = pattern
                        onPreview(pattern)
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).scale(selectedScale.value),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = if (isPending) 2.dp else 1.dp,
                        color = if (isPending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    val (icon, subtitle) = patternMeta(pattern)
                    Column(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = icon, fontSize = 32.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = pattern, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

                        if (isPending) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                Card(
                    onClick = onCreateNew,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Create new pattern",
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = { onConfirm(pendingPattern) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Select")
            }
        }
    }
}
