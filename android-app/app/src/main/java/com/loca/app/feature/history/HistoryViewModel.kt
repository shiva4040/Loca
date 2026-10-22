package com.loca.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.TimelineEvent
import com.loca.app.data.model.Trip
import com.loca.app.data.repository.CircleRepository
import com.loca.app.data.repository.TimelineRepository
import com.loca.app.data.repository.TripRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryTab {
    TIMELINE,
    TRIPS
}

data class HistoryUiState(
    val selectedTab: HistoryTab = HistoryTab.TIMELINE,
    val timelineEvents: List<TimelineEvent> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val selectedTrip: Trip? = null,
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f, // 0.0f to 1.0f
    val playbackSpeed: Int = 1, // 1, 2, 5
    val focusedMember: com.loca.app.data.model.Member? = null,
    val isLoading: Boolean = false
)

class HistoryViewModel(
    private val tripRepository: TripRepository = LocaApplication.instance.tripRepository,
    private val timelineRepository: TimelineRepository = LocaApplication.instance.timelineRepository,
    private val circleRepository: CircleRepository = LocaApplication.instance.circleRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState(focusedMember = LocaApplication.instance.focusedMember))
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private var playbackJob: Job? = null

    init {
        viewModelScope.launch {
            tripRepository.tripHistory.collect { list ->
                _uiState.update {
                    it.copy(
                        trips = list,
                        selectedTrip = it.selectedTrip ?: list.firstOrNull(),
                        isLoading = false
                    )
                }
            }
        }
        viewModelScope.launch {
            timelineRepository.timelineEvents.collect { events ->
                _uiState.update {
                    it.copy(
                        timelineEvents = events,
                        isLoading = false
                    )
                }
            }
        }
        refreshHistory()
    }

    fun selectTab(tab: HistoryTab) {
        if (tab != HistoryTab.TRIPS) {
            pause()
        }
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun refreshHistory() {
        val member = LocaApplication.instance.focusedMember
        _uiState.update { it.copy(focusedMember = member, isLoading = true) }
        viewModelScope.launch {
            val circleId = circleRepository.currentCircle.value.id
            if (circleId.isNotBlank()) {
                timelineRepository.refreshTimeline(circleId = circleId, userId = member?.id)
            }
            tripRepository.refreshTrips(userId = member?.id ?: "")
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun selectTrip(trip: Trip) {
        pause()
        _uiState.update { it.copy(selectedTrip = trip, playbackProgress = 0f) }
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying) {
                val step = 0.02f * _uiState.value.playbackSpeed
                var newProgress = _uiState.value.playbackProgress + step
                if (newProgress > 1.0f) {
                    newProgress = 0f
                }
                _uiState.update { it.copy(playbackProgress = newProgress) }
                delay(300)
            }
        }
    }

    fun pause() {
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun setProgress(progress: Float) {
        _uiState.update { it.copy(playbackProgress = progress.coerceIn(0f, 1f)) }
    }

    fun setSpeed(speed: Int) {
        _uiState.update { it.copy(playbackSpeed = speed) }
    }
}

