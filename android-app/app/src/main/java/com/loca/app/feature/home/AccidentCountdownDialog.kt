package com.loca.app.feature.home

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.loca.app.core.design.*

@Composable
fun AccidentCountdownDialog(
    countdownRemaining: Int,
    onImSafeClick: () -> Unit,
    onSendSosNowClick: () -> Unit = {}
) {
    val infiniteTransition = rememberInfiniteTransition(label = "countdown_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Dialog(
        onDismissRequest = {}, // Cannot be dismissed by outside click
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        BorderBeamContainer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            cornerRadius = 24.dp,
            beamColor = LocaColors.EmergencyRedLight,
            secondaryColor = LocaColors.EmergencyRedDark,
            backgroundColor = Color(0xFA140609),
            active = true
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Warning badge
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(Color(0x33EF4444))
                        .border(1.dp, Color(0x66EF4444), PillShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⚠️ POSSIBLE ACCIDENT DETECTED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFFCA5A5),
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Are you okay?",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                )

                Text(
                    text = "Emergency alert will be broadcasted to your Circle in",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocaColors.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Pulsing Countdown Circle
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(Color(0x33EF4444))
                        .border(3.dp, LocaColors.EmergencyRed, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format("%02d", countdownRemaining),
                        style = MaterialTheme.typography.displayLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 42.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Alarm sounding indicator
                Text(
                    text = "🔊 Loud alarm sounding...",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFFCA5A5),
                        fontWeight = FontWeight.SemiBold
                    )
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Primary I'M SAFE — CANCEL ALERT Button
                Button(
                    onClick = onImSafeClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.SafetyGreen)
                ) {
                    Text(
                        text = "✓ I'M SAFE — CANCEL ALERT",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Secondary SEND SOS NOW Button
                OutlinedButton(
                    onClick = onSendSosNowClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = PillShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.EmergencyRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocaColors.EmergencyRed)
                ) {
                    Text(
                        text = "🚨 SEND SOS NOW",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
