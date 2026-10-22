package com.loca.app.feature.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.*
import com.loca.app.data.repository.CircleRepository
import com.loca.app.data.repository.MemberRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MembersUiState(
    val currentCircle: Circle? = null,
    val allCircles: List<Circle> = emptyList(),
    val members: List<Member> = emptyList(),
    val isInviteDialogOpen: Boolean = false,
    val isJoinRequestsDialogOpen: Boolean = false,
    val isCreateCircleDialogOpen: Boolean = false,
    val selectedMemberForDetails: Member? = null,
    val memberToRemove: Member? = null,
    val activeJoinCode: CircleJoinCode? = null,
    val joinRequests: List<CircleJoinRequest> = emptyList(),
    val isLoadingJoinCode: Boolean = false,
    val isLoadingRequests: Boolean = false,
    val isLoadingCircles: Boolean = false,
    val joinCodeError: String? = null,
    val joinSubmitResult: JoinCircleResult? = null
)

class MembersViewModel(
    private val circleRepository: CircleRepository = LocaApplication.instance.circleRepository,
    private val memberRepository: MemberRepository = LocaApplication.instance.memberRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MembersUiState())
    val uiState: StateFlow<MembersUiState> = _uiState.asStateFlow()

    private var membersJob: Job? = null

    init {
        // 1. Initial refresh of circles
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCircles = true) }
            try {
                circleRepository.refreshCircles()
            } finally {
                _uiState.update { it.copy(isLoadingCircles = false) }
            }
        }

        // 2. Observe circles list
        viewModelScope.launch {
            circleRepository.circles.collect { circles ->
                _uiState.update { it.copy(allCircles = circles) }
            }
        }

        // 3. Observe selected currentCircle without blocking
        viewModelScope.launch {
            circleRepository.currentCircle.collect { currentCircle ->
                _uiState.update { it.copy(currentCircle = currentCircle) }
                membersJob?.cancel()

                if (currentCircle.id.isNotBlank()) {
                    loadCircleJoinCode()
                    if (currentCircle.isOwner) {
                        loadJoinRequests()
                    }
                    membersJob = viewModelScope.launch {
                        memberRepository.getMembersFlow(currentCircle.id).collect { members ->
                            _uiState.update { it.copy(members = members) }
                        }
                    }
                } else {
                    _uiState.update { it.copy(members = emptyList(), activeJoinCode = null) }
                }
            }
        }
    }

    fun selectCircle(circleId: String) {
        if (circleId.isBlank()) return
        viewModelScope.launch {
            circleRepository.selectCircle(circleId)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCircles = true) }
            try {
                circleRepository.refreshCircles()
                loadCircleJoinCode()
            } finally {
                _uiState.update { it.copy(isLoadingCircles = false) }
            }
        }
    }

    fun setInviteDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isInviteDialogOpen = open, joinSubmitResult = null) }
        if (open) {
            loadCircleJoinCode()
        }
    }

    fun setCreateCircleDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateCircleDialogOpen = open) }
    }

    fun setJoinRequestsDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isJoinRequestsDialogOpen = open) }
        if (open) {
            loadJoinRequests()
        }
    }

    fun setSelectedMemberForDetails(member: Member?) {
        _uiState.update { it.copy(selectedMemberForDetails = member) }
    }

    fun setMemberToRemove(member: Member?) {
        _uiState.update { it.copy(memberToRemove = member) }
    }

    fun removeMember(memberId: String) {
        viewModelScope.launch {
            val circleId = _uiState.value.currentCircle?.id ?: return@launch
            if (circleId.isBlank()) return@launch
            memberRepository.removeMember(circleId, memberId)
            _uiState.update { it.copy(memberToRemove = null, selectedMemberForDetails = null) }
        }
    }

    fun loadCircleJoinCode() {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) {
            _uiState.update { it.copy(activeJoinCode = null, isLoadingJoinCode = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingJoinCode = true, joinCodeError = null) }
            try {
                val code = circleRepository.getActiveJoinCode(circleId)
                _uiState.update { it.copy(activeJoinCode = code, isLoadingJoinCode = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingJoinCode = false,
                        joinCodeError = e.message ?: "Failed to load invitation code"
                    )
                }
            }
        }
    }

    fun regenerateJoinCode(expiresInDays: Int? = null, maxUses: Int? = null) {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingJoinCode = true, joinCodeError = null) }
            try {
                val newCode = circleRepository.regenerateJoinCode(circleId, expiresInDays, maxUses)
                _uiState.update { it.copy(activeJoinCode = newCode, isLoadingJoinCode = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingJoinCode = false,
                        joinCodeError = e.message ?: "Failed to generate join code"
                    )
                }
            }
        }
    }

    fun revokeJoinCode() {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingJoinCode = true, joinCodeError = null) }
            try {
                val success = circleRepository.revokeJoinCode(circleId)
                if (success) {
                    val code = circleRepository.getActiveJoinCode(circleId)
                    _uiState.update { it.copy(activeJoinCode = code, isLoadingJoinCode = false) }
                } else {
                    _uiState.update {
                        it.copy(isLoadingJoinCode = false, joinCodeError = "Failed to revoke code")
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoadingJoinCode = false, joinCodeError = e.message ?: "Failed to revoke code")
                }
            }
        }
    }

    fun loadJoinRequests() {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRequests = true) }
            try {
                val requests = circleRepository.getJoinRequests(circleId)
                _uiState.update { it.copy(joinRequests = requests, isLoadingRequests = false) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingRequests = false) }
            }
        }
    }

    fun approveJoinRequest(requestId: String) {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) return
        viewModelScope.launch {
            circleRepository.approveJoinRequest(circleId, requestId)
            loadJoinRequests()
            circleRepository.refreshCircles()
        }
    }

    fun rejectJoinRequest(requestId: String) {
        val circleId = _uiState.value.currentCircle?.id ?: return
        if (circleId.isBlank()) return
        viewModelScope.launch {
            circleRepository.rejectJoinRequest(circleId, requestId)
            loadJoinRequests()
        }
    }

    fun submitJoinCode(code: String) {
        if (code.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(joinSubmitResult = null) }
            val res = circleRepository.submitJoinCode(code)
            _uiState.update { it.copy(joinSubmitResult = res) }
            if (res is JoinCircleResult.Joined) {
                circleRepository.refreshCircles()
            }
        }
    }

    fun clearJoinResult() {
        _uiState.update { it.copy(joinSubmitResult = null) }
    }

    fun createCircle(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreateCircleDialogOpen = false) }
            try {
                circleRepository.createCircle(name)
                circleRepository.refreshCircles()
            } catch (_: Exception) {}
        }
    }
}
