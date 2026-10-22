package com.loca.app.feature.driving

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.*
import com.loca.app.data.repository.AuthRepository
import com.loca.app.data.repository.CircleRepository
import com.loca.app.data.repository.MemberRepository
import com.loca.app.data.repository.TripRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class DrivingUiState(
    val member: Member? = null,
    val currentUser: User? = null,
    val activeTrip: Trip? = null,
    val tripHistory: List<Trip> = emptyList(),
    val selectedTrip: Trip? = null,
    val isTripDetailOpen: Boolean = false,
    val weeklyReport: WeeklyDriveReport? = null,
    val weekOffset: Int = 0,
    val dateOffsetDays: Int = 0,
    val selectedDateIso: String = LocalDate.now().toString(),
    val selectedDateDisplay: String = "Today",
    val dayTrips: List<Trip> = emptyList(),
    val dayEvents: List<DrivingSafetyEventDetail> = emptyList(),
    val speedingCount: Int = 0,
    val rapidAccelCount: Int = 0,
    val hardBrakingCount: Int = 0,
    val speedThresholdKmh: Float = 90.0f,
    val speedAlertEnabled: Boolean = true,
    val rapidAccelAlertEnabled: Boolean = true,
    val hardBrakingAlertEnabled: Boolean = true,
    val selectedCategory: String? = null, // "SPEEDING", "DISTRACTED", "RAPID_ACCEL", "HARD_BRAKING"
    val isLoadingReport: Boolean = false,
    val isLoadingTrips: Boolean = false
)

