package com.loca.app.feature.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberDetailSheet(
    member: Member,
    onDismiss: () -> Unit,
    onViewOnMap: () -> Unit,
    isFollowing: Boolean = false,
    onFollowMember: () -> Unit = {},
    onNavigate: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDriving: () -> Unit,
    onRefreshLocation: () -> Unit = {},
    onFitAllMembers: () -> Unit = {},
    onOpenSafety: () -> Unit = {},
    onOpenPlaces: () -> Unit = {},
    onOpenStreetView: () -> Unit = {}
) {
    val context = LocalContext.current
    var showProfileDialog by remember { mutableStateOf(false) }
    var isMoreActionsExpanded by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        contentColor = LocaColors.TextPrimary,
        shape = SheetShape,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(PillShape)
                    .background(Color(0x33FFFFFF))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 36.dp)
        ) {
            // 1. HEADER ROW: Avatar, Name, Status Badge, Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(getMemberAvatarColor(member)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member.initials,
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextPrimary,
                                maxLines = 1
                            )
                            if (member.role.equals("OWNER", ignoreCase = true) || member.role.equals("ADMIN", ignoreCase = true)) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(Color(0x333B82F6))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = member.role.uppercase(),
                                        color = LocaColors.PrimaryBlueHover,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeText = when {
                                member.isEmergency -> "EMERGENCY"
                                member.online && member.locationState == LocationState.LIVE -> "LIVE"
                                member.online -> "ONLINE"
                                member.locationState == LocationState.STALE -> "LAST KNOWN"
                                else -> "OFFLINE"
                            }
                            val badgeDotColor = when {
                                member.isEmergency -> LocaColors.EmergencyRed
                                member.online || member.locationState == LocationState.LIVE -> LocaColors.SafetyGreen
                                member.locationState == LocationState.STALE -> LocaColors.WarningAmber
                                else -> LocaColors.TextTertiary
                            }
                            val badgeBgColor = when {
                                member.isEmergency -> Color(0x33EF4444)
                                member.online || member.locationState == LocationState.LIVE -> Color(0x2610B981)
                                member.locationState == LocationState.STALE -> Color(0x33F59E0B)
                                else -> Color(0x2664748B)
                            }
                            val badgeTextColor = when {
                                member.isEmergency -> LocaColors.EmergencyRed
                                member.online || member.locationState == LocationState.LIVE -> LocaColors.SafetyGreenLight
                                member.locationState == LocationState.STALE -> LocaColors.WarningAmberLight
                                else -> LocaColors.TextSecondary
                            }

                            StatusBadge(
                                text = badgeText,
                                dotColor = badgeDotColor,
                                backgroundColor = badgeBgColor,
                                borderColor = badgeDotColor,
                                textColor = badgeTextColor
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "· ${member.lastUpdatedText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 38.dp,
                    iconSize = 18.dp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. COORDINATES & ADDRESS CARD WITH ONE-TAP COPY
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = LocaColors.ObsidianElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = if (member.locationState == LocationState.LIVE) LocaColors.SafetyGreen else LocaColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val coordText = if (member.hasValidLocation) {
                                String.format("GPS: %.4f, %.4f", member.latitude, member.longitude)
                            } else {
                                "Location unavailable"
                            }
                            Text(
                                text = coordText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LocaColors.TextPrimary
                            )
                            if (member.address.isNotBlank()) {
                                Text(
                                    text = member.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocaColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (member.hasValidLocation) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenStreetView,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Streetview,
                                    contentDescription = "Open Street View",
                                    tint = LocaColors.PrimaryBlueHover,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val statusSuffix = if (member.locationState == LocationState.STALE) " [LAST KNOWN]" else ""
                                    val clipText = "${member.name}: ${member.latitude}, ${member.longitude}$statusSuffix (${member.lastUpdatedText})"
                                    val clip = ClipData.newPlainText("Coordinates", clipText)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "Copied coordinates: $clipText", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Coordinates",
                                    tint = LocaColors.PrimaryBlueHover,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. TELEMETRY 3-CARD ROW: Speed, Battery, Motion State
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Speed Box
                // Speed Box
                NeuCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    elevation = 3.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = LocaColors.TextTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "SPEED",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val speedText = when {
                            !member.hasValidLocation -> "Unavailable"
                            member.locationState == LocationState.OFFLINE -> "Offline"
                            member.locationState == LocationState.STALE || member.locationState == LocationState.LAST_KNOWN -> "Stale"
                            member.speedKmh > 0 -> "${member.speedKmh} km/h"
                            else -> "0 km/h"
                        }
                        Text(
                            text = speedText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    member.locationState != LocationState.LIVE -> LocaColors.TextTertiary
                                    member.speedKmh > 80 -> LocaColors.WarningAmberLight
                                    else -> LocaColors.Life360Purple
                                }
                            )
                        )
                    }
                }

                // Battery Box
                NeuCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    elevation = 3.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (member.batteryCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                contentDescription = null,
                                tint = LocaColors.TextTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "BATTERY",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val batteryText = if (member.battery > 0) "${member.battery}% ${if (member.batteryCharging) "⚡" else ""}" else "Unavailable"
                        Text(
                            text = batteryText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (member.battery < 20) LocaColors.EmergencyRed else LocaColors.SafetyGreenLight
                            )
                        )
                    }
                }

                // Motion / Activity State Box
                NeuCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    elevation = 3.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (member.activity) {
                                    ActivityState.DRIVING -> Icons.Rounded.DirectionsCar
                                    ActivityState.WALKING -> Icons.Rounded.DirectionsWalk
                                    ActivityState.RUNNING -> Icons.Rounded.DirectionsRun
                                    ActivityState.CYCLING -> Icons.Rounded.DirectionsBike
                                    ActivityState.EMERGENCY -> Icons.Rounded.Warning
                                    ActivityState.UNKNOWN -> Icons.Rounded.HelpOutline
                                    else -> Icons.Rounded.Place
                                },
                                contentDescription = null,
                                tint = LocaColors.TextTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "STATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocaColors.TextTertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val stateLabel = when (member.activity) {
                            ActivityState.DRIVING -> "Driving"
                            ActivityState.WALKING -> "Walking"
                            ActivityState.RUNNING -> "Running"
                            ActivityState.CYCLING -> "Cycling"
                            ActivityState.STATIONARY -> "Stationary"
                            ActivityState.EMERGENCY -> "Emergency"
                            ActivityState.UNKNOWN -> "Unknown"
                        }
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextPrimary
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 4. PRIMARY QUICK ACTION CARDS (VIEW, NAVIGATE, HISTORY, DRIVING)
            Text(
                text = "PRIMARY ACTIONS",
                style = MaterialTheme.typography.labelSmall,
                color = LocaColors.TextTertiary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPrimaryButton(
                    onClick = onViewOnMap,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.CenterFocusStrong,
                    text = "View"
                )

                if (isFollowing) {
                    GlassPrimaryButton(
                        onClick = onFollowMember,
                        modifier = Modifier.weight(1f),
                        leadingIcon = Icons.Rounded.MyLocation,
                        text = "Following"
                    )
                } else {
                    GlassButton(
                        onClick = onFollowMember,
                        modifier = Modifier.weight(1f),
                        leadingIcon = Icons.Rounded.PersonPinCircle,
                        text = "Follow"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = onNavigate,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.Navigation,
                    text = "Navigate"
                )

                GlassButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.History,
                    text = "History"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    onClick = onOpenStreetView,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.Streetview,
                    text = "Street View"
                )

                GlassButton(
                    onClick = onOpenDriving,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.DirectionsCar,
                    text = "Driving"
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 5. MORE ACTIONS SECTION (Call, Message, Share Location, Refresh, Fit All, Profile)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MORE FAST ACTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocaColors.TextTertiary
                )
                TextButton(
                    onClick = { isMoreActionsExpanded = !isMoreActionsExpanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (isMoreActionsExpanded) "Collapse" else "Expand",
                        color = LocaColors.PrimaryBlueHover,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            AnimatedVisibility(visible = isMoreActionsExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Row 1: Call & Message
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Phone,
                            title = "Call",
                            subtitle = if (member.phone.isNotBlank()) member.phone else "No phone set",
                            onClick = {
                                if (member.phone.isNotBlank()) {
                                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${member.phone}"))
                                    context.startActivity(dialIntent)
                                } else {
                                    Toast.makeText(context, "${member.name} has not registered a phone number", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )

                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Chat,
                            title = "Message",
                            subtitle = "SMS / Chat",
                            onClick = {
                                if (member.phone.isNotBlank()) {
                                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${member.phone}"))
                                    context.startActivity(smsIntent)
                                } else {
                                    Toast.makeText(context, "${member.name} has not registered a phone number", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    // Row 2: Share Location & Refresh
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Share,
                            title = "Share Location",
                            subtitle = "Send Google Maps Link",
                            onClick = {
                                if (member.hasValidLocation) {
                                    val shareText = "Loca Family Safety: ${member.name}'s authorized location as of ${member.lastUpdatedText} is https://maps.google.com/?q=${member.latitude},${member.longitude}"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "${member.name}'s Location")
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Location"))
                                } else {
                                    Toast.makeText(context, "No location fix available to share", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )

                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Refresh,
                            title = "Refresh",
                            subtitle = "Ping Latest GPS",
                            onClick = {
                                if (member.locationState == LocationState.OFFLINE || (!member.online && member.locationState != LocationState.LIVE)) {
                                    Toast.makeText(context, "${member.name}'s device is currently offline. A fresh GPS update cannot be obtained until the device reconnects.", Toast.LENGTH_LONG).show()
                                } else {
                                    onRefreshLocation()
                                    Toast.makeText(context, "Requesting fresh location from ${member.name}...", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    // Row 3: Fit All Members & View Profile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.ZoomOutMap,
                            title = "Fit All Members",
                            subtitle = "Show Entire Circle",
                            onClick = onFitAllMembers
                        )

                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.AccountCircle,
                            title = "View Profile",
                            subtitle = "Role & ID Details",
                            onClick = { showProfileDialog = true }
                        )
                    }

                    // Row 4: Safety & SOS & Places
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.HealthAndSafety,
                            title = "Safety & SOS",
                            subtitle = if (member.isEmergency) "Active Emergency!" else "Safety Center",
                            onClick = onOpenSafety
                        )

                        ActionCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Place,
                            title = "Places",
                            subtitle = "Safe Zones & Geofence",
                            onClick = onOpenPlaces
                        )
                    }
                }
            }
        }
    }

    // 6. MEMBER PROFILE MODAL DIALOG
    if (showProfileDialog) {
        MemberProfileDialog(
            member = member,
            onDismiss = { showProfileDialog = false }
        )
    }
}

@Composable
private fun ActionCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = LocaColors.ObsidianElevated,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(LocaColors.VioletSoftBg)
                    .border(1.dp, LocaColors.VioletBorder.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = LocaColors.VioletBright,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = LocaColors.TextDark,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextDarkSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun MemberProfileDialog(
    member: Member,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Member Profile", color = LocaColors.TextPrimary, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LocaColors.TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Profile Banner
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(if (member.isCurrentUser) LocaColors.PrimaryBlue else Color(0xFF2563EB)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            member.initials,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            member.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LocaColors.TextPrimary
                        )
                        Text(
                            if (member.email.isNotBlank()) member.email else "No email available",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                    }
                }

                HorizontalDivider(color = LocaColors.GlassBorder)

                // Detail Rows
                ProfileDetailRow(label = "Circle Role", value = member.role.uppercase())
                ProfileDetailRow(label = "Phone Number", value = if (member.phone.isNotBlank()) member.phone else "Not registered")
                ProfileDetailRow(
                    label = "Location Status",
                    value = "${member.locationState.name} (${member.lastUpdatedText})"
                )
                if (member.hasValidLocation) {
                    ProfileDetailRow(
                        label = "GPS Coordinates",
                        value = String.format("%.5f, %.5f", member.latitude, member.longitude)
                    )
                }
                ProfileDetailRow(
                    label = "Telemetry",
                    value = "${member.speedKmh} km/h · ${member.battery}% battery ${if (member.batteryCharging) "(Charging)" else ""}"
                )
                ProfileDetailRow(label = "Motion Activity", value = member.activity.name.lowercase().replaceFirstChar { it.uppercase() })
                ProfileDetailRow(label = "Member ID", value = member.id.take(12) + "...")
            }
        },
        confirmButton = {
            GlassPrimaryButton(
                onClick = onDismiss,
                text = "Close"
            )
        }
    )
}

@Composable
private fun ProfileDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocaColors.TextTertiary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = LocaColors.TextPrimary
        )
    }
}
