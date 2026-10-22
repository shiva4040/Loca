package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.LocaColors
import com.loca.app.data.model.Circle
import com.loca.app.data.model.JoinCircleResult

@Composable
fun JoinCircleDialog(
    isSubmitting: Boolean,
    joinResult: JoinCircleResult?,
    onSubmitCode: (String) -> Unit,
    onCircleJoined: (Circle) -> Unit,
    onDismiss: () -> Unit
) {
    var codeInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Join a Circle",
                    style = MaterialTheme.typography.titleLarge,
                    color = LocaColors.TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = LocaColors.TextSecondary
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Enter the unique, high-entropy join code shared with you by a Circle owner or manager (e.g. FAM-8Q4X-7N2K):",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocaColors.TextSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase().trim() },
                    placeholder = { Text("FAM-XXXX-XXXX", color = LocaColors.TextTertiary) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocaColors.PrimaryBlue,
                        unfocusedBorderColor = LocaColors.GlassBorder,
                        focusedTextColor = LocaColors.TextPrimary,
                        unfocusedTextColor = LocaColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Result feedback card
                joinResult?.let { result ->
                    when (result) {
                        is JoinCircleResult.Pending -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22F59E0B))
                                    .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Rounded.HourglassTop,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Request Pending Approval",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color(0xFFF59E0B)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = result.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocaColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                        is JoinCircleResult.Joined -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x2210B981))
                                    .border(1.dp, Color(0x6610B981), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = LocaColors.SafetyGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Successfully joined ${result.circle.name}!",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = LocaColors.SafetyGreen
                                    )
                                }
                            }
                        }
                        is JoinCircleResult.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22EF4444))
                                    .border(1.dp, Color(0x66EF4444), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = LocaColors.EmergencyRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = result.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.EmergencyRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (joinResult is JoinCircleResult.Joined) {
                Button(
                    onClick = {
                        onCircleJoined(joinResult.circle)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                ) {
                    Text("View Circle")
                }
            } else if (joinResult is JoinCircleResult.Pending) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                ) {
                    Text("Done")
                }
            } else {
                Button(
                    onClick = {
                        if (codeInput.isNotBlank()) {
                            onSubmitCode(codeInput)
                        }
                    },
                    enabled = codeInput.isNotBlank() && !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Submit Request")
                }
            }
        },
        dismissButton = {
            if (joinResult !is JoinCircleResult.Joined && joinResult !is JoinCircleResult.Pending) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = LocaColors.TextSecondary)
                }
            }
        }
    )
}