class DrivingViewModel(
    private val tripRepository: TripRepository = LocaApplication.instance.tripRepository,
    private val authRepository: AuthRepository = LocaApplication.instance.authRepository,
    private val circleRepository: CircleRepository = LocaApplication.instance.circleRepository,
    private val memberRepository: MemberRepository = LocaApplication.instance.memberRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DrivingUiState())
    val uiState: StateFlow<DrivingUiState> = _uiState.asStateFlow()

    init {
        // Collect active trip
        viewModelScope.launch {
            tripRepository.activeTrip.collect { active ->
                _uiState.update { it.copy(activeTrip = active) }
            }
        }

        // Collect overall trips
        viewModelScope.launch {
            tripRepository.tripHistory.collect { history ->
                _uiState.update { it.copy(tripHistory = history) }
            }
        }

        // Collect current user & preferences
        viewModelScope.launch {
            authRepository.currentUser.collect { user ->
                if (user != null) {
                    _uiState.update {
                        it.copy(
                            currentUser = user,
                            speedThresholdKmh = user.speedThresholdKmh,
                            speedAlertEnabled = user.drivingAlertsEnabled,
                            member = it.member ?: Member(
                                id = user.id,
                                name = user.name,
                                initials = user.name.split(" ").mapNotNull { n -> n.firstOrNull()?.toString() }.take(2).joinToString("").uppercase().ifBlank { "ME" },
                                isCurrentUser = true,
                                locationState = LocationState.OFFLINE
                            )
                        )
                    }
                }
            }
        }

        // Collect active circle & members for live location header
        viewModelScope.launch {
            circleRepository.currentCircle.collect { circle ->
                if (circle.id.isNotBlank()) {
                    loadWeeklyReport(circle.id, _uiState.value.weekOffset)
                    loadDateData(_uiState.value.dateOffsetDays)
                    memberRepository.getMembersFlow(circle.id).collect { members ->
                        val currentUserId = authRepository.currentUser.value?.id
                        val focused = LocaApplication.instance.focusedMember
                        val targetMember = if (focused != null && members.any { it.id == focused.id }) {
                            members.find { it.id == focused.id }
                        } else {
                            members.find { it.isCurrentUser || it.id == currentUserId }
                        }
                        if (targetMember != null) {
                            _uiState.update { it.copy(member = targetMember) }
                            tripRepository.refreshTrips(circleId = circle.id, userId = targetMember.id)
                            loadWeeklyReport(circle.id, _uiState.value.weekOffset)
                            loadDateData(_uiState.value.dateOffsetDays)
                        }
                    }
                }
            }
        }

        // Initial load
        viewModelScope.launch {
            val targetUid = getTargetUserId()
            tripRepository.refreshTrips(circleId = circleRepository.currentCircle.value.id, userId = targetUid)
            loadWeeklyReport(circleRepository.currentCircle.value.id, 0)
            loadDateData(0)
        }
    }

    fun setDateOffset(offsetDays: Int) {
        val targetOffset = if (offsetDays > 0) 0 else offsetDays
        _uiState.update { it.copy(dateOffsetDays = targetOffset) }
        loadDateData(targetOffset)
    }

    fun setWeekOffset(offsetWeeks: Int) {
        val targetOffset = if (offsetWeeks < 0) 0 else offsetWeeks
        _uiState.update { it.copy(weekOffset = targetOffset) }
        val circleId = circleRepository.currentCircle.value.id
        loadWeeklyReport(circleId, targetOffset)
    }

    private fun getTargetUserId(): String {
        return LocaApplication.instance.focusedMember?.id
            ?: _uiState.value.member?.id
            ?: authRepository.currentUser.value?.id
            ?: ""
    }

    private fun loadWeeklyReport(circleId: String, offset: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReport = true) }
            val report = tripRepository.getWeeklyReport(circleId, offset, userId = getTargetUserId())
            _uiState.update {
                it.copy(
                    weeklyReport = report,
                    isLoadingReport = false
                )
            }
        }
    }

    private fun loadDateData(offsetDays: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTrips = true) }
            val today = LocalDate.now()
            val targetDate = today.plusDays(offsetDays.toLong())
            val dateIso = targetDate.toString()
            val display = when (offsetDays) {
                0 -> "Today"
                -1 -> "Yesterday"
                else -> targetDate.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
            }

            val circleId = circleRepository.currentCircle.value.id
            val targetUid = getTargetUserId()
            val trips = tripRepository.getTripsForDate(circleId, dateIso, userId = targetUid)
            val events = tripRepository.getDrivingEvents(
                circleId = circleId,
                from = "${dateIso}T00:00:00.000Z",
                to = "${dateIso}T23:59:59.999Z",
                userId = targetUid
            )

            val speeding = events.count { it.type == "SPEEDING" }
            val accel = events.count { it.type == "HARSH_ACCELERATION" }
            val braking = events.count { it.type == "HARSH_BRAKING" }

            _uiState.update {
                it.copy(
                    selectedDateIso = dateIso,
                    selectedDateDisplay = display,
                    dayTrips = trips,
                    dayEvents = events,
                    speedingCount = speeding,
                    rapidAccelCount = accel,
                    hardBrakingCount = braking,
                    isLoadingTrips = false
                )
            }
        }
    }

    fun selectEventCategory(type: String?) {
        _uiState.update { it.copy(selectedCategory = type) }
    }

    fun updateSpeedThreshold(threshold: Float) {
        _uiState.update { it.copy(speedThresholdKmh = threshold) }
        viewModelScope.launch {
            val user = _uiState.value.currentUser ?: return@launch
            authRepository.updateProfileFull(
                name = user.name,
                speedThresholdKmh = threshold
            )
        }
    }

    fun toggleSpeedAlert(enabled: Boolean) {
        _uiState.update { it.copy(speedAlertEnabled = enabled) }
        viewModelScope.launch {
            val user = _uiState.value.currentUser ?: return@launch
            authRepository.updateProfileFull(
                name = user.name,
                drivingAlertsEnabled = enabled
            )
        }
    }

    fun toggleRapidAccelAlert(enabled: Boolean) {
        _uiState.update { it.copy(rapidAccelAlertEnabled = enabled) }
    }

    fun toggleHardBrakingAlert(enabled: Boolean) {
        _uiState.update { it.copy(hardBrakingAlertEnabled = enabled) }
    }

    fun selectTrip(trip: Trip?) {
        _uiState.update { it.copy(selectedTrip = trip, isTripDetailOpen = trip != null) }
    }

    fun setTripDetailOpen(open: Boolean) {
        _uiState.update { it.copy(isTripDetailOpen = open, selectedTrip = if (!open) null else it.selectedTrip) }
    }
}
