package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*
import com.loca.app.data.model.Circle
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircleMembersSheet(
    circle: Circle?,
    members: List<Member>,
    onDismiss: () -> Unit,
    onMemberClick: (Member) -> Unit,
    onShowAllMembers: () -> Unit,
    onInviteClick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        contentColor = LocaColors.TextPrimary,
        shape = SheetShape,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(PillShape)
                    .background(Color(0x40FFFFFF))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp)
        ) {
            // Header Row: Circle Title, Member Count & Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = circle?.name ?: "Circle Members",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                    val liveCount = members.count { it.locationState == LocationState.LIVE }
                    val reportingCount = members.count { it.hasValidLocation }
                    Text(
                        text = "${members.size} members · $liveCount live · $reportingCount with location",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = onDismiss,
                        size = 38.dp,
                        iconSize = 18.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons Row: Show All Members & Invite
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPrimaryButton(
                    onClick = onShowAllMembers,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.ZoomOutMap,
                    text = "Show All Members"
                )

                GlassButton(
                    onClick = onInviteClick,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.PersonAdd,
                    text = "Invite Member"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Member list items
            if (members.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.People,
                            contentDescription = null,
                            tint = LocaColors.TextSecondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No members in this circle yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = LocaColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Share your invite code to start sharing real-time locations.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocaColors.TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(members, key = { it.id }) { member ->
                        MemberRowItem(
                            member = member,
                            onClick = { onMemberClick(member) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRowItem(
    member: Member,
    onClick: () -> Unit
) {
    val badgeText = when {
        member.isEmergency -> "EMERGENCY"
        member.online && member.locationState == LocationState.LIVE -> "LIVE"
        member.online -> "ONLINE"
        member.locationState == LocationState.STALE || member.locationState == LocationState.LAST_KNOWN -> "LAST KNOWN"
        else -> "OFFLINE"
    }

    val badgeDotColor = when {
        member.isEmergency -> LocaColors.EmergencyRed
        member.online || member.locationState == LocationState.LIVE -> LocaColors.SafetyGreen
        member.locationState == LocationState.STALE || member.locationState == LocationState.LAST_KNOWN -> LocaColors.WarningAmber
        else -> LocaColors.TextTertiary
    }

    val badgeBgColor = when {
        member.isEmergency -> Color(0x33EF4444)
        member.online || member.locationState == LocationState.LIVE -> Color(0x2610B981)
        member.locationState == LocationState.STALE || member.locationState == LocationState.LAST_KNOWN -> Color(0x33F59E0B)
        else -> Color(0x2664748B)
    }

    val badgeTextColor = when {
        member.isEmergency -> LocaColors.EmergencyRed
        member.online || member.locationState == LocationState.LIVE -> LocaColors.SafetyGreenLight
        member.locationState == LocationState.STALE || member.locationState == LocationState.LAST_KNOWN -> LocaColors.WarningAmberLight
        else -> LocaColors.TextSecondary
    }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocaShapes.medium)
            .clickable(onClick = onClick),
        shape = LocaShapes.medium,
        backgroundColor = if (member.isCurrentUser) Color(0x1F3B82F6) else LocaColors.GlassSurfaceCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Avatar with Live Dot
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (member.isCurrentUser) LocaColors.PrimaryBlue else Color(0xFF2563EB)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member.initials,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(badgeDotColor)
                            .border(1.5.dp, LocaColors.BackgroundDark, CircleShape)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (member.isCurrentUser) "${member.name} (You)" else member.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LocaColors.TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(
                            text = badgeText,
                            dotColor = badgeDotColor,
                            backgroundColor = badgeBgColor,
                            borderColor = badgeDotColor,
                            textColor = badgeTextColor
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = if (member.hasValidLocation) member.lastUpdatedText else "No location reported",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocaColors.TextSecondary
                        )
                    }
                }
            }

            // Right side: Battery & Focus Arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (member.hasValidLocation) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                member.battery > 80 -> Icons.Rounded.BatteryFull
                                member.battery > 50 -> Icons.Rounded.Battery5Bar
                                member.battery > 20 -> Icons.Rounded.Battery3Bar
                                else -> Icons.Rounded.BatteryAlert
                            },
                            contentDescription = "Battery",
                            tint = if (member.battery <= 20) LocaColors.EmergencyRed else LocaColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${member.battery}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextSecondary
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Focus",
                    tint = LocaColors.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
