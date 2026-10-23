package com.loca.app.feature.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.loca.app.core.design.*
import com.loca.app.data.model.Circle

/**
 * Top Dropdown Circle Switcher matching Life360 reference design (media_1792767020308.png).
 *
 * Visual hierarchy:
 * 1. Top status bar padding.
 * 2. Header row: Centered pill [Family ▲] and Top-right +👤 purple button.
 * 3. Active circle row: Left vertical purple accent bar, cluster avatar (orange initial + cyan +2 badge),
 *    bold title, and purple checkmark.
 * 4. Two solid filled purple pill buttons: [ Create a Circle ] and [ Join a Circle ].
 * 5. Full-screen dark scrim below the dropdown card, dismissing on outside tap.
 */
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
    ) {
        // 1. Dark semi-transparent scrim covering screen below
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x66000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )

        // 2. Top-attached Life360 Dropdown Surface
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .shadow(16.dp, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                // Header Row: Centered Pill [Family ▲] and Top-Right +👤
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    // Centered Pill Button (clicking it collapses the switcher)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .shadow(2.dp, PillShape, ambientColor = Color(0x15000000))
                            .clip(PillShape)
                            .clickable { onDismiss() },
                        shape = PillShape,
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = selectedCircle?.name ?: "Family",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark,
                                    fontSize = 16.sp
                                )
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropUp,
                                contentDescription = "Close",
                                tint = LocaColors.Life360Purple,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Top Right: +👤 Add Person / Manage Members
                    IconButton(
                        onClick = {
                            onDismiss()
                            onManageMembers()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAddAlt1,
                            contentDescription = "Add Person",
                            tint = LocaColors.Life360Purple,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Circles List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    circles.forEach { circle ->
                        val isCurrent = circle.id == selectedCircle?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) Color(0xFFF9F7FF) else Color.Transparent)
                                .clickable {
                                    onSelectCircle(circle.id)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Far Left: Vertical purple accent bar indicator
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isCurrent) LocaColors.Life360Purple else Color.Transparent)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            // Overlapping Life360 Avatar Cluster (Orange initial + Cyan count badge)
                            CircleAvatarCluster(
                                circleName = circle.name,
                                membersCount = circle.membersCount
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            // Circle name & metadata
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = circle.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                            color = LocaColors.TextDark,
                                            fontSize = 17.sp
                                        )
                                    )
                                    if (circle.isOwner) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "ADMIN",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = LocaColors.Life360Purple,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = "${circle.membersCount} members",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = LocaColors.TextDarkSecondary,
                                        fontSize = 13.sp
                                    )
                                )
                            }

                            // Right: Purple Checkmark for active circle
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = LocaColors.Life360Purple,
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .size(24.dp)
                                )
                            } else {
                                if (circle.isOwner) {
                                    IconButton(
                                        onClick = { onDeleteCircle(circle) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = LocaColors.EmergencyRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onLeaveCircle(circle) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ExitToApp,
                                            contentDescription = "Leave",
                                            tint = LocaColors.EmergencyRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Life360 Side-by-Side Solid Purple Pill Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Button 1: Create a Circle
                    Button(
                        onClick = onCreateCircle,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LocaColors.Life360Purple,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        Text(
                            text = "Create a Circle",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    // Button 2: Join a Circle
                    Button(
                        onClick = onJoinCircle,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LocaColors.Life360Purple,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        Text(
                            text = "Join a Circle",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Renders Life360's overlapping circle avatars cluster:
 * Orange circle with initial + overlapping cyan circle with "+count" and white border.
 */
@Composable
fun CircleAvatarCluster(
    circleName: String,
    membersCount: Int,
    modifier: Modifier = Modifier
) {
    val initial = circleName.firstOrNull()?.uppercase() ?: "F"
    val countBadge = if (membersCount > 1) "+${membersCount - 1}" else "+1"

    Box(
        modifier = modifier.size(46.dp),
        contentAlignment = Alignment.Center
    ) {
        // Base Avatar: Orange circle with white initial
        Box(
            modifier = Modifier
                .size(34.dp)
                .align(Alignment.TopStart)
                .clip(CircleShape)
                .background(Color(0xFFF97316)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }

        // Overlapping Cyan Count Badge
        Box(
            modifier = Modifier
                .size(24.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(Color(0xFF06B6D4))
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = countBadge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}
