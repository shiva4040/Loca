package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*

@Composable
fun Life360ActionPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .shadow(4.dp, PillShape, ambientColor = Color(0x20000000), spotColor = Color(0x20000000))
            .clip(PillShape)
            .background(Color.White)
            .border(0.8.dp, Color(0xFFE5E7EB), PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = iconColor,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = LocaColors.TextDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            )
        }
    }
}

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
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start
    ) {
        // Life360 Check In Pill
        Life360ActionPill(
            text = "Check in",
            icon = Icons.Rounded.LocationOn,
            iconColor = LocaColors.Life360Purple,
            onClick = onCheckInClick
        )

        // Life360 SOS Pill
        Life360ActionPill(
            text = "SOS",
            icon = Icons.Rounded.Warning,
            iconColor = LocaColors.EmergencyRed,
            onClick = onSosClick
        )

        // Create Bubble Zone Pill
        Life360ActionPill(
            text = "Bubble",
            icon = Icons.Rounded.CheckCircle,
            iconColor = LocaColors.Life360Purple,
            onClick = onCreateBubbleClick
        )

        // Simulation Trigger
        Life360ActionPill(
            text = "Test Crash",
            icon = Icons.Rounded.Bolt,
            iconColor = LocaColors.WarningAmber,
            onClick = onSimulateImpactClick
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
        containerColor = Color.White,
        title = {
            Text(
                text = "SEND EMERGENCY SOS?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = LocaColors.EmergencyRed
            )
        },
        text = {
            Text(
                text = "Your current Circle members and emergency contacts will be immediately alerted with your real-time location.",
                style = MaterialTheme.typography.bodyLarge,
                color = LocaColors.TextDarkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
            ) {
                Text("SEND SOS", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextDarkSecondary)
            }
        }
    )
}
