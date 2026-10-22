package com.loca.app.feature.members

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*
import com.loca.app.data.model.Circle
import com.loca.app.data.model.CircleJoinCode
import com.loca.app.data.model.JoinCircleResult

@Composable
fun InviteDialog(
    circle: Circle?,
    activeJoinCode: CircleJoinCode?,
    pendingRequestsCount: Int,
    isLoadingCode: Boolean,
    joinCodeError: String? = null,
    joinResult: JoinCircleResult?,
    onRetryLoadCode: () -> Unit = {},
    onCreateCircle: (() -> Unit)? = null,
    onSubmitJoinCode: (String) -> Unit,
    onRegenerateCode: () -> Unit,
    onRevokeCode: () -> Unit,
    onOpenRequests: () -> Unit,
    onClearResult: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var joinCodeInput by remember { mutableStateOf("") }
    var showRevokeConfirm by remember { mutableStateOf(false) }

    val hasSelectedCircle = circle != null && circle.id.isNotBlank()
    val isOwner = circle?.isOwner == true

    // Code State Computation
    val isCodeRevoked = activeJoinCode != null && !activeJoinCode.isActive
    val hasValidActiveCode = activeJoinCode != null && activeJoinCode.isActive && activeJoinCode.code.isNotBlank()
    val isFallbackActive = activeJoinCode == null && (circle?.inviteCode?.isNotBlank() == true)
    val isCodeActive = (hasValidActiveCode || isFallbackActive) && !isCodeRevoked

    val effectiveCode: String? = when {
        hasValidActiveCode -> activeJoinCode?.code
        isFallbackActive -> circle?.inviteCode
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Circle Invitation",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = if (hasSelectedCircle) circle!!.name else "No Circle Selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasSelectedCircle) LocaColors.PrimaryBlueHover else LocaColors.TextSecondary
                    )
                }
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (!hasSelectedCircle) {
                    // State 1: No Circle Selected
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x22EF4444))
                            .border(1.dp, Color(0x66EF4444), RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.GroupOff,
                                contentDescription = null,
                                tint = LocaColors.EmergencyRed,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No Circle Selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "A Circle must be selected before you can view, generate, or share invitation join codes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            if (onCreateCircle != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                GlassPrimaryButton(
                                    onClick = {
                                        onDismiss()
                                        onCreateCircle()
                                    },
                                    leadingIcon = Icons.Rounded.Add,
                                    text = "Create Circle"
                                )
                            }
                        }
                    }
                } else {
                    // Circle is selected
                    Text(
                        text = "Share this secure join code with members to invite them to ${circle!!.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocaColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Invitation Code Status Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isLoadingCode -> LocaColors.GlassSurfaceCard
                                    isCodeRevoked -> Color(0x22EF4444)
                                    isCodeActive -> Color(0x333B82F6)
                                    else -> Color(0x22F59E0B)
                                }
                            )
                            .border(
                                1.5.dp,
                                when {
                                    isLoadingCode -> LocaColors.GlassBorder
                                    isCodeRevoked -> Color(0x66EF4444)
                                    isCodeActive -> Color(0x663B82F6)
                                    else -> Color(0x66F59E0B)
                                },
                                RoundedCornerShape(12.dp)
                            )
                            .padding(vertical = 16.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoadingCode) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = LocaColors.PrimaryBlueHover,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Loading invitation code...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocaColors.TextSecondary
                                )
                            }
                        } else if (joinCodeError != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = joinCodeError,
                                    color = LocaColors.EmergencyRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(onClick = onRetryLoadCode) {
                                    Text("Retry", fontSize = 12.sp)
                                }
                            }
                        } else if (isCodeRevoked) {
                            // Revoked state
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "CODE REVOKED",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        color = LocaColors.EmergencyRed
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "This invitation code was revoked and cannot be used to join.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocaColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (isCodeActive && effectiveCode != null) {
                            // Active Code state
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = effectiveCode,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 2.sp,
                                        color = LocaColors.PrimaryBlueHover
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (activeJoinCode?.usesCount != null) {
                                        "Uses: ${activeJoinCode.usesCount}${if (activeJoinCode.maxUses != null) "/${activeJoinCode.maxUses}" else ""}"
                                    } else {
                                        "Active Join Code"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocaColors.TextSecondary
                                )
                            }
                        } else {
                            // No Active Code state
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "NO ACTIVE CODE",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF59E0B)
                                    )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isOwner) {
                                        "Generate a secure join code to invite members."
                                    } else {
                                        "Ask the Circle owner to generate an invitation code."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocaColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Copy & Share Row (strictly enabled only if code is active)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPrimaryButton(
                            onClick = {
                                if (isCodeActive && effectiveCode != null) {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Loca Circle Join Code", effectiveCode))
                                    Toast.makeText(context, "Copied '$effectiveCode' to clipboard!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = isCodeActive && effectiveCode != null,
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Rounded.ContentCopy,
                            text = "Copy Code"
                        )

                        GlassButton(
                            onClick = {
                                if (isCodeActive && effectiveCode != null) {
                                    val shareText = "Join my Circle \"${circle.name}\" on LOCA!\n\n" +
                                            "Join Code: $effectiveCode\n\n" +
                                            "How to join:\n" +
                                            "1. Open the LOCA app\n" +
                                            "2. Go to Circle Members -> Join Circle\n" +
                                            "3. Enter the code $effectiveCode to request access."

                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Invite to join ${circle.name} on LOCA")
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    try {
                                        context.startActivity(Intent.createChooser(intent, "Share Circle Invitation"))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Could not open share options", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = isCodeActive && effectiveCode != null,
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Rounded.Share,
                            text = "Share"
                        )
                    }

                    // Owner/Admin Management Controls
                    if (isOwner) {
                        Spacer(modifier = Modifier.height(12.dp))

                        if (!isCodeActive) {
                            // If code is revoked or missing, show prominent Generate / Regenerate button
                            GlassPrimaryButton(
                                onClick = onRegenerateCode,
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = Icons.Rounded.Refresh,
                                text = if (isCodeRevoked) "Regenerate Join Code" else "Generate Join Code"
                            )
                        } else {
                            // Code is active -> options to Regenerate or Revoke
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onRegenerateCode,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Regenerate", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { showRevokeConfirm = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocaColors.EmergencyRed),
                                    border = ButtonDefaults.outlinedButtonBorder.copy(
                                        brush = androidx.compose.ui.graphics.SolidColor(LocaColors.EmergencyRed.copy(alpha = 0.5f))
                                    ),
                                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Revoke", fontSize = 11.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Pending Requests Button with Badge
                        Button(
                            onClick = onOpenRequests,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x3310B981)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.People, contentDescription = null, tint = LocaColors.SafetyGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pendingRequestsCount > 0) "Pending Requests ($pendingRequestsCount)" else "Review Join Requests",
                                color = LocaColors.SafetyGreen,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 16.dp),
                    color = LocaColors.GlassBorder
                )

                // Section 2: Join Another Circle
                Text(
                    text = "ENTER A JOIN CODE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LocaColors.TextTertiary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter a code provided by a Circle manager (e.g. FAM-8Q4X-7N2K) to request membership.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = {
                            joinCodeInput = it.uppercase()
                            if (joinResult != null) onClearResult()
                        },
                        placeholder = { Text("e.g. FAM-8Q4X-7N2K", color = LocaColors.TextTertiary, fontSize = 13.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LocaColors.PrimaryBlue,
                            unfocusedBorderColor = LocaColors.GlassBorder,
                            focusedTextColor = LocaColors.TextPrimary,
                            unfocusedTextColor = LocaColors.TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = {
                            if (joinCodeInput.isNotBlank()) {
                                onSubmitJoinCode(joinCodeInput)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Join", fontWeight = FontWeight.SemiBold)
                    }
                }

                // Join Result Status Feedback
                joinResult?.let { result ->
                    Spacer(modifier = Modifier.height(10.dp))
                    when (result) {
                        is JoinCircleResult.Pending -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x22F59E0B))
                                    .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(8.dp))
                                    .padding(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Rounded.HourglassTop,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Request Pending Approval",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = Color(0xFFF59E0B)
                                        )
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
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x2210B981))
                                    .border(1.dp, Color(0x6610B981), RoundedCornerShape(8.dp))
                                    .padding(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = LocaColors.SafetyGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Joined ${result.circle.name} successfully!",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = LocaColors.SafetyGreen
                                    )
                                }
                            }
                        }
                        is JoinCircleResult.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x22EF4444))
                                    .border(1.dp, Color(0x66EF4444), RoundedCornerShape(8.dp))
                                    .padding(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = LocaColors.EmergencyRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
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
            TextButton(onClick = onDismiss) {
                Text("Done", color = LocaColors.PrimaryBlue)
            }
        }
    )

    if (showRevokeConfirm) {
        AlertDialog(
            onDismissRequest = { showRevokeConfirm = false },
            title = { Text("Revoke Join Code?", color = LocaColors.TextPrimary) },
            text = {
                Text(
                    "Anyone with the current code will no longer be able to request to join this Circle. You can generate a new code at any time.",
                    color = LocaColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeConfirm = false
                        onRevokeCode()
                    }
                ) {
                    Text("Revoke Code", color = LocaColors.EmergencyRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeConfirm = false }) {
                    Text("Cancel", color = LocaColors.TextSecondary)
                }
            }
        )
    }
}
