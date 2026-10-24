package com.loca.app.feature.emergency

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.LocaApplication
import com.loca.app.core.design.*
import com.loca.app.data.model.EmergencyStatus
import kotlinx.coroutines.launch

/**
 * Dedicated Emergency Countdown Activity that appears over the lock screen (keyguard)
 * and turns the screen on when an impact/accident is detected.
 */
class EmergencyCountdownActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 1. Configure lock screen and wake up window flags
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            LocaTheme {
                EmergencyCountdownScreen(
                    onDismiss = { finish() }
                )
            }
        }
    }
}

@Composable
fun EmergencyCountdownScreen(
    onDismiss: () -> Unit
) {
    val app = LocaApplication.instance
    val emergencyRepo = app.emergencyRepository
    val impactRepo = app.impactRepository
    val circleRepo = app.circleRepository

    val emergencyStatus by emergencyRepo.emergencyStatus.collectAsState()
    val countdownRemaining by emergencyRepo.countdownRemaining.collectAsState()
    val activeEvent by emergencyRepo.activeEmergencyEvent.collectAsState()
    val currentCircle by circleRepo.currentCircle.collectAsState()
    val isAlarmPlaying by app.alertAudioPlayer.isEmergencyAlarmActive.collectAsState()
    val sosDeliveryStatus by emergencyRepo.sosDeliveryStatus.collectAsState()
    val audioDiagnostics = remember { app.alertAudioPlayer.getDiagnostics() }

    val coroutineScope = rememberCoroutineScope()

    // Automatically finish activity once status is RESOLVED or CANCELLED
    LaunchedEffect(emergencyStatus) {
        if (emergencyStatus == EmergencyStatus.RESOLVED || emergencyStatus == EmergencyStatus.CANCELLED) {
            onDismiss()
        }
    }

    // Pulsing circle animation
    val infiniteTransition = rememberInfiniteTransition(label = "emergency_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0D0204) // High-contrast deep alert dark background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header Warning Badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(Color(0x33EF4444))
                        .border(1.5.dp, LocaColors.EmergencyRed, PillShape)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "⚠️ POSSIBLE ACCIDENT DETECTED",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = Color(0xFFFCA5A5),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (emergencyStatus == EmergencyStatus.ACTIVE) {
                        "🚨 SOS Broadcasted"
                    } else {
                        "Are you okay?"
                    },
                    style = MaterialTheme.typography.headlineLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Black
                    ),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (emergencyStatus == EmergencyStatus.ACTIVE) {
                        "Your Circle and emergency contacts have been notified with your GPS coordinates."
                    } else {
                        "Emergency SOS will be sent to your Circle automatically when the timer reaches zero."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = LocaColors.TextSecondary,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp)
                )
            }

            // Central Pulsing Countdown Ring
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(Color(0x22EF4444))
                    .border(4.dp, LocaColors.EmergencyRed, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (emergencyStatus == EmergencyStatus.ACTIVE) {
                        Text(
                            text = "SOS",
                            style = MaterialTheme.typography.displayLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 48.sp
                            )
                        )
                        Text(
                            text = "SENT",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = LocaColors.EmergencyRed,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    } else {
                        Text(
                            text = String.format("%02d", countdownRemaining),
                            style = MaterialTheme.typography.displayLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 72.sp
                            )
                        )
                        Text(
                            text = "SECONDS",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color(0xFFFCA5A5),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            )
                        )
                    }
                }
            }

            // Alarm & Circle Info Card
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Actionable Warning Banner if muted or low volume
                if (audioDiagnostics.actionableWarning != null || audioDiagnostics.isVolumeMuted) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(GlassCardShape)
                            .background(Color(0x33F59E0B))
                            .border(1.dp, Color(0xFFF59E0B), GlassCardShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = audioDiagnostics.actionableWarning ?: "⚠️ Audio is muted or volume is low. Turn up alarm volume immediately!",
                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFDE68A), fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Audio & Vibration Status Indicator
                Row(
                    modifier = Modifier
                        .clip(GlassCardShape)
                        .background(Color(0x22FFFFFF))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (audioDiagnostics.isVolumeMuted) {
                            "🔇 Siren: Muted · 📳 Haptics: Active"
                        } else if (isAlarmPlaying) {
                            "🔊 Siren: Sounding · 📳 Haptics: Active"
                        } else {
                            "🔊 Siren: Active (USAGE_ALARM) · 📳 Haptics: Active"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (audioDiagnostics.isVolumeMuted) Color(0xFFFBBF24) else Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Member & Device Identity and SOS delivery info
                val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
                val memberLabel = activity?.intent?.getStringExtra("EXTRA_MEMBER_NAME") ?: activeEvent?.initiatedBy ?: "You"
                val deviceLabel = activity?.intent?.getStringExtra("EXTRA_DEVICE_NAME") ?: "This device"
                val severityLabel = activity?.intent?.getStringExtra("EXTRA_SEVERITY") ?: "High"

                Text(
                    text = "👤 $memberLabel · 📱 $deviceLabel ($severityLabel Severity)\nEmergency Contact: ${currentCircle?.name ?: "Primary Circle"}\nSOS Status: ${if (emergencyStatus == EmergencyStatus.ACTIVE) "ESCALATED ($sosDeliveryStatus)" else "PENDING COUNTDOWN ($countdownRemaining s)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextTertiary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Primary Large "I'M SAFE" Button
                Button(
                    onClick = {
                        coroutineScope.launch {
                            emergencyRepo.markSafe()
                            impactRepo.dismissActiveSafetyCheck()
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LocaColors.SafetyGreen,
                        contentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                ) {
                    Text(
                        text = "✓ I'M SAFE — CANCEL ALERT",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            letterSpacing = 0.5.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Secondary "SEND SOS NOW" Button
                if (emergencyStatus != EmergencyStatus.ACTIVE) {
                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                emergencyRepo.triggerSOS("User (Immediate Escalation)")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = PillShape,
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, LocaColors.EmergencyRed),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = LocaColors.EmergencyRed
                        )
                    ) {
                        Text(
                            text = "🚨 SEND SOS NOW",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        )
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF))
                    ) {
                        Text(
                            text = "Return to Map",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}
