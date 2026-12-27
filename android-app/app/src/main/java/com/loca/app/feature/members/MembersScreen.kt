package com.loca.app.feature.members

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.Member
import com.loca.app.feature.home.Life360FloatingIconButton
import com.loca.app.feature.home.MemberDetailSheet
import com.loca.app.feature.home.getMemberAvatarColor

@Composable
fun MembersScreen(
    onNavigateBack: () -> Unit,
    onMemberClick: (Member) -> Unit,
    viewModel: MembersViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val circle = uiState.currentCircle
    val hasSelectedCircle = circle != null && circle.id.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocaColors.ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            // Life360 Membership Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Life360FloatingIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onNavigateBack,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Membership & Circles",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = LocaColors.TextDark,
                            fontSize = 20.sp
                        )
                    )
                    Text(
                        text = "Safety plans, family protection & circle management",
                        style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                // Interactive Loca Membership Plans (Free, Silver, Gold Premium)
                item {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val prefs = remember { context.getSharedPreferences("loca_membership", android.content.Context.MODE_PRIVATE) }
                    var activePlan by remember { mutableStateOf(prefs.getString("active_plan", "FREE") ?: "FREE") }
                    var pendingPlan by remember { mutableStateOf<String?>(null) }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Active Plan Summary Banner (Apple Card / Obsidian BorderBeam)
                        BorderBeamContainer(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 22.dp,
                            beamColor = when (activePlan) {
                                "GOLD" -> Color(0xFFFBBF24)
                                "SILVER" -> Color(0xFFD4D4D8)
                                else -> LocaColors.VioletBright
                            },
                            secondaryColor = LocaColors.VioletCore,
                            backgroundColor = Color(0xFF111116),
                            active = true
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "CURRENT PLAN",
                                        color = LocaColors.TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = when (activePlan) {
                                            "GOLD" -> "Gold Premium"
                                            "SILVER" -> "Silver Protection"
                                            else -> "Loca Free"
                                        },
                                        color = LocaColors.TextPrimary,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(LocaColors.VioletSoftBg)
                                        .border(1.dp, LocaColors.VioletBorder, PillShape)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (activePlan == "FREE") "UPGRADE" else "ACTIVE",
                                        color = LocaColors.VioletBright,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                            }
                        }

                        // Silver Plan Card
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = LocaColors.ObsidianSurface,
                            shadowElevation = 2.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                if (activePlan == "SILVER") 2.dp else 1.dp,
                                if (activePlan == "SILVER") LocaColors.Life360Purple else LocaColors.HairlineSubtle
                            )
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = LocaColors.TextSecondary, modifier = Modifier.size(20.dp))
                                        Text("Silver Plan", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = LocaColors.TextDark)
                                    }
                                    Text("₹199/mo", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LocaColors.Life360Purple)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "7-day location history · Unlimited Places & Geofence alerts · Real-time Crash Detection",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocaColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = { if (activePlan != "SILVER") pendingPlan = "SILVER" },
                                    enabled = activePlan != "SILVER",
                                    shape = PillShape,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (activePlan == "SILVER") "Active Silver Plan" else "Choose Silver",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Gold Premium Plan Card
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = LocaColors.ObsidianSurface,
                            shadowElevation = 3.dp,
                            border = androidx.compose.foundation.BorderStroke(
                                if (activePlan == "GOLD") 2.dp else 1.dp,
                                if (activePlan == "GOLD") Color(0xFFD97706) else Color(0xFFFDE68A)
                            )
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(22.dp))
                                        Text("Gold Premium", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = LocaColors.TextDark)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .background(LocaColors.WarningAmberBg)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text("₹399/mo", color = Color(0xFFD97706), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "30-day location history · Family Impact Broadcast · Priority 24/7 SOS Dispatch · Full Driving Analytics",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocaColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { if (activePlan != "GOLD") pendingPlan = "GOLD" },
                                    enabled = activePlan != "GOLD",
                                    shape = PillShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (activePlan == "GOLD") "Active Gold Premium" else "Start 7-Day Gold Trial",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    pendingPlan?.let { target ->
                        AlertDialog(
                            onDismissRequest = { pendingPlan = null },
                            containerColor = LocaColors.ObsidianSurface,
                            title = {
                                Text(
                                    text = if (target == "GOLD") "Activate Gold Premium" else "Activate Silver Plan",
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            },
                            text = {
                                Text(
                                    text = if (target == "GOLD") {
                                        "Unlock 30-day history, Priority SOS Dispatch, Family Impact Broadcast, and full Driving Reports with a 7-day free trial."
                                    } else {
                                        "Unlock 7-day history, Unlimited Places, and Crash Detection."
                                    },
                                    color = LocaColors.TextSecondary
                                )
                            },
                            confirmButton = {
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = LocaColors.Life360Purple),
                                    onClick = {
                                        prefs.edit().putString("active_plan", target).apply()
                                        activePlan = target
                                        pendingPlan = null
                                    }
                                ) {
                                    Text("Activate Now", color = Color.White)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingPlan = null }) {
                                    Text("Cancel", color = LocaColors.TextSecondary)
                                }
                            }
                        )
                    }
                }

                // Circle Switcher if multiple circles exist
                if (uiState.allCircles.size > 1) {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(uiState.allCircles, key = { it.id }) { c ->
                                val isSelected = c.id == circle?.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.selectCircle(c.id) },
                                    label = {
                                        Text(
                                            text = c.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LocaColors.PrimaryBlue,
                                        selectedLabelColor = Color.White,
                                        containerColor = LocaColors.GlassSurfaceCard,
                                        labelColor = LocaColors.TextSecondary
                                    )
                                )
                            }
                            item {
                                IconButton(
                                    onClick = { viewModel.setCreateCircleDialogOpen(true) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddCircle,
                                        contentDescription = "Add Circle",
                                        tint = LocaColors.PrimaryBlueHover
                                    )
                                }
                            }
                        }
                    }
                }

                // Main Circle State Card
                if (!hasSelectedCircle) {
                    if (uiState.allCircles.isEmpty()) {
                        // Empty State: No Circles at all
                        item {
                            GlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = GlassCardShape,
                                backgroundColor = LocaColors.GlassSurfaceCard
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = LocaColors.PrimaryBlue,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No Circles Found",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = LocaColors.TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Create a Circle to share live locations and manage invitations, or join an existing Circle with a code.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        GlassPrimaryButton(
                                            onClick = { viewModel.setCreateCircleDialogOpen(true) },
                                            leadingIcon = Icons.Rounded.Add,
                                            text = "Create Circle"
                                        )
                                        GlassButton(
                                            onClick = { viewModel.setInviteDialogOpen(true) },
                                            leadingIcon = Icons.Rounded.Key,
                                            text = "Join Circle"
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // State: Circles exist but none is currently selected
                        item {
                            GlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = GlassCardShape,
                                backgroundColor = LocaColors.GlassSurfaceCard
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp)
                                ) {
                                    Text(
                                        text = "Select a Circle",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = LocaColors.TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Choose a Circle to view members and invite codes:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocaColors.TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    uiState.allCircles.forEach { c ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(LocaColors.GlassSurfaceDark)
                                                .clickable { viewModel.selectCircle(c.id) }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(c.name, color = LocaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                            Text("${c.membersCount} members", color = LocaColors.TextSecondary, fontSize = 12.sp)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Valid Circle Selected: Overview Banner
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = GlassCardShape,
                            backgroundColor = LocaColors.GlassSurfaceCard
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = circle!!.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = LocaColors.TextPrimary
                                        )
                                        if (circle.isOwner) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = Color(0x333B82F6),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "OWNER",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = LocaColors.PrimaryBlueHover,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${uiState.members.size} members · ${uiState.members.count { it.online }} active",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocaColors.TextSecondary
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (circle.isOwner && uiState.joinRequests.isNotEmpty()) {
                                        Button(
                                            onClick = { viewModel.setJoinRequestsDialogOpen(true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x33F59E0B)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.NotificationsActive,
                                                contentDescription = null,
                                                tint = Color(0xFFF59E0B),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "${uiState.joinRequests.size} Pending",
                                                color = Color(0xFFF59E0B),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    GlassPrimaryButton(
                                        onClick = { viewModel.setInviteDialogOpen(true) },
                                        leadingIcon = Icons.Rounded.PersonAdd,
                                        text = "Invite"
                                    )
                                }
                            }
                        }
                    }

                    // Member Cards Header
                    item {
                        Text(
                            text = "MEMBERS IN THIS CIRCLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextTertiary
                        )
                    }

                    if (uiState.members.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.People,
                                    contentDescription = null,
                                    tint = LocaColors.TextSecondary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No members in this circle yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LocaColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Invite your family and close friends to share live locations.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocaColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassPrimaryButton(
                                    onClick = { viewModel.setInviteDialogOpen(true) },
                                    leadingIcon = Icons.Rounded.PersonAdd,
                                    text = "Invite First Member"
                                )
                            }
                        }
                    } else {
                        items(uiState.members, key = { it.id }) { member ->
                            val canRemove = !member.isCurrentUser && circle.isOwner
                            MemberRowCard(
                                member = member,
                                canRemove = canRemove,
                                onClick = { viewModel.setSelectedMemberForDetails(member) },
                                onRemove = { viewModel.setMemberToRemove(member) }
                            )
                        }
                    }

                    // Recent Circle Activity
                    item {
                        Text(
                            text = "RECENT CIRCLE ACTIVITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocaColors.TextTertiary
                        )
                    }

                    items(
                        items = uiState.members.take(3),
                        key = { "act_${it.id}" }
                    ) { member ->
                        ActivityRowCard(member = member)
                    }
                }
            }
        }

        // Member Detail Bottom Sheet
        uiState.selectedMemberForDetails?.let { member ->
            MemberDetailSheet(
                member = member,
                onDismiss = { viewModel.setSelectedMemberForDetails(null) },
                onViewOnMap = {
                    viewModel.setSelectedMemberForDetails(null)
                    onMemberClick(member)
                },
                onNavigate = { viewModel.setSelectedMemberForDetails(null) },
                onOpenHistory = { viewModel.setSelectedMemberForDetails(null) },
                onOpenDriving = { viewModel.setSelectedMemberForDetails(null) }
            )
        }

        // Remove Member Confirmation Dialog
        uiState.memberToRemove?.let { mem ->
            AlertDialog(
                onDismissRequest = { viewModel.setMemberToRemove(null) },
                title = { Text("Remove Member?", color = LocaColors.TextPrimary) },
                text = {
                    Text(
                        text = "Are you sure you want to remove ${mem.name} from \"${circle?.name}\"? They will lose access to circle location sharing and safety alerts.",
                        color = LocaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.removeMember(mem.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = LocaColors.EmergencyRed)
                    ) {
                        Text("Remove", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setMemberToRemove(null) }) {
                        Text("Cancel", color = LocaColors.TextPrimary)
                    }
                }
            )
        }

        // Invite & Join Code Dialog
        if (uiState.isInviteDialogOpen) {
            InviteDialog(
                circle = circle?.takeIf { it.id.isNotBlank() },
                activeJoinCode = uiState.activeJoinCode,
                pendingRequestsCount = uiState.joinRequests.size,
                isLoadingCode = uiState.isLoadingJoinCode,
                joinCodeError = uiState.joinCodeError,
                joinResult = uiState.joinSubmitResult,
                onRetryLoadCode = { viewModel.loadCircleJoinCode() },
                onCreateCircle = { viewModel.setCreateCircleDialogOpen(true) },
                onSubmitJoinCode = { viewModel.submitJoinCode(it) },
                onRegenerateCode = { viewModel.regenerateJoinCode() },
                onRevokeCode = { viewModel.revokeJoinCode() },
                onOpenRequests = {
                    viewModel.setInviteDialogOpen(false)
                    viewModel.setJoinRequestsDialogOpen(true)
                },
                onClearResult = { viewModel.clearJoinResult() },
                onDismiss = { viewModel.setInviteDialogOpen(false) }
            )
        }

        // Create Circle Dialog
        if (uiState.isCreateCircleDialogOpen) {
            CreateCircleDialog(
                onDismiss = { viewModel.setCreateCircleDialogOpen(false) },
                onCreate = { name -> viewModel.createCircle(name) }
            )
        }

        // Circle Join Requests Dialog (Owner / Admin)
        if (uiState.isJoinRequestsDialogOpen && hasSelectedCircle) {
            CircleJoinRequestsDialog(
                circleName = circle!!.name,
                requests = uiState.joinRequests,
                isLoading = uiState.isLoadingRequests,
                onApprove = { viewModel.approveJoinRequest(it) },
                onReject = { viewModel.rejectJoinRequest(it) },
                onDismiss = { viewModel.setJoinRequestsDialogOpen(false) }
            )
        }
    }
}

