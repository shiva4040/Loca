package com.loca.app.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MapType
import com.loca.app.LocaApplication
import com.loca.app.data.model.*
import com.loca.app.data.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class HomeViewModel(
    val savedStateHandle: SavedStateHandle? = null,
    private val authRepository: AuthRepository = LocaApplication.instance.authRepository,
    private val locationRepository: LocationRepository = LocaApplication.instance.locationRepository,
    private val memberRepository: MemberRepository = LocaApplication.instance.memberRepository,
    private val circleRepository: CircleRepository = LocaApplication.instance.circleRepository,
    private val emergencyRepository: EmergencyRepository = LocaApplication.instance.emergencyRepository,
    private val placeRepository: PlaceRepository = LocaApplication.instance.placeRepository,
    private val notificationRepository: NotificationRepository = LocaApplication.instance.notificationRepository
) : ViewModel() {

    companion object {
        private const val KEY_MAP_TYPE = "loca_selected_map_type"
        private var memoryMapType: MapType = MapType.NORMAL
    }

    private val initialMapType: MapType = run {
        val fromSaved = savedStateHandle?.get<String>(KEY_MAP_TYPE)?.let { name ->
            runCatching { MapType.valueOf(name) }.getOrNull()
        }
        val fromPrefs = runCatching {
            LocaApplication.instance.locaPreferences.selectedMapType
        }.getOrNull()
        fromSaved ?: fromPrefs ?: memoryMapType
    }

    private val _uiState = MutableStateFlow(
        HomeUiState(
            selectedMapType = initialMapType,
            selectedMapMode = LocaMapMode.fromMapType(initialMapType),
            isTrafficEnabled = LocaApplication.instance.locaPreferences.isTrafficEnabled
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Collect Circles
        viewModelScope.launch {
            circleRepository.circles.collect { circles ->
                _uiState.update { it.copy(circles = circles) }
            }
        }

        // Collect Current Circle & Members reactively without blocking
        viewModelScope.launch {
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            circleRepository.currentCircle.flatMapLatest { currentCircle ->
                _uiState.update { it.copy(currentCircle = currentCircle) }
                if (currentCircle.id.isNotBlank()) {
                    LocaApplication.instance.networkService.subscribeToCircle(currentCircle.id)
                }
                memberRepository.getMembersFlow(currentCircle.id)
            }.collect { members ->
                _uiState.update { state ->
                    val currentSel = state.selectedMember
                    val updatedSel = if (currentSel != null) {
                        members.find { it.id == currentSel.id } ?: currentSel
                    } else null
                    state.copy(members = members, selectedMember = updatedSel)
                }
            }
        }

        // Collect Current Location
        viewModelScope.launch {
            locationRepository.currentLocation.collect { loc ->
                _uiState.update { it.copy(currentLocation = loc) }
            }
        }


        // Collect Places
        viewModelScope.launch {
            placeRepository.places.collect { places ->
                _uiState.update { it.copy(places = places) }
            }
        }

        // Collect Emergency Status & Countdown
        viewModelScope.launch {
            emergencyRepository.emergencyStatus.collect { status ->
                _uiState.update { it.copy(emergencyStatus = status) }
            }
        }

        viewModelScope.launch {
            emergencyRepository.activeEmergencyEvent.collect { event ->
                _uiState.update { it.copy(activeEmergencyEvent = event) }
            }
        }

        viewModelScope.launch {
            emergencyRepository.countdownRemaining.collect { count ->
                _uiState.update { it.copy(countdownRemaining = count) }
            }
        }

        // Collect Notifications unread count
        viewModelScope.launch {
            notificationRepository.notifications.collect { notifs ->
                _uiState.update { it.copy(unreadNotificationsCount = notifs.count { n -> n.unread }) }
            }
        }

        // Collect Server Connection State
        viewModelScope.launch {
            LocaApplication.instance.networkService.serverConnectionState.collect { connState ->
                _uiState.update {
                    it.copy(
                        serverConnectionState = connState,
                        lastServerContactTimestamp = LocaApplication.instance.networkService.lastServerContactTimestamp
                    )
                }
            }
        }

        // Collect My Sharing State & Telemetry Timestamps
        viewModelScope.launch {
            com.loca.app.core.location.LocaLocationService.sharingState.collect { sState ->
                _uiState.update { it.copy(mySharingState = sState) }
            }
        }

        viewModelScope.launch {
            com.loca.app.core.location.LocaLocationService.lastGpsFixTimestamp.collect { gpsTs ->
                _uiState.update { it.copy(lastGpsFixTimestamp = gpsTs) }
            }
        }

        viewModelScope.launch {
            com.loca.app.core.location.LocaLocationService.lastSuccessfulUploadTimestamp.collect { uploadTs ->
                _uiState.update { it.copy(lastSuccessfulUploadTimestamp = uploadTs) }
            }
        }


        // Periodic REST reconciliation (fallback every 45s while HomeViewModel is active)
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(45000L)
                val cId = _uiState.value.currentCircle?.id ?: ""
                if (cId.isNotBlank() && authRepository.isAuthenticated.value) {
                    memberRepository.fetchCircleMembers(cId)
                }
            }
        }
    }

    fun selectCircle(circleId: String) {
        viewModelScope.launch {
            circleRepository.selectCircle(circleId)
            _uiState.update { it.copy(isCircleSelectorOpen = false, selectedMember = null) }
        }
    }

    private val gpsFilter = com.loca.app.core.location.GpsFilter()
    private val activityClassifier = com.loca.app.core.location.MemberActivityClassifier()

    /**
     * Receives raw GPS location from physical hardware and streams it to repositories and backend WebSocket
     */
    fun onRealLocationUpdated(location: android.location.Location, batteryPercent: Int = 100) {
        val rawSpeedMps = if (location.hasSpeed()) location.speed else 0f
        val bearing = if (location.hasBearing()) location.bearing else null
        val filtered = gpsFilter.filter(
            rawLat = location.latitude,
            rawLng = location.longitude,
            accuracy = location.accuracy,
            rawSpeedMps = rawSpeedMps,
            bearing = bearing,
            timestampMs = location.time
        ) ?: return

        val lat = filtered.latitude
        val lng = filtered.longitude
        val accuracy = filtered.accuracy
        val speedKmh = filtered.speedKmh.toInt()
        val altitude = if (location.hasAltitude()) location.altitude else null

        val (activity, _) = activityClassifier.classify(
            speedKmh = filtered.speedKmh,
            accuracyMeters = filtered.accuracy,
            timestampMs = filtered.timestampMs,
            latitude = lat,
            longitude = lng
        )

        val motion = when (activity) {
            ActivityState.WALKING -> MotionState.WALKING
            ActivityState.RUNNING -> MotionState.RUNNING
            ActivityState.CYCLING -> MotionState.CYCLING
            ActivityState.DRIVING -> MotionState.DRIVING
            ActivityState.STATIONARY -> MotionState.STATIONARY
            ActivityState.UNKNOWN -> MotionState.UNKNOWN
            ActivityState.EMERGENCY -> MotionState.STATIONARY
        }

        val latLng = LatLng(lat, lng)
        _uiState.update { it.copy(realUserLocation = latLng) }

        // Update real location repository
        locationRepository.updateLocation(
            latitude = lat,
            longitude = lng,
            accuracy = accuracy,
            speed = filtered.speedKmh / 3.6f,
            bearing = filtered.bearing,
            altitude = altitude,
            battery = batteryPercent,
            motionState = motion,
            address = "Current GPS Location"
        )

        val myUserId = authRepository.currentUser.value?.id ?: LocaApplication.instance.networkService.currentUserId
        val curCircleId = _uiState.value.currentCircle?.id ?: ""

        // Update current user's member record with real telemetry
        if (myUserId.isNotBlank()) {
            memberRepository.updateMemberLocation(
                memberId = myUserId,
                latitude = lat,
                longitude = lng,
                accuracy = accuracy,
                speedKmh = speedKmh,
                bearing = filtered.bearing,
                battery = batteryPercent,
                activity = activity,
                timestamp = filtered.timestampMs,
                address = "Current GPS Location"
            )
        }

        // Broadcast real GPS to backend API and WebSocket circle subscribers
        if (curCircleId.isNotBlank()) {
            LocaApplication.instance.networkService.sendRealLocationUpdate(
                latitude = lat,
                longitude = lng,
                accuracy = accuracy,
                speedKmh = speedKmh,
                bearing = filtered.bearing,
                battery = batteryPercent,
                activity = motion.name,
                circleId = curCircleId
            )
        }
    }

    fun setFollowingMember(memberId: String?) {
        _uiState.update { it.copy(followingMemberId = memberId) }
    }

    fun setMemberListSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isMemberListSheetOpen = open) }
    }


    fun setCircleSelectorOpen(open: Boolean) {
        _uiState.update { it.copy(isCircleSelectorOpen = open) }
    }

    fun setCreateCircleDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateCircleDialogOpen = open) }
    }

    fun setEditingCircle(circle: Circle?) {
        _uiState.update { it.copy(editingCircle = circle) }
    }

    fun setDeletingCircle(circle: Circle?) {
        _uiState.update { it.copy(deletingCircle = circle) }
    }

    fun setLeavingCircle(circle: Circle?) {
        _uiState.update { it.copy(leavingCircle = circle) }
    }

    fun createCircle(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                val created = circleRepository.createCircle(name)
                circleRepository.selectCircle(created.id)
                _uiState.update { it.copy(isCreateCircleDialogOpen = false) }
                showToast("✓ Circle '${created.name}' created!")
            } catch (e: Exception) {
                _uiState.update { it.copy(isCreateCircleDialogOpen = false) }
                showToast("Could not create circle: ${e.message ?: "Please try again"}")
            }
        }
    }

    fun updateCircle(circleId: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                circleRepository.updateCircle(circleId, name)
                _uiState.update { it.copy(editingCircle = null) }
                showToast("✓ Circle updated")
            } catch (e: Exception) {
                _uiState.update { it.copy(editingCircle = null) }
                showToast("Could not update circle: ${e.message ?: "Please try again"}")
            }
        }
    }

    fun deleteCircle(circleId: String) {
        viewModelScope.launch {
            try {
                circleRepository.deleteCircle(circleId)
                _uiState.update { it.copy(deletingCircle = null) }
                showToast("✓ Circle deleted")
            } catch (e: Exception) {
                _uiState.update { it.copy(deletingCircle = null) }
                showToast("Could not delete circle")
            }
        }
    }

    fun leaveCircle(circleId: String) {
        viewModelScope.launch {
            circleRepository.leaveCircle(circleId)
            _uiState.update { it.copy(leavingCircle = null) }
            showToast("✓ Left circle")
        }
    }

    fun selectMember(member: Member?) {
        _uiState.update { it.copy(selectedMember = member, isMemberDetailOpen = member != null) }
    }

    private var refreshJob: kotlinx.coroutines.Job? = null

    fun refreshCircleMembers() {
        val circleId = _uiState.value.currentCircle?.id ?: ""
        if (circleId.isNotBlank()) {
            if (refreshJob?.isActive == true) return
            refreshJob = viewModelScope.launch {
                showToast("Requesting fresh location...")
                memberRepository.fetchCircleMembers(circleId)
                showToast("✓ Location data refreshed")
            }
        }
    }

    fun setMemberDetailOpen(open: Boolean) {
        _uiState.update { it.copy(isMemberDetailOpen = open, selectedMember = if (!open) null else it.selectedMember) }
    }

    fun setLayersMenuOpen(open: Boolean) {
        _uiState.update { it.copy(isLayersMenuOpen = open) }
    }

    fun setMapMode(mode: LocaMapMode) {
        if (mode == LocaMapMode.STREET_VIEW) {
            val currentState = _uiState.value
            val targetMember = currentState.selectedMember
            val (targetLoc, title) = when {
                targetMember != null && targetMember.hasValidLocation -> {
                    LatLng(targetMember.latitude!!, targetMember.longitude!!) to targetMember.name
                }
                currentState.realUserLocation != null -> {
                    currentState.realUserLocation to "My Location"
                }
                currentState.members.any { it.hasValidLocation } -> {
                    val m = currentState.members.first { it.hasValidLocation }
                    LatLng(m.latitude!!, m.longitude!!) to m.name
                }
                else -> null to null
            }
            _uiState.update {
                it.copy(
                    selectedMapMode = LocaMapMode.STREET_VIEW,
                    isStreetViewOpen = true,
                    streetViewTargetLocation = targetLoc,
                    streetViewTargetTitle = title,
                    isLayersMenuOpen = false
                )
            }
        } else {
            val mapType = mode.asMapType ?: MapType.NORMAL
            memoryMapType = mapType
            savedStateHandle?.set(KEY_MAP_TYPE, mapType.name)
            LocaApplication.instance.locaPreferences.selectedMapType = mapType
            _uiState.update {
                it.copy(
                    selectedMapType = mapType,
                    selectedMapMode = mode,
                    isStreetViewOpen = false,
                    isLayersMenuOpen = false
                )
            }
        }
    }

    fun openStreetViewForMember(member: Member) {
        if (member.hasValidLocation) {
            val target = LatLng(member.latitude!!, member.longitude!!)
            _uiState.update {
                it.copy(
                    selectedMember = member,
                    selectedMapMode = LocaMapMode.STREET_VIEW,
                    isStreetViewOpen = true,
                    streetViewTargetLocation = target,
                    streetViewTargetTitle = member.name,
                    isMemberDetailOpen = false,
                    isLayersMenuOpen = false
                )
            }
        } else {
            showToast("Street View requires a valid GPS fix for ${member.name}")
        }
    }

    fun openStreetView(location: LatLng, title: String? = null) {
        _uiState.update {
            it.copy(
                selectedMapMode = LocaMapMode.STREET_VIEW,
                isStreetViewOpen = true,
                streetViewTargetLocation = location,
                streetViewTargetTitle = title,
                isLayersMenuOpen = false
            )
        }
    }

    fun closeStreetView() {
        val baseMode = LocaMapMode.fromMapType(_uiState.value.selectedMapType)
        _uiState.update {
            it.copy(
                isStreetViewOpen = false,
                streetViewTargetLocation = null,
                streetViewTargetTitle = null,
                selectedMapMode = baseMode
            )
        }
    }

    fun updateRealLocation(latLng: LatLng) {
        _uiState.update { it.copy(realUserLocation = latLng) }
    }

    fun toggleTraffic() {
        val newTraffic = !_uiState.value.isTrafficEnabled
        LocaApplication.instance.locaPreferences.isTrafficEnabled = newTraffic
        _uiState.update { it.copy(isTrafficEnabled = newTraffic) }
    }

    fun setSosConfirmOpen(open: Boolean) {
        _uiState.update { it.copy(isSosConfirmOpen = open) }
    }

    fun triggerSOS() {
        viewModelScope.launch {
            emergencyRepository.triggerSOS("Shiva")
            _uiState.update { it.copy(isSosConfirmOpen = false) }
            showToast("🚨 Emergency SOS broadcasted to your Circle!")
        }
    }

    fun simulateAccident() {
        viewModelScope.launch {
            emergencyRepository.simulateAccident()
        }
    }

    fun markSafe() {
        viewModelScope.launch {
            emergencyRepository.markSafe()
            showToast("✓ You're safe. Emergency alert cancelled.")
        }
    }

    fun resolveEmergency() {
        viewModelScope.launch {
            emergencyRepository.resolveEmergency()
            showToast("✓ Emergency marked as resolved.")
        }
    }

    fun checkIn() {
        viewModelScope.launch {
            val curCircleId = _uiState.value.currentCircle?.id ?: run {
                showToast("Please select a Circle before checking in.")
                return@launch
            }
            locationRepository.checkIn()
            val curLoc = _uiState.value.realUserLocation
            if (curLoc != null) {
                LocaApplication.instance.networkService.sendCheckIn(
                    circleId = curCircleId,
                    latitude = curLoc.latitude,
                    longitude = curLoc.longitude,
                    address = "Checked in from GPS Location"
                )
            }
            showToast("✓ Checked in! Your Circle has been notified.")
        }
    }


    fun setJoinCircleDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isJoinCircleDialogOpen = open, joinCircleResult = null) }
    }

    fun submitJoinCode(code: String) {
        if (code.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingJoinCode = true, joinCircleResult = null) }
            val res = circleRepository.submitJoinCode(code)
            _uiState.update { it.copy(isSubmittingJoinCode = false, joinCircleResult = res) }
        }
    }

    fun setCreateBubbleOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateBubbleOpen = open) }
    }

    fun selectBubble(place: Place?) {
        _uiState.update { it.copy(selectedBubble = place) }
    }

    fun setEditingBubble(place: Place?) {
        _uiState.update { it.copy(editingBubble = place, selectedBubble = null) }
    }

    fun setDeletingBubble(place: Place?) {
        _uiState.update { it.copy(deletingBubble = place, selectedBubble = null) }
    }

    fun createBubble(name: String, lat: Double, lng: Double, radius: Double) {
        viewModelScope.launch {
            try {
                val circleId = _uiState.value.currentCircle?.id
                if (circleId.isNullOrBlank()) {
                    showToast("Please select a Circle before creating a bubble.")
                    return@launch
                }
                placeRepository.createBubble(name, lat, lng, radius)
                _uiState.update { it.copy(isCreateBubbleOpen = false) }
                showToast("✓ Bubble '$name' created on map!")
            } catch (e: Exception) {
                showToast("Failed to create bubble: ${e.message}")
            }
        }
    }

    fun updateBubble(placeId: String, name: String, radius: Double, enabled: Boolean) {
        viewModelScope.launch {
            try {
                placeRepository.updatePlace(placeId, name, "Map Bubble Zone", radius, enabled)
                _uiState.update { it.copy(editingBubble = null) }
                showToast("✓ Bubble updated")
            } catch (e: Exception) {
                showToast("Failed to update bubble: ${e.message}")
            }
        }
    }

    fun deleteBubble(placeId: String) {
        viewModelScope.launch {
            try {
                placeRepository.deletePlace(placeId)
                _uiState.update { it.copy(deletingBubble = null) }
                showToast("✓ Bubble deleted")
            } catch (e: Exception) {
                showToast("Failed to delete bubble: ${e.message}")
            }
        }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}

