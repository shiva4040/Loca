package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
    var selectedCategory by remember { mutableStateOf("Members") }
    val categories = listOf(
        "Members" to Icons.Rounded.People,
        "Pets" to Icons.Rounded.Pets,
        "Keys" to Icons.Rounded.VpnKey,
        "Luggage" to Icons.Rounded.Luggage
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.ObsidianSurface,
        contentColor = LocaColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(PillShape)
                    .background(Color(0x33FFFFFF))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            // 1. Category Chips (Members, Pets, Keys, Luggage)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(categories) { (category, icon) ->
                    val isSelected = selectedCategory == category
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(if (isSelected) LocaColors.VioletCore else LocaColors.ObsidianElevated)
                            .border(
                                1.dp,
                                if (isSelected) LocaColors.VioletBright.copy(alpha = 0.6f) else LocaColors.HairlineSubtle,
                                PillShape
                            )
                            .clickable { selectedCategory = category }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = category,
                            tint = if (isSelected) Color.White else LocaColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (isSelected) Color.White else LocaColors.TextSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedCategory) {
                "Members" -> {
                    // Header Subtitle: Circle info
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${circle?.name ?: "Circle"} · ${members.size} people",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = LocaColors.TextDarkSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Show All",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = LocaColors.Life360Purple,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .clip(PillShape)
                                .clickable { onShowAllMembers() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Members List
                    if (members.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No members in this circle yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextDarkSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(members, key = { it.id }) { member ->
                                Life360MemberRowItem(
                                    member = member,
                                    onClick = { onMemberClick(member) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Life360 "+ Add a person" button
                    OutlinedButton(
                        onClick = onInviteClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = PillShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.VioletBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = LocaColors.VioletSoftBg,
                            contentColor = LocaColors.VioletBright
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = LocaColors.VioletBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Add a person",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = LocaColors.VioletBright
                        )
                    }
                }
                else -> {
                    // Tiles / Pets / Keys placeholder
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = when (selectedCategory) {
                                    "Pets" -> Icons.Rounded.Pets
                                    "Keys" -> Icons.Rounded.VpnKey
                                    else -> Icons.Rounded.Luggage
                                },
                                contentDescription = null,
                                tint = LocaColors.Life360Purple,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Track $selectedCategory with Loca",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Attach Bluetooth tags to keep your $selectedCategory safe.",
                                style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onInviteClick,
                                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                                shape = PillShape
                            ) {
                                Text("Add a $selectedCategory Tracker", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Life360MemberRowItem(
    member: Member,
    onClick: () -> Unit
) {
    val avatarBg = getMemberAvatarColor(member)

    val statusText = when {
        member.isEmergency -> "SOS Active · Alerting circle"
        member.activity == com.loca.app.data.model.ActivityState.DRIVING -> "Driving · ${member.speedKmh.toInt()} km/h"
        member.activity == com.loca.app.data.model.ActivityState.WALKING -> "Walking · ${member.speedKmh.toInt()} km/h"
        member.activity == com.loca.app.data.model.ActivityState.CYCLING -> "Cycling · ${member.speedKmh.toInt()} km/h"
        member.hasValidLocation && member.lastUpdatedText.isNotBlank() && member.lastUpdatedText != "No location reported" -> {
            "At Home · ${member.lastUpdatedText}"
        }
        member.hasValidLocation -> "At Home · Just now"
        else -> "Location sharing paused"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            // Life360 Avatar with Battery Pill Badge at the bottom-right corner
            Box(
                modifier = Modifier.size(52.dp)
            ) {
                // Circle Avatar with Skeuomorphic Enamel Bezel & Specular Ring
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .align(Alignment.TopStart)
                        .shadow(3.dp, CircleShape, ambientColor = NeuColors.ShadowDarkSoft, spotColor = NeuColors.ShadowDark)
                        .clip(CircleShape)
                        .background(avatarBg)
                        .border(
                            skeuoBevelBorder(width = 1.5.dp, lightColor = Color.White, darkColor = Color(0x6664748B)),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = member.initials,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    )
                }

                // Battery Pill Badge with tactile convex depth
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .shadow(2.dp, PillShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
                        .clip(PillShape)
                        .background(neuConvexBrush())
                        .border(skeuoBevelBorder(width = 0.8.dp), PillShape)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = when {
                            member.battery > 80 -> Icons.Rounded.BatteryFull
                            member.battery > 40 -> Icons.Rounded.Battery5Bar
                            else -> Icons.Rounded.BatteryAlert
                        },
                        contentDescription = "Battery",
                        tint = if (member.battery <= 20) LocaColors.EmergencyRed else LocaColors.SafetyGreen,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "${member.battery}%",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocaColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = if (member.isCurrentUser) "${member.name} (You)" else member.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = LocaColors.TextDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (member.isEmergency) LocaColors.EmergencyRed else LocaColors.TextDarkSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (member.isEmergency) FontWeight.SemiBold else FontWeight.Normal
                    )
                )
            }
        }

        // Right side chevron
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "View",
            tint = Color(0xFFA1A1AA),
            modifier = Modifier.size(20.dp)
        )
    }
}