@Composable
private fun CreateCircleDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var circleName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        title = {
            Text("Create New Circle", color = LocaColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column {
                Text(
                    "Name your circle (e.g. Family, Road Trip, Team).",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = circleName,
                    onValueChange = { circleName = it },
                    placeholder = { Text("Circle Name", color = LocaColors.TextTertiary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocaColors.PrimaryBlue,
                        unfocusedBorderColor = LocaColors.GlassBorder,
                        focusedTextColor = LocaColors.TextPrimary,
                        unfocusedTextColor = LocaColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (circleName.isNotBlank()) {
                        onCreate(circleName.trim())
                    }
                },
                enabled = circleName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LocaColors.PrimaryBlue)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocaColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun MemberRowCard(
    member: Member,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = LocaColors.ObsidianSurface,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(getMemberAvatarColor(member)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = member.initials,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (member.online) LocaColors.SafetyGreen else Color(0xFF9CA3AF))
                        .border(2.dp, Color.White, CircleShape)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (member.isCurrentUser) "${member.name} (You)" else member.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocaColors.TextDark,
                        fontWeight = FontWeight.Bold
                    )
                    if (member.battery > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(if (member.battery <= 20) LocaColors.EmergencyRedBg else LocaColors.ObsidianElevated)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${member.battery}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (member.battery <= 20) LocaColors.EmergencyRed else LocaColors.TextDarkSecondary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = if (member.address.isNotBlank()) member.address else if (member.online) "Live location sharing" else member.lastUpdatedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocaColors.TextDarkSecondary,
                    maxLines = 1
                )
            }

            if (canRemove) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonRemove,
                        contentDescription = "Remove Member",
                        tint = LocaColors.EmergencyRed.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color(0xFFA1A1AA),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ActivityRowCard(member: Member) {
    val activityText = when (member.activity) {
        ActivityState.DRIVING -> "Driving at ${member.speedKmh} km/h"
        ActivityState.WALKING -> if (member.speedKmh > 0) "Walking at ${member.speedKmh} km/h" else "Walking"
        ActivityState.RUNNING -> "Running at ${member.speedKmh} km/h"
        ActivityState.CYCLING -> "Cycling at ${member.speedKmh} km/h"
        ActivityState.EMERGENCY -> "Emergency alert"
        ActivityState.STATIONARY -> "Stationary"
        ActivityState.UNKNOWN -> "Activity unknown"
    }

    val icon = when (member.activity) {
        ActivityState.DRIVING -> Icons.Rounded.DirectionsCar
        ActivityState.WALKING -> Icons.Rounded.DirectionsWalk
        ActivityState.RUNNING -> Icons.Rounded.DirectionsRun
        ActivityState.CYCLING -> Icons.Rounded.DirectionsBike
        ActivityState.EMERGENCY -> Icons.Rounded.Warning
        ActivityState.STATIONARY -> Icons.Rounded.Place
        ActivityState.UNKNOWN -> Icons.Rounded.HelpOutline
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LocaColors.ObsidianSurface,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(LocaColors.VioletSoftBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = LocaColors.Life360Purple,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${member.name}: $activityText",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = LocaColors.TextDark
                )
                Text(
                    text = member.lastUpdatedText,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocaColors.TextDarkSecondary
                )
            }
        }
    }
}
