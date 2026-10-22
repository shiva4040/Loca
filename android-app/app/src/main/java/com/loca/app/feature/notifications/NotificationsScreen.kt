package com.loca.app.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.data.model.NotificationItem

@Composable
fun NotificationsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDestination: (String) -> Unit,
    viewModel: NotificationsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hasUnread = uiState.notifications.any { it.unread }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocaColors.BackgroundDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(
                        icon = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                }

                if (hasUnread) {
                    TextButton(onClick = { viewModel.markAllAsRead() }) {
                        Text(
                            text = "Mark all read",
                            color = LocaColors.PrimaryBlueHover,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                if (uiState.notifications.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(PillShape)
                                    .background(Color(0x223B82F6)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = null,
                                    tint = LocaColors.PrimaryBlue,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "All caught up!",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocaColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No notifications right now. Activity and safety alerts will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextSecondary
                            )
                        }
                    }
                } else {
                    items(uiState.notifications, key = { it.id }) { item ->
                        NotificationRow(
                            item = item,
                            onClick = {
                                viewModel.markAsRead(item.id)
                                onNavigateToDestination(item.targetDestination)
                            },
                            onMarkRead = {
                                viewModel.markAsRead(item.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: NotificationItem,
    onClick: () -> Unit,
    onMarkRead: () -> Unit
) {
    val iconStr = when (item.type) {
        "emergency" -> "🚨"
        "accident" -> "⚠️"
        "place" -> "📍"
        else -> "🚗"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocaShapes.medium)
            .background(if (item.unread) Color(0x263B82F6) else LocaColors.GlassSurfaceCard)
            .border(1.dp, if (item.unread) LocaColors.PrimaryBlue else LocaColors.GlassBorder, LocaShapes.medium)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = iconStr, fontSize = 22.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = LocaColors.TextPrimary
                )
                Text(
                    text = item.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocaColors.TextTertiary
                )
            }
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = LocaColors.TextSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (item.unread) {
            IconButton(
                onClick = onMarkRead,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Mark as read",
                    tint = LocaColors.PrimaryBlueHover,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

