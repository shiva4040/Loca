package com.loca.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*
import com.loca.app.data.model.Circle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircleSelectorSheet(
    circles: List<Circle>,
    selectedCircle: Circle?,
    onSelectCircle: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreateCircle: () -> Unit,
    onEditCircle: (Circle) -> Unit,
    onDeleteCircle: (Circle) -> Unit,
    onLeaveCircle: (Circle) -> Unit,
    onManageMembers: () -> Unit,
    onJoinCircle: () -> Unit = {}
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Your Circles",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = "Switch active circle to view live locations & safety events",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            circles.forEach { circle ->
                val isCurrent = circle.id == selectedCircle?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(GlassCardShape)
                        .background(if (isCurrent) Color(0x333B82F6) else Color(0x0FFFFFFF))
                        .border(1.dp, if (isCurrent) LocaColors.PrimaryBlue else LocaColors.GlassBorder, GlassCardShape)
                        .clickable { onSelectCircle(circle.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(LocaColors.SafetyGreen)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = circle.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocaColors.TextPrimary
                                )
                                if (circle.isOwner) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "OWNER",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocaColors.PrimaryBlue
                                    )
                                }
                            }
                            Text(
                                text = "${circle.membersCount} members · ${circle.onlineCount} online",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocaColors.TextSecondary
                            )
                        }
                    }

                    // Circle action buttons
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Edit Circle button
                        IconButton(
                            onClick = { onEditCircle(circle) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit Circle",
                                tint = LocaColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Delete (Owner) or Leave (Member) button
                        if (circle.isOwner) {
                            IconButton(
                                onClick = { onDeleteCircle(circle) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete Circle",
                                    tint = LocaColors.EmergencyRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { onLeaveCircle(circle) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ExitToApp,
                                    contentDescription = "Leave Circle",
                                    tint = LocaColors.EmergencyRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = LocaColors.PrimaryBlue,
                                modifier = Modifier.padding(start = 4.dp).size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Action rows
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassPrimaryButton(
                    onClick = onCreateCircle,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.Add,
                    text = "Create"
                )

                GlassButton(
                    onClick = onJoinCircle,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.Key,
                    text = "Join with Code"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            GlassButton(
                onClick = onManageMembers,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = Icons.Rounded.People,
                text = "Manage Members & Invites"
            )
        }
    }
}

