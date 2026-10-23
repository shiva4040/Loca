package com.loca.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.NotificationCategory
import com.loca.app.data.model.NotificationItem
import com.loca.app.data.repository.NotificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val notifications: List<NotificationItem> = emptyList(),
    val selectedCategory: NotificationCategory = NotificationCategory.ALL,
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val filteredNotifications: List<NotificationItem>
        get() = if (selectedCategory == NotificationCategory.ALL) {
            notifications
        } else {
            notifications.filter { it.category == selectedCategory }
        }

    val unreadCount: Int
        get() = notifications.count { it.unread }

    val categoryUnreadCounts: Map<NotificationCategory, Int>
        get() = NotificationCategory.values().associateWith { cat ->
            if (cat == NotificationCategory.ALL) {
                notifications.count { it.unread }
            } else {
                notifications.count { it.unread && it.category == cat }
            }
        }
}

class NotificationsViewModel(
    private val notificationRepository: NotificationRepository = LocaApplication.instance.notificationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            notificationRepository.notifications.collect { notifs ->
                _uiState.update { it.copy(notifications = notifs, isLoading = false) }
            }
        }
        refresh()
    }

    fun selectCategory(category: NotificationCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun refresh() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                notificationRepository.refreshNotifications()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message, isLoading = false) }
            }
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            notificationRepository.markAllAsRead()
        }
    }

    fun markAsRead(id: String) {
        viewModelScope.launch {
            notificationRepository.markAsRead(id)
        }
    }

    fun dismissNotification(id: String) {
        viewModelScope.launch {
            notificationRepository.dismissNotification(id)
        }
    }
}
