package com.loca.app.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.loca.app.data.model.NotificationCategory
import com.loca.app.data.model.NotificationItem
import com.loca.app.data.model.NotificationPriority
import com.loca.app.feature.home.Life360FloatingIconButton
import java.util.Calendar

@Composable
fun NotificationsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDestination: (String) -> Unit,
    viewModel: NotificationsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hasUnread = uiState.unreadCount > 0

    // Date grouping helper: Today, Yesterday, Earlier
    val groupedNotifications = remember(uiState.filteredNotifications) {
        val now = Calendar.getInstance()
        val todayStart = now.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val yesterdayStart = todayStart - 86400000L

        val groups = linkedMapOf<String, MutableList<NotificationItem>>()
        for (item in uiState.filteredNotifications) {
            val key = when {
                item.createdAtMillis >= todayStart -> "Today"
                item.createdAtMillis >= yesterdayStart -> "Yesterday"
                else -> "Earlier"
            }
            groups.getOrPut(key) { mutableListOf() }.add(item)
        }
        groups
    }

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
                .padding(horizontal = 16.dp)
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
                            text = if (hasUnread) "${uiState.unreadCount} unread alerts" else "All caught up",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (hasUnread) LocaColors.Life360Purple else LocaColors.TextDarkSecondary
                            )
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    IconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = LocaColors.TextDarkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Category Tabs Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationCategory.values().forEach { category ->
                    val isSelected = uiState.selectedCategory == category
                    val unreadForCat = uiState.categoryUnreadCounts[category] ?: 0

                    Surface(
                        modifier = Modifier
                            .clip(PillShape)
                            .clickable { viewModel.selectCategory(category) },
                        color = if (isSelected) LocaColors.Life360Purple else Color.White,
                        shape = PillShape,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle),
                        shadowElevation = if (isSelected) 2.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) Color.White else LocaColors.TextDarkSecondary
                            )
                            if (unreadForCat > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White.copy(alpha = 0.25f) else LocaColors.Life360Purple),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$unreadForCat",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Notifications List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                if (uiState.filteredNotifications.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp),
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
                                text = if (uiState.selectedCategory == NotificationCategory.ALL) "All caught up!" else "No notifications in ${uiState.selectedCategory.label}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = LocaColors.TextDark
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Activity and safety alerts will be sorted here automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocaColors.TextDarkSecondary
                            )
                        }
                    }
                } else {
                    groupedNotifications.forEach { (dateGroup, itemsInGroup) ->
                        item(key = "header_$dateGroup") {
                            Text(
                                text = dateGroup,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = LocaColors.TextDarkSecondary,
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
                            )
                        }

                        items(itemsInGroup, key = { it.id }) { item ->
                            NotificationRow(
                                item = item,
                                onClick = {
                                    viewModel.markAsRead(item.id)
                                    onNavigateToDestination(item.targetDestination)
                                },
                                onMarkRead = {
                                    viewModel.markAsRead(item.id)
                                },
                                onDismiss = {
                                    viewModel.dismissNotification(item.id)
                                }
                            )
                        }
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
    onMarkRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val isEmergency = item.priority == NotificationPriority.CRITICAL || item.category == NotificationCategory.EMERGENCY
    val isImpact = item.priority == NotificationPriority.HIGH || item.category == NotificationCategory.IMPACT

    val iconStr = when (item.category) {
        NotificationCategory.EMERGENCY -> "🚨"
        NotificationCategory.IMPACT -> "⚠️"
        NotificationCategory.LOCATION_TRIP -> if (item.type.contains("trip", ignoreCase = true)) "🚗" else "📍"
        NotificationCategory.MEMBER_ACTIVITY -> "👤"
        NotificationCategory.SYSTEM -> "⚙️"
        NotificationCategory.ALL -> "🔔"
    }

    val cardBorder = when {
        isEmergency -> LocaColors.EmergencyRed
        isImpact -> LocaColors.WarningAmber
        item.unread -> LocaColors.Life360Purple
        else -> LocaColors.HairlineSubtle
    }

    val cardBg = when {
        isEmergency -> LocaColors.EmergencyRedBg
        isImpact -> LocaColors.WarningAmberBg
        else -> LocaColors.ObsidianSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = if (item.unread || isEmergency) 1.5.dp else 1.dp,
            color = cardBorder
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
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isEmergency -> Color(0x33EF4444)
                            isImpact -> LocaColors.WarningAmberBg
                            item.unread -> LocaColors.Life360PurpleLight
                            else -> LocaColors.ObsidianElevated
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(text = iconStr, fontSize = 22.sp)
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
                            fontWeight = if (item.unread || isEmergency) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isEmergency) LocaColors.EmergencyRed else LocaColors.TextDark,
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

                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = LocaColors.TextDarkSecondary,
                        fontSize = 13.sp
                    )
                )

                // Actor and Device metadata line if available
                if (!item.actorUserName.isNullOrBlank() || !item.deviceName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val metaDetails = listOfNotNull(
                        item.actorUserName?.let { "👤 $it" },
                        item.deviceName?.let { "📱 $it" }
                    ).joinToString(" · ")
                    Text(
                        text = metaDetails,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = LocaColors.Life360Purple,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            // Action Buttons: Mark Read & Dismiss
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.unread) {
                    IconButton(
                        onClick = onMarkRead,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Mark as read",
                            tint = LocaColors.Life360Purple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Ordinary notifications can be dismissed; unresolved active emergency notifications are preserved
                if (!(isEmergency && item.unread)) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = LocaColors.TextTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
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
