package com.loca.app.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.loca.app.core.design.*
import com.loca.app.data.model.NotificationItem
import com.loca.app.feature.home.Life360FloatingIconButton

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
            .background(Color(0xFFF8FAFC))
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
                    Life360FloatingIconButton(
                        icon = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = LocaColors.TextDark,
                                fontSize = 20.sp
                            )
                        )
                        Text(
                            text = "Safety alerts, places & driving events",
                            style = MaterialTheme.typography.bodySmall.copy(color = LocaColors.TextDarkSecondary)
                        )
                    }
                }

                if (hasUnread) {
                    TextButton(onClick = { viewModel.markAllAsRead() }) {
                        Text(
                            text = "Mark all read",
                            color = LocaColors.Life360Purple,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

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
                                    .clip(CircleShape)
                                    .background(LocaColors.Life360PurpleLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = null,
                                    tint = LocaColors.Life360Purple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "All caught up!",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No notifications right now. Activity and safety alerts will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextDarkSecondary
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = if (item.unread) 1.5.dp else 1.dp,
            color = if (item.unread) LocaColors.Life360Purple else Color(0xFFE5E7EB)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (item.unread) LocaColors.Life360PurpleLight else Color(0xFFF3F4F6)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = iconStr, fontSize = 20.sp)
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = LocaColors.TextDark,
                            fontSize = 15.sp
                        ),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatNotificationTime(item.time),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = LocaColors.TextTertiary,
                            fontSize = 11.sp
                        )
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = LocaColors.TextDarkSecondary,
                        fontSize = 13.sp
                    )
                )
            }

            if (item.unread) {
                IconButton(
                    onClick = onMarkRead,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Mark as read",
                        tint = LocaColors.Life360Purple,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun formatNotificationTime(rawTime: String): String {
    return try {
        val parser = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.getDefault())
        parser.timeZone = java.util.TimeZone.getTimeZone("UTC")
        val date = parser.parse(rawTime.take(19)) ?: return rawTime.take(16).replace("T", " ")
        val now = java.util.Date().time
        val diff = (now - date.time) / 1000
        when {
            diff < 60 -> "Just now"
            diff < 3600 -> "${diff / 60}m ago"
            diff < 86400 -> "${diff / 3600}h ago"
            else -> java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(date)
        }
    } catch (_: Exception) {
        rawTime.take(16).replace("T", " ")
    }
}
