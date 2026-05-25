package com.modernpager.controller.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.modernpager.controller.ui.components.GeminiLoader
import com.modernpager.controller.ui.components.ModernPagerScreen
import com.modernpager.controller.ui.components.PrimaryActionButton
import com.modernpager.controller.ui.components.SectionCard
import com.modernpager.controller.ui.components.SecondaryActionButton


@Composable
fun PermissionGateScreen(
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    logs: List<String>
) {
    var showDebug by remember { mutableStateOf(false) }

    ModernPagerScreen(
        title = "Enable Bluetooth Magic",
        subtitle = "Grant access to connect, customize, and play your haptic vibes."
    ) {
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        )
                    )
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GeminiLoader(modifier = Modifier.size(92.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Connection setup ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        Spacer(modifier = Modifier.height(32.dp))
        
        PrimaryActionButton("Enable Bluetooth", onRequestPermissions, modifier = Modifier.fillMaxWidth())
        
        Spacer(modifier = Modifier.height(16.dp))
        SecondaryActionButton("Open Settings", onOpenSettings, modifier = Modifier.fillMaxWidth())
        
        Spacer(modifier = Modifier.height(24.dp))

        TextButton(onClick = { showDebug = !showDebug }) {
            Text(if (showDebug) "Hide Debug" else "Show Debug")
        }

        if (showDebug) {
            SectionCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = "Debug Log",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.height(120.dp),
                        reverseLayout = true
                    ) {
                        items(logs.take(10)) { log ->
                            Text(
                                text = log,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
