package com.modernpager.controller.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.modernpager.controller.ui.components.ModernPagerScreen
import com.modernpager.controller.ui.components.SectionCard
import com.modernpager.controller.ui.components.GeminiLoader
import kotlinx.coroutines.delay

@Composable
fun AutoConnectScreen(
    isConnected: Boolean,
    isBusy: Boolean,
    statusText: String,
    notificationAccessGranted: Boolean
) {
    var showLoading by remember { mutableStateOf(false) }

    LaunchedEffect(isConnected, isBusy) {
        if (isConnected) {
            showLoading = false
            return@LaunchedEffect
        }

        if (isBusy) {
            showLoading = true
            delay(10000)
            if (!isConnected && isBusy) {
                showLoading = false
            }
        } else {
            showLoading = false
        }
    }

    ModernPagerScreen(
        title = "Device Connection",
        subtitle = "Let's sync your pager and unlock your custom vibe setup."
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (showLoading) {
                GeminiLoader(modifier = Modifier.size(140.dp))
            } else {
                Spacer(modifier = Modifier.size(140.dp))
            }
            Spacer(modifier = Modifier.height(24.dp))

            AssistChip(
                onClick = {},
                label = { Text(if (isConnected) "Locked In" else if (isBusy) "Syncing" else "Waiting") },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (isConnected) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            AssistChip(
                onClick = {},
                label = { Text(if (notificationAccessGranted) "Notifications: On" else "Notifications: Off") },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (notificationAccessGranted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
                )
            )
            Spacer(modifier = Modifier.height(16.dp))

            SectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(12.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Text(text = statusText, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                 AnimatedContent(
                         targetState = showLoading,
                         transitionSpec = { fadeIn() togetherWith fadeOut() },
                         label = "connect_state"
                         ) { busy ->
                            if (busy) {
                                 Text(
                                 text = "Finding your device...",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                         } else {
                             Text(
                                text = "Still not connected",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "We'll keep retrying in background. ${statusText}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
