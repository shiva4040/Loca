package com.loca.app.feature.home

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MapType
import com.loca.app.data.model.*

data class HomeUiState(
    val currentCircle: Circle? = null,
    val circles: List<Circle> = emptyList(),
    val members: List<Member> = emptyList(),
    val selectedMember: Member? = null,
    val places: List<Place> = emptyList(),
    val currentLocation: LocationData? = null,
    val realUserLocation: LatLng? = null,
    val emergencyStatus: EmergencyStatus = EmergencyStatus.RESOLVED,
    val activeEmergencyEvent: EmergencyEvent? = null,
    val countdownRemaining: Int = 10,
    val isCircleSelectorOpen: Boolean = false,
    val isMemberDetailOpen: Boolean = false,
    val isMemberListSheetOpen: Boolean = false,
    val isLayersMenuOpen: Boolean = false,
    val isSosConfirmOpen: Boolean = false,
    val isCreateCircleDialogOpen: Boolean = false,
    val editingCircle: Circle? = null,
    val deletingCircle: Circle? = null,
    val leavingCircle: Circle? = null,
    val selectedMapType: MapType = MapType.NORMAL,
    val selectedMapMode: LocaMapMode = LocaMapMode.NORMAL,
    val isStreetViewOpen: Boolean = false,
    val streetViewTargetLocation: LatLng? = null,
    val streetViewTargetTitle: String? = null,
    val isTrafficEnabled: Boolean = false,
    val toastMessage: String? = null,
    val unreadNotificationsCount: Int = 1,
    val isJoinCircleDialogOpen: Boolean = false,
    val isSubmittingJoinCode: Boolean = false,
    val joinCircleResult: JoinCircleResult? = null,
    val isCreateBubbleOpen: Boolean = false,
    val selectedBubble: Place? = null,
    val editingBubble: Place? = null,
    val deletingBubble: Place? = null,
    val followingMemberId: String? = null,
    val serverConnectionState: ServerConnectionState = ServerConnectionState.DISCONNECTED,
    val lastServerContactTimestamp: Long = 0L,
    val mySharingState: SharingState = SharingState.STOPPED,
    val lastGpsFixTimestamp: Long = 0L,
    val lastSuccessfulUploadTimestamp: Long = 0L
)

