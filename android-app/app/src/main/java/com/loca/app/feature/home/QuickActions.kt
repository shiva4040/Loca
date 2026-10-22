package com.loca.app.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*

import androidx.compose.material.icons.rounded.LocationOn

@Composable
fun QuickActions(
    onCheckInClick: () -> Unit,
    onSosClick: () -> Unit,
    onCreateBubbleClick: () -> Unit = {},
    onSimulateImpactClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.Start
    ) {
        // Primary Check In Button
        GlassPrimaryButton(
            onClick = onCheckInClick,
            leadingIcon = Icons.Rounded.CheckCircle,
            text = "Check In"
        )

        // Create Bubble Zone Button
        GlassButton(
            onClick = onCreateBubbleClick,
            backgroundColor = Color(0x338B5CF6),
            borderColor = Color(0x668B5CF6),
            contentColor = Color(0xFFDDD6FE),
            leadingIcon = Icons.Rounded.LocationOn,
            text = "Create Bubble"
        )

        // Emergency SOS Button
        GlassEmergencyButton(
            onClick = onSosClick,
            text = "SOS"
        )

        // Simulation Trigger (Frontend testing)
        GlassButton(
            onClick = onSimulateImpactClick,
            backgroundColor = Color(0x33000000),
            borderColor = Color(0x33FFFFFF),
            contentColor = LocaColors.WarningAmber,
            leadingIcon = Icons.Rounded.Bolt,
            text = "Test Impact"
        )
    }
}

@Composable
fun SosConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        title = {
            Text(
                text = "SEND EMERGENCY SOS?",
                style = MaterialTheme.typography.titleLarge,
                color = LocaColors.EmergencyRed
            )
        },
        text = {
            Text(
                text = "Your current Circle members and emergency contacts will be immediately alerted with your real-time location.",
                style = MaterialTheme.typography.bodyLarge,
                color = LocaColors.TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
            ) {
                Text("SEND SOS", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextPrimary)
            }
        }
    )
}
