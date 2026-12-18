package com.loca.app.data.repository

import android.content.Context
import android.util.Log
import com.loca.app.LocaApplication
import com.loca.app.core.preferences.LocaPreferences
import com.loca.app.core.security.SecureTokenStorage
import com.loca.app.data.model.*
import com.loca.app.data.network.LocaNetworkService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.os.SystemClock
import com.loca.app.core.preferences.LocaPreferences.ActiveCountdownState
import com.loca.app.data.local.OfflineQueueDbHelper
import com.loca.app.core.detection.peakAcceleration
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "RealRepositories"

class RealAuthRepository(
    private val context: Context,
    private val networkService: LocaNetworkService,
    private val secureStorage: SecureTokenStorage,
    private val locaPreferences: LocaPreferences,
    private val coroutineScope: CoroutineScope
) : AuthRepository {

    private val _currentUser = MutableStateFlow<User?>(null)
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(false)
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    init {
        // Restore session from Keystore-backed secure storage
        val savedToken = secureStorage.getAccessToken()
        val savedUserId = secureStorage.getUserId()
        val savedName = secureStorage.getUserName()
        val savedEmail = secureStorage.getUserEmail()
        val savedPhone = secureStorage.getUserPhone()
        val savedMemberId = secureStorage.getMemberId() ?: ""

        if (!savedToken.isNullOrBlank() && !savedUserId.isNullOrBlank() && !savedEmail.isNullOrBlank()) {
            val user = User(
                id = savedUserId,
                name = savedName ?: "User",
                email = savedEmail,
                phone = savedPhone,
                memberId = savedMemberId
            )
            _currentUser.value = user
            _isAuthenticated.value = true
            networkService.setAuth(user.id, savedToken)

            coroutineScope.launch {
                refreshMe()
            }
        }
    }

    suspend fun refreshMe() {
        try {
            val res = networkService.apiGet("/users/me")
            val userObj = res.optJSONObject("user") ?: return
            val memberId = userObj.optString("memberId", "")
            val user = User(
                id = userObj.getString("id"),
                name = userObj.getString("name"),
                email = userObj.getString("email"),
                phone = userObj.optString("phone", "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                avatarUrl = userObj.optString("avatarUrl", "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                memberId = memberId,
                emergencyContactName = userObj.optString("emergencyContactName", "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                emergencyContactPhone = userObj.optString("emergencyContactPhone", "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                speedUnit = userObj.optString("speedUnit", "kmh"),
                locationSharingEnabled = userObj.optBoolean("locationSharingEnabled", true),
                drivingAlertsEnabled = userObj.optBoolean("drivingAlertsEnabled", true),
                speedThresholdKmh = userObj.optDouble("speedThresholdKmh", 90.0).toFloat()
            )
            secureStorage.saveUser(
                userId = user.id,
                email = user.email,
                name = user.name,
                phone = user.phone,
                memberId = memberId
            )
            _currentUser.value = user
        } catch (_: Exception) {}
    }

    override suspend fun login(email: String, password: String): Result<User> {
        return try {
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }
            val res = networkService.apiPost("/auth/login", payload)
            Result.success(completeAuthSession(res))
        } catch (e: Exception) {
            Log.e(TAG, "Login failed: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun loginWithGoogle(idToken: String): Result<User> {
        return try {
            val payload = JSONObject().apply {
                put("idToken", idToken)
            }
            val res = networkService.apiPost("/auth/google", payload)
            Result.success(completeAuthSession(res))
        } catch (e: Exception) {
            Log.e(TAG, "Google login failed: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun requestPasswordReset(email: String): Result<String> {
        return try {
            val payload = JSONObject().apply {
                put("email", email.trim())
            }
            val res = networkService.apiPost("/auth/forgot-password", payload)
            val code = res.optString("verificationCode", "")
            Result.success(code)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resetPassword(email: String, otp: String, newPassword: String): Result<Unit> {
        return try {
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("otp", otp.trim())
                put("newPassword", newPassword)
            }
            networkService.apiPost("/auth/reset-password", payload)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun completeAuthSession(res: JSONObject): User {
        val userObj = res.getJSONObject("user")
        val accessToken = res.getString("accessToken")
        val refreshToken = res.optString("refreshToken", "")
        val memberId = userObj.optString("memberId", "")

        val user = User(
            id = userObj.getString("id"),
            name = userObj.getString("name"),
            email = userObj.getString("email"),
            phone = userObj.optString("phone", "").ifBlank { null },
            avatarUrl = userObj.optString("avatarUrl", "").ifBlank { null },
            memberId = memberId
        )

        secureStorage.saveTokens(accessToken, refreshToken)
        secureStorage.saveUser(
            userId = user.id,
            email = user.email,
            name = user.name,
            phone = user.phone,
            memberId = user.memberId
        )

        _currentUser.value = user
        _isAuthenticated.value = true
        networkService.setAuth(user.id, accessToken)
        return user
    }

    override suspend fun signup(name: String, email: String, password: String): Result<User> {
        return try {
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("email", email.trim())
                put("password", password)
            }
            val res = networkService.apiPost("/auth/register", payload)
            val userObj = res.getJSONObject("user")
            val accessToken = res.getString("accessToken")
            val refreshToken = res.optString("refreshToken", "")
            val memberId = userObj.optString("memberId", "")

            val user = User(
                id = userObj.getString("id"),
                name = userObj.getString("name"),
                email = userObj.getString("email"),
                phone = userObj.optString("phone", "").ifBlank { null },
                avatarUrl = userObj.optString("avatarUrl", "").ifBlank { null },
                memberId = memberId
            )

            secureStorage.saveTokens(accessToken, refreshToken)
            secureStorage.saveUser(
                userId = user.id,
                email = user.email,
                name = user.name,
                phone = user.phone,
                memberId = user.memberId
            )

            _currentUser.value = user
            _isAuthenticated.value = true
            networkService.setAuth(user.id, accessToken)

            Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "Signup failed: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun logout() {
        try {
            val rToken = secureStorage.getRefreshToken()
            val payload = JSONObject().apply {
                if (!rToken.isNullOrBlank()) {
                    put("refreshToken", rToken)
                }
            }
            networkService.apiPost("/auth/logout", payload)
        } catch (_: Exception) {}

        // Stop background location tracking immediately on logout
        com.loca.app.core.location.LocaLocationService.stop(context)

        secureStorage.clearCredentials()
        locaPreferences.cachedCirclesJson = ""
        locaPreferences.selectedCircleId = ""
        networkService.setAuth(null, null)
        val prevUserId = _currentUser.value?.id ?: ""
        _currentUser.value = null
        _isAuthenticated.value = false

        // Account isolation: Purge all in-memory repository states, account-scoped offline queue, and focused member
        LocaApplication.instance.focusedMember = null
        LocaApplication.instance.memberRepository.clear()
        LocaApplication.instance.placeRepository.clear()
        LocaApplication.instance.tripRepository.clear()
        LocaApplication.instance.notificationRepository.clear()
        LocaApplication.instance.safetyRepository.clear()
        LocaApplication.instance.emergencyRepository.clear()
        if (prevUserId.isNotBlank()) {
            com.loca.app.data.local.OfflineQueueDbHelper.getInstance(context).clearForUser(prevUserId)
        }
    }

    override fun onSessionExpired(reason: String) {
        Log.w(TAG, "Auth session expired: $reason")
        com.loca.app.core.location.LocaLocationService.stop(context)
        secureStorage.clearCredentials()
        locaPreferences.cachedCirclesJson = ""
        locaPreferences.selectedCircleId = ""
        networkService.setAuth(null, null)
        val prevUserId = _currentUser.value?.id ?: ""
        _currentUser.value = null
        _isAuthenticated.value = false

        // Account isolation: Purge all in-memory repository states, account-scoped offline queue, and focused member
        LocaApplication.instance.focusedMember = null
        LocaApplication.instance.memberRepository.clear()
        LocaApplication.instance.placeRepository.clear()
        LocaApplication.instance.tripRepository.clear()
        LocaApplication.instance.notificationRepository.clear()
        LocaApplication.instance.safetyRepository.clear()
        LocaApplication.instance.emergencyRepository.clear()
        if (prevUserId.isNotBlank()) {
            com.loca.app.data.local.OfflineQueueDbHelper.getInstance(context).clearForUser(prevUserId)
        }
    }

    override suspend fun updateProfileFull(
        name: String,
        phone: String?,
        emergencyContactName: String?,
        emergencyContactPhone: String?,
        speedUnit: String?,
        speedThresholdKmh: Float?,
        locationSharingEnabled: Boolean?,
        drivingAlertsEnabled: Boolean?
    ): Result<User> {
        return try {
            val payload = JSONObject().apply {
                put("name", name.trim())
                phone?.let { put("phone", it.trim()) }
                emergencyContactName?.let { put("emergencyContactName", it.trim()) }
                emergencyContactPhone?.let { put("emergencyContactPhone", it.trim()) }
                speedUnit?.let { put("speedUnit", it.lowercase()) }
                speedThresholdKmh?.let { put("speedThresholdKmh", it.toDouble()) }
                locationSharingEnabled?.let { put("locationSharingEnabled", it) }
                drivingAlertsEnabled?.let { put("drivingAlertsEnabled", it) }
            }
            val res = networkService.apiPatch("/users/me", payload)
            val userObj = res.optJSONObject("user") ?: res
            val current = _currentUser.value
            val updated = User(
                id = userObj.optString("id", current?.id ?: ""),
                name = userObj.optString("name", name),
                email = userObj.optString("email", current?.email ?: ""),
                phone = userObj.optString("phone", phone ?: "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                avatarUrl = userObj.optString("avatarUrl", current?.avatarUrl ?: "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                memberId = userObj.optString("memberId", current?.memberId ?: ""),
                emergencyContactName = userObj.optString("emergencyContactName", emergencyContactName ?: "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                emergencyContactPhone = userObj.optString("emergencyContactPhone", emergencyContactPhone ?: "").let { if (it.isBlank() || it.equals("null", ignoreCase = true)) null else it },
                speedUnit = userObj.optString("speedUnit", speedUnit ?: "kmh"),
                locationSharingEnabled = userObj.optBoolean("locationSharingEnabled", locationSharingEnabled ?: true),
                drivingAlertsEnabled = userObj.optBoolean("drivingAlertsEnabled", drivingAlertsEnabled ?: true),
                speedThresholdKmh = userObj.optDouble("speedThresholdKmh", speedThresholdKmh?.toDouble() ?: 90.0).toFloat()
            )
            secureStorage.saveUser(
                userId = updated.id,
                email = updated.email,
                name = updated.name,
                phone = updated.phone,
                memberId = updated.memberId
            )
            _currentUser.value = updated
            Result.success(updated)
        } catch (e: Exception) {
            Log.e(TAG, "Update profile failed: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun updateProfile(name: String): Result<User> {
        return updateProfileFull(name = name)
    }
}

class RealCircleRepository(
    private val networkService: LocaNetworkService,
    private val authRepository: AuthRepository,
    private val locaPreferences: LocaPreferences,
    private val coroutineScope: CoroutineScope
) : CircleRepository {

    private val placeholderCircle = Circle(
        id = "",
        name = "No Circle Selected",
        type = "empty",
        membersCount = 0,
        onlineCount = 0,
        inviteCode = "",
        isOwner = false
    )

    private val _circles = MutableStateFlow<List<Circle>>(emptyList())
    override val circles: StateFlow<List<Circle>> = _circles.asStateFlow()

    private val _currentCircle = MutableStateFlow(placeholderCircle)
    override val currentCircle: StateFlow<Circle> = _currentCircle.asStateFlow()

    init {
        restoreCachedCircles()

        coroutineScope.launch {
            authRepository.isAuthenticated.collect { authed ->
                if (authed) {
                    refreshCircles()
                } else {
                    _circles.value = emptyList()
                    _currentCircle.value = placeholderCircle
                }
            }
        }

        networkService.onReconnectedListener = {
            coroutineScope.launch {
                refreshCircles()
            }
        }

        networkService.onCircleUpdateListener = { _, _, _ ->
            coroutineScope.launch {
                refreshCircles()
            }
        }
    }

    private fun restoreCachedCircles() {
        try {
            val cachedJson = locaPreferences.cachedCirclesJson
            if (!cachedJson.isNullOrBlank()) {
                val array = JSONArray(cachedJson)
                val parsed = mutableListOf<Circle>()
                for (i in 0 until array.length()) {
                    val c = array.getJSONObject(i)
                    parsed.add(
                        Circle(
                            id = c.getString("id"),
                            name = c.getString("name"),
                            type = "custom",
                            membersCount = c.optInt("membersCount", 1),
                            onlineCount = c.optInt("onlineCount", 0),
                            inviteCode = c.optString("inviteCode", c.optString("joinCode", "")),
                            isOwner = c.optString("role") == "OWNER" || c.optString("ownerId") == networkService.currentUserId
                        )
                    )
                }
                if (parsed.isNotEmpty()) {
                    _circles.value = parsed
                    val savedCircleId = locaPreferences.selectedCircleId
                    val matched = parsed.find { it.id == savedCircleId } ?: parsed[0]
                    _currentCircle.value = matched
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore cached circles: ${e.message}")
        }
    }

    override suspend fun refreshCircles() {
        if (!authRepository.isAuthenticated.value) return
        try {
            val res = networkService.apiGet("/circles")
            val circlesArray = res.optJSONArray("circles") ?: JSONArray()
            locaPreferences.cachedCirclesJson = circlesArray.toString()
            val parsed = mutableListOf<Circle>()

            for (i in 0 until circlesArray.length()) {
                val c = circlesArray.getJSONObject(i)
                parsed.add(
                    Circle(
                        id = c.getString("id"),
                        name = c.getString("name"),
                        type = "custom",
                        membersCount = c.optInt("membersCount", 1),
                        onlineCount = c.optInt("onlineCount", 0),
                        inviteCode = c.optString("inviteCode", c.optString("joinCode", "")),
                        isOwner = c.optString("role") == "OWNER" || c.optString("ownerId") == networkService.currentUserId
                    )
                )
            }

            _circles.value = parsed

            val savedCircleId = locaPreferences.selectedCircleId
            val currentId = _currentCircle.value.id
            val matched = parsed.find { it.id == savedCircleId }
                ?: parsed.find { it.id == currentId }
                ?: parsed.firstOrNull()

            if (matched != null) {
                _currentCircle.value = matched
                locaPreferences.selectedCircleId = matched.id
                networkService.subscribeToCircle(matched.id)
            } else {
                _currentCircle.value = placeholderCircle
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh circles: ${e.message}")
        }
    }

    override suspend fun selectCircle(circleId: String) {
        locaPreferences.selectedCircleId = circleId
        val found = _circles.value.find { it.id == circleId }
        if (found != null) {
            _currentCircle.value = found
            networkService.subscribeToCircle(circleId)
        } else if (circleId.isNotBlank()) {
            try {
                val res = networkService.apiGet("/circles/$circleId")
                val cObj = res.optJSONObject("circle") ?: res
                val circle = Circle(
                    id = cObj.getString("id"),
                    name = cObj.getString("name"),
                    type = "custom",
                    membersCount = cObj.optInt("membersCount", 1),
                    onlineCount = cObj.optInt("onlineCount", 0),
                    inviteCode = cObj.optString("inviteCode", cObj.optString("joinCode", "")),
                    isOwner = cObj.optString("role") == "OWNER" || cObj.optString("ownerId") == networkService.currentUserId
                )
                _currentCircle.value = circle
                networkService.subscribeToCircle(circleId)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to select circle $circleId: ${e.message}")
            }
        }
    }

    override suspend fun createCircle(name: String): Circle {
        val res = networkService.apiPost("/circles", JSONObject().put("name", name.trim()))
        val cObj = res.optJSONObject("circle") ?: res
        val circle = Circle(
            id = cObj.getString("id"),
            name = cObj.getString("name"),
            type = "custom",
            membersCount = cObj.optInt("membersCount", 1),
            onlineCount = cObj.optInt("onlineCount", 0),
            inviteCode = cObj.optString("inviteCode", ""),
            isOwner = true
        )
        _circles.value = listOf(circle) + _circles.value
        selectCircle(circle.id)
        locaPreferences.selectedCircleId = circle.id
        return circle
    }

    override suspend fun submitJoinCode(code: String): JoinCircleResult {
        return try {
            val payload = JSONObject().apply {
                put("code", code.trim().uppercase())
            }
            val res = networkService.apiPost("/circles/join", payload)
            if (res.optString("status") == "PENDING") {
                val reqId = res.optString("id")
                val circleName = res.optString("circleName", "the Circle")
                val msg = res.optString(
                    "message",
                    "Join request submitted! A Circle manager must approve your request before you can access the Circle."
                )
                JoinCircleResult.Pending(reqId, circleName, msg)
            } else if (res.has("circle")) {
                val cObj = res.getJSONObject("circle")
                val circle = Circle(
                    id = cObj.getString("id"),
                    name = cObj.getString("name"),
                    type = "custom",
                    membersCount = cObj.optInt("membersCount", 1),
                    onlineCount = cObj.optInt("onlineCount", 0),
                    inviteCode = cObj.optString("inviteCode", ""),
                    isOwner = cObj.optString("role") == "OWNER"
                )
                _circles.value = listOf(circle) + _circles.value.filter { it.id != circle.id }
                selectCircle(circle.id)
                JoinCircleResult.Joined(circle)
            } else {
                JoinCircleResult.Pending(
                    requestId = res.optString("id", ""),
                    circleName = res.optString("circleName", "Circle"),
                    message = res.optString("message", "Join request submitted successfully.")
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "submitJoinCode failed: ${e.message}")
            JoinCircleResult.Error(e.message ?: "Failed to join circle")
        }
    }

    override suspend fun joinCircle(inviteCode: String): Circle? {
        val result = submitJoinCode(inviteCode)
        return when (result) {
            is JoinCircleResult.Joined -> result.circle
            else -> null
        }
    }

    override suspend fun getActiveJoinCode(circleId: String): CircleJoinCode? {
        if (circleId.isBlank()) return null
        return try {
            val res = networkService.apiGet("/circles/$circleId/join-code")
            val obj = res.optJSONObject("joinCode") ?: return null
            CircleJoinCode(
                id = obj.optString("id", ""),
                circleId = obj.optString("circleId", circleId),
                code = obj.optString("code", ""),
                maxUses = if (obj.isNull("maxUses")) null else obj.optInt("maxUses"),
                usesCount = obj.optInt("usesCount", 0),
                expiresAt = obj.optString("expiresAt", "").ifBlank { null },
                isActive = obj.optInt("isActive", 0) == 1
            )
        } catch (e: Exception) {
            Log.e(TAG, "getActiveJoinCode failed: ${e.message}")
            null
        }
    }

    override suspend fun regenerateJoinCode(circleId: String, expiresInDays: Int?, maxUses: Int?): CircleJoinCode? {
        return try {
            val payload = JSONObject()
            if (expiresInDays != null) payload.put("expiresInDays", expiresInDays)
            if (maxUses != null) payload.put("maxUses", maxUses)
            val res = networkService.apiPost("/circles/$circleId/join-code/regenerate", payload)
            val obj = res.optJSONObject("joinCode") ?: return null
            val code = CircleJoinCode(
                id = obj.optString("id", ""),
                circleId = obj.optString("circleId", circleId),
                code = obj.optString("code", ""),
                maxUses = if (obj.isNull("maxUses")) null else obj.optInt("maxUses"),
                usesCount = obj.optInt("usesCount", 0),
                expiresAt = obj.optString("expiresAt", "").ifBlank { null },
                isActive = obj.optInt("isActive", 1) == 1
            )
            refreshCircles()
            code
        } catch (e: Exception) {
            Log.e(TAG, "regenerateJoinCode failed: ${e.message}")
            null
        }
    }

    override suspend fun revokeJoinCode(circleId: String): Boolean {
        return try {
            networkService.apiPost("/circles/$circleId/join-code/revoke", JSONObject())
            refreshCircles()
            true
        } catch (e: Exception) {
            Log.e(TAG, "revokeJoinCode failed: ${e.message}")
            false
        }
    }

    override suspend fun getJoinRequests(circleId: String): List<CircleJoinRequest> {
        return try {
            val res = networkService.apiGet("/circles/$circleId/join-requests")
            val array = res.optJSONArray("requests") ?: JSONArray()
            val list = mutableListOf<CircleJoinRequest>()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                list.add(
                    CircleJoinRequest(
                        id = o.getString("id"),
                        circleId = o.optString("circleId", circleId),
                        userId = o.optString("userId", ""),
                        userName = o.optString("userName", o.optString("requesterName", "Requester")),
                        userEmail = o.optString("userEmail", o.optString("requesterEmail", "")),
                        userMemberId = o.optString("userMemberId", ""),
                        requesterMemberId = o.optString("requesterMemberId", ""),
                        userAvatarUrl = o.optString("userAvatarUrl", "").ifBlank { null },
                        status = o.optString("status", "PENDING"),
                        createdAt = o.optString("createdAt", "")
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "getJoinRequests failed: ${e.message}")
            emptyList()
        }
    }

    override suspend fun approveJoinRequest(circleId: String, requestId: String): Boolean {
        return try {
            networkService.apiPost("/circles/$circleId/join-requests/$requestId/approve", JSONObject())
            refreshCircles()
            true
        } catch (e: Exception) {
            Log.e(TAG, "approveJoinRequest failed: ${e.message}")
            false
        }
    }

    override suspend fun rejectJoinRequest(circleId: String, requestId: String): Boolean {
        return try {
            networkService.apiPost("/circles/$circleId/join-requests/$requestId/reject", JSONObject())
            true
        } catch (e: Exception) {
            Log.e(TAG, "rejectJoinRequest failed: ${e.message}")
            false
        }
    }

    override suspend fun getMyPendingRequests(): List<CircleJoinRequest> {
        return try {
            val res = networkService.apiGet("/circles/join-requests/my")
            val array = res.optJSONArray("requests") ?: JSONArray()
            val list = mutableListOf<CircleJoinRequest>()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                list.add(
                    CircleJoinRequest(
                        id = o.getString("id"),
                        circleId = o.optString("circleId", ""),
                        userId = o.optString("userId", networkService.currentUserId),
                        userName = o.optString("circleName", "Circle"),
                        userEmail = "",
                        status = o.optString("status", "PENDING"),
                        createdAt = o.optString("createdAt", "")
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun updateCircle(circleId: String, name: String): Circle {
        val res = networkService.apiPatch("/circles/$circleId", JSONObject().put("name", name.trim()))
        val cObj = res.optJSONObject("circle") ?: res
        val updated = Circle(
            id = cObj.getString("id"),
            name = cObj.getString("name"),
            type = "custom",
            membersCount = cObj.optInt("membersCount", 1),
            onlineCount = cObj.optInt("onlineCount", 0),
            inviteCode = cObj.optString("inviteCode", ""),
            isOwner = cObj.optString("role") == "OWNER"
        )
        _circles.value = _circles.value.map { if (it.id == circleId) updated else it }
        if (_currentCircle.value.id == circleId) {
            _currentCircle.value = updated
        }
        return updated
    }

    override suspend fun deleteCircle(circleId: String): Boolean {
        return try {
            networkService.apiDelete("/circles/$circleId")
            _circles.value = _circles.value.filter { it.id != circleId }
            if (_currentCircle.value.id == circleId) {
                _currentCircle.value = _circles.value.firstOrNull() ?: placeholderCircle
                locaPreferences.selectedCircleId = _currentCircle.value.id
                if (_currentCircle.value.id.isNotBlank()) {
                    networkService.subscribeToCircle(_currentCircle.value.id)
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun leaveCircle(circleId: String): Boolean {
        return try {
            val myId = networkService.currentUserId
            networkService.apiDelete("/circles/$circleId/members/$myId")
            _circles.value = _circles.value.filter { it.id != circleId }
            if (_currentCircle.value.id == circleId) {
                _currentCircle.value = _circles.value.firstOrNull() ?: placeholderCircle
                locaPreferences.selectedCircleId = _currentCircle.value.id
                if (_currentCircle.value.id.isNotBlank()) {
                    networkService.subscribeToCircle(_currentCircle.value.id)
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}

class RealMemberRepository(
    private val networkService: LocaNetworkService,
    private val authRepository: AuthRepository,
    private val coroutineScope: CoroutineScope
) : MemberRepository {

    private val membersMap = ConcurrentHashMap<String, MutableStateFlow<List<Member>>>()

    init {
        // Wire up live updates from WebSocket
        networkService.onLocationUpdateListener = { memberId, lat, lng, acc, speed, bearing, battery, activity, timestamp ->
            updateMemberLocation(
                memberId = memberId,
                latitude = lat,
                longitude = lng,
                accuracy = acc,
                speedKmh = speed,
                bearing = bearing,
                battery = battery,
                activity = activity,
                timestamp = timestamp
            )
        }

        networkService.onCircleMembersSyncListener = { circleId, members ->
            syncCircleMembers(circleId, members)
        }

        networkService.onMemberPresenceListener = { memberId, online, onlineState, presTs ->
            updateMemberPresence(memberId, online, onlineState, presTs)
        }

        networkService.onMemberProfileUpdatedListener = { memberObj ->
            val memberId = memberObj.optString("id", memberObj.optString("userId"))
            val name = memberObj.optString("name")
            val phone = memberObj.optString("phone")
            if (memberId.isNotBlank() && name.isNotBlank()) {
                membersMap.values.forEach { flow ->
                    val list = flow.value
                    val index = list.indexOfFirst { it.id == memberId }
                    if (index != -1) {
                        val existing = list[index]
                        val updated = existing.copy(
                            name = name,
                            initials = name.take(2).uppercase(),
                            phone = phone.ifBlank { existing.phone }
                        )
                        val newList = list.toMutableList()
                        newList[index] = updated
                        flow.value = newList
                    }
                }
            }
        }
    }

    override fun getMembersFlow(circleId: String): StateFlow<List<Member>> {
        val flow = membersMap.getOrPut(circleId) {
            MutableStateFlow(emptyList())
        }
        if (circleId.isNotBlank()) {
            coroutineScope.launch {
                fetchCircleMembers(circleId)
            }
        }
        return flow.asStateFlow()
    }

    override suspend fun fetchCircleMembers(circleId: String) {
        if (circleId.isBlank() || !authRepository.isAuthenticated.value) return
        try {
            val res = networkService.apiGet("/circles/$circleId/locations")
            val membersArray = res.optJSONArray("members") ?: JSONArray()
            val parsed = mutableListOf<Member>()
            val nowMs = System.currentTimeMillis()
            val staleThresholdMs = 5 * 60 * 1000L

            for (i in 0 until membersArray.length()) {
                val m = membersArray.getJSONObject(i)
                val mId = m.optString("id", m.optString("userId"))
                val hasLat = m.has("latitude") && !m.isNull("latitude")
                val hasLng = m.has("longitude") && !m.isNull("longitude")
                val lat = if (hasLat) m.getDouble("latitude") else null
                val lng = if (hasLng) m.getDouble("longitude") else null
                val isUser = mId == networkService.currentUserId

                val rawGpsTs = if (m.has("timestamp") && !m.isNull("timestamp")) {
                    val tVal = m.optLong("timestamp")
                    if (tVal > 0L) {
                        if (tVal < 100_000_000_000L) tVal * 1000L else tVal
                    } else {
                        val tsStr = m.optString("timestamp")
                        if (tsStr.isNotBlank()) {
                            runCatching { java.time.Instant.parse(tsStr).toEpochMilli() }.getOrNull()
                        } else null
                    }
                } else null

                val rawPresTs = if (m.has("presenceTimestamp") && !m.isNull("presenceTimestamp")) {
                    val pVal = m.optLong("presenceTimestamp")
                    if (pVal > 0L) {
                        if (pVal < 100_000_000_000L) pVal * 1000L else pVal
                    } else null
                } else {
                    val lastUp = m.optString("lastUpdated")
                    if (lastUp.isNotBlank()) {
                        runCatching { java.time.Instant.parse(lastUp).toEpochMilli() }.getOrNull()
                    } else null
                } ?: nowMs

                val diffMs = if (rawGpsTs != null) (nowMs - rawGpsTs).coerceAtLeast(0L) else null

                val locState = when {
                    !hasLat || !hasLng || rawGpsTs == null -> LocationState.OFFLINE
                    diffMs != null && diffMs <= 2 * 60 * 1000L -> LocationState.LIVE
                    diffMs != null && diffMs <= 15 * 60 * 1000L -> LocationState.STALE
                    else -> LocationState.OFFLINE
                }

                val timeAgoText = when {
                    rawGpsTs == null || !hasLat || diffMs == null -> "No location reported"
                    diffMs < 10_000 -> "Last updated just now"
                    diffMs < 60_000 -> "Last updated ${diffMs / 1000} seconds ago"
                    diffMs < 3600_000 -> "Last updated ${diffMs / 60000} minutes ago"
                    diffMs < 86400_000 -> "Last updated ${diffMs / 3600_000} hours ago"
                    else -> "Last updated ${diffMs / 86400_000} days ago"
                }

                val actStr = m.optString("activity", m.optString("motionState", "UNKNOWN")).uppercase()
                val act = runCatching { ActivityState.valueOf(actStr) }.getOrDefault(ActivityState.UNKNOWN)
                val phone = m.optString("phone").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: ""
                val email = m.optString("email").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: ""
                val role = m.optString("role", "MEMBER")
                val avatarUrl = m.optString("avatarUrl").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

                val isOnline = m.optBoolean("online", false) ||
                    m.optString("onlineState", "").equals("LIVE", ignoreCase = true) ||
                    (isUser && networkService.isConnected)

                parsed.add(
                    Member(
                        id = mId,
                        name = m.optString("name", "Member"),
                        initials = m.optString("initials", m.optString("name", "M").take(2).uppercase()),
                        phone = phone,
                        email = email,
                        role = role,
                        avatarUrl = avatarUrl,
                        latitude = lat,
                        longitude = lng,
                        battery = m.optInt("battery", 100),
                        online = isOnline,
                        activity = act,
                        speedKmh = m.optInt("speed", 0),
                        lastUpdatedText = timeAgoText,
                        address = m.optString("address", ""),
                        isCurrentUser = isUser,
                        locationState = locState,
                        accuracy = if (m.has("accuracy") && !m.isNull("accuracy")) m.getDouble("accuracy").toFloat() else null,
                        bearing = if (m.has("bearing") && !m.isNull("bearing")) m.getDouble("bearing").toFloat() else null,
                        timestamp = rawGpsTs,
                        presenceTimestamp = rawPresTs
                    )
                )
            }

            syncCircleMembers(circleId, parsed)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch members for circle $circleId: ${e.message}")
        }
    }

    override suspend fun getMemberById(memberId: String): Member? {
        return membersMap.values.flatMap { it.value }.find { it.id == memberId }
    }

    override fun updateMemberLocationState(memberId: String, state: LocationState) {
        membersMap.forEach { (_, flow) ->
            val list = flow.value
            val index = list.indexOfFirst { it.id == memberId }
            if (index != -1) {
                val existing = list[index]
                val updated = existing.copy(
                    locationState = state
                )
                val newList = list.toMutableList()
                newList[index] = updated
                flow.value = newList
            }
        }
    }

    override fun updateMemberPresence(memberId: String, online: Boolean, onlineState: String?, presenceTimestamp: Long) {
        membersMap.forEach { (_, flow) ->
            val list = flow.value
            val index = list.indexOfFirst { it.id == memberId }
            if (index != -1) {
                val existing = list[index]
                val existingPresTs = existing.presenceTimestamp ?: 0L
                if (existingPresTs > presenceTimestamp) {
                    Log.d("RealMemberRepository", "Dropping out-of-order presence update for ${existing.name}: $presenceTimestamp < $existingPresTs")
                    return@forEach
                }
                val updated = existing.copy(
                    online = online,
                    presenceTimestamp = presenceTimestamp
                )
                val newList = list.toMutableList()
                newList[index] = updated
                flow.value = newList
            }
        }
    }

    override fun updateMemberLocation(
        memberId: String,
        latitude: Double,
        longitude: Double,
        accuracy: Float?,
        speedKmh: Int?,
        bearing: Float?,
        battery: Int?,
        activity: ActivityState?,
        timestamp: Long,
        address: String?
    ) {
        val nowMs = System.currentTimeMillis()
        val normalizedTs = if (timestamp > 0L && timestamp < 100_000_000_000L) timestamp * 1000L else timestamp
        val ageMs = if (normalizedTs > 0L) (nowMs - normalizedTs).coerceAtLeast(0L) else 0L
        val locState = when {
            ageMs <= 2 * 60 * 1000L -> LocationState.LIVE
            ageMs <= 15 * 60 * 1000L -> LocationState.STALE
            else -> LocationState.OFFLINE
        }
        val timeAgoText = when {
            normalizedTs <= 0L -> "No location reported"
            ageMs < 10_000 -> "Last updated just now"
            ageMs < 60_000 -> "Last updated ${ageMs / 1000} seconds ago"
            ageMs < 3600_000 -> "Last updated ${ageMs / 60000} minutes ago"
            ageMs < 86400_000 -> "Last updated ${ageMs / 3600_000} hours ago"
            else -> "Last updated ${ageMs / 86400_000} days ago"
        }

        membersMap.forEach { (_, flow) ->
            val list = flow.value
            val index = list.indexOfFirst { it.id == memberId }
            if (index != -1) {
                val existing = list[index]
                if (existing.timestamp != null && normalizedTs > 0L && normalizedTs < existing.timestamp) {
                    Log.d("RealMemberRepository", "Dropping out-of-order location update for ${existing.name}: $normalizedTs < ${existing.timestamp}")
                    return@forEach
                }
                val presTs = System.currentTimeMillis()
                val updated = existing.copy(
                    latitude = latitude,
                    longitude = longitude,
                    accuracy = accuracy ?: existing.accuracy,
                    bearing = bearing ?: existing.bearing,
                    speedKmh = speedKmh ?: existing.speedKmh,
                    battery = battery ?: existing.battery,
                    activity = activity ?: existing.activity,
                    online = true,
                    locationState = locState,
                    lastUpdatedText = timeAgoText,
                    timestamp = normalizedTs,
                    presenceTimestamp = presTs,
                    address = address ?: existing.address
                )
                val newList = list.toMutableList()
                newList[index] = updated
                flow.value = newList
            }
        }
    }

    override fun syncCircleMembers(circleId: String, members: List<Member>) {
        val flow = membersMap.getOrPut(circleId) { MutableStateFlow(emptyList()) }
        val currentList = flow.value
        val mergedList = members.map { incoming ->
            val existing = currentList.find { it.id == incoming.id }
            if (existing != null) {
                reconcileMember(existing, incoming)
            } else {
                incoming
            }
        }
        flow.value = mergedList
    }

    companion object {
        fun reconcileMember(existing: Member, incoming: Member): Member {
            // 1. Reconcile GPS Coordinates & Telemetry strictly using GPS-fix timestamps
            val existingGpsTs = existing.timestamp ?: 0L
            val incomingGpsTs = incoming.timestamp ?: 0L

            val resolvedGpsMember = when {
                existingGpsTs > incomingGpsTs && existing.hasValidLocation -> existing
                incoming.hasValidLocation -> incoming
                existing.hasValidLocation -> existing
                else -> incoming
            }

            // 2. Reconcile Online Presence strictly using authoritative presence timestamps
            val existingPresTs = existing.presenceTimestamp ?: 0L
            val incomingPresTs = incoming.presenceTimestamp ?: 0L

            val (resolvedOnline, resolvedPresTs) = if (existingPresTs > incomingPresTs) {
                // Existing presence is newer (e.g. WebSocket presence arrived after REST was dispatched)
                Pair(existing.online, existing.presenceTimestamp)
            } else {
                // Incoming presence is newer or equal (e.g. server confirmed OFFLINE or newer ONLINE)
                Pair(incoming.online, incoming.presenceTimestamp)
            }

            return incoming.copy(
                latitude = resolvedGpsMember.latitude,
                longitude = resolvedGpsMember.longitude,
                accuracy = resolvedGpsMember.accuracy,
                speedKmh = resolvedGpsMember.speedKmh,
                bearing = resolvedGpsMember.bearing,
                activity = resolvedGpsMember.activity,
                battery = resolvedGpsMember.battery,
                batteryCharging = resolvedGpsMember.batteryCharging,
                address = resolvedGpsMember.address,
                locationState = resolvedGpsMember.locationState,
                lastUpdatedText = resolvedGpsMember.lastUpdatedText,
                timestamp = resolvedGpsMember.timestamp,
                online = resolvedOnline,
                presenceTimestamp = resolvedPresTs
            )
        }
    }

    override suspend fun removeMember(circleId: String, memberId: String): Boolean {
        return try {
            networkService.apiDelete("/circles/$circleId/members/$memberId")
            membersMap[circleId]?.let { flow ->
                flow.value = flow.value.filter { it.id != memberId }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun clear() {
        membersMap.clear()
    }
}

class RealLocationRepository(
    private val networkService: LocaNetworkService
) : LocationRepository {

    private val _currentLocation = MutableStateFlow<LocationData?>(null)
    override val currentLocation: StateFlow<LocationData?> = _currentLocation.asStateFlow()

    override suspend fun checkIn(): Boolean {
        val cur = _currentLocation.value ?: return false
        val circleId = networkService.currentCircleId
        if (circleId.isNotBlank()) {
            networkService.sendCheckIn(circleId, cur.latitude, cur.longitude, cur.address)
        }
        return true
    }

    override fun updateLocation(
        latitude: Double,
        longitude: Double,
        accuracy: Float?,
        speed: Float?,
        bearing: Float?,
        altitude: Double?,
        battery: Int?,
        motionState: MotionState,
        address: String?
    ) {
        _currentLocation.value = LocationData(
            latitude = latitude,
            longitude = longitude,
            accuracy = accuracy ?: 5.0f,
            timestamp = System.currentTimeMillis(),
            speed = speed,
            bearing = bearing,
            altitude = altitude,
            battery = battery ?: 100,
            motionState = motionState,
            address = address ?: _currentLocation.value?.address ?: ""
        )
    }
}

class RealPlaceRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope? = null
) : PlaceRepository {

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    override val places: StateFlow<List<Place>> = _places.asStateFlow()

    init {
        networkService.onPlaceUpdateListener = { _, action, data ->
            val placeObj = data.optJSONObject("place")
            if (placeObj != null) {
                val p = parsePlace(placeObj)
                if (action.contains("DELETE", ignoreCase = true)) {
                    _places.value = _places.value.filter { it.id != p.id }
                } else {
                    val current = _places.value.toMutableList()
                    val idx = current.indexOfFirst { it.id == p.id }
                    if (idx >= 0) current[idx] = p else current.add(0, p)
                    _places.value = current
                }
            } else if (action.contains("DELETE", ignoreCase = true)) {
                val pId = data.optString("placeId")
                if (pId.isNotBlank()) {
                    _places.value = _places.value.filter { it.id != pId }
                }
            }
        }
    }

    private fun parsePlace(pObj: JSONObject): Place {
        return Place(
            id = pObj.optString("id", ""),
            name = pObj.optString("name", "Place"),
            icon = pObj.optString("icon", "location"),
            address = pObj.optString("address", "Custom Geofence Location"),
            latitude = pObj.optDouble("latitude", 0.0),
            longitude = pObj.optDouble("longitude", 0.0),
            radiusMeters = pObj.optDouble("radius", pObj.optDouble("radiusMeters", 100.0)),
            geofenceEnabled = true
        )
    }

    override suspend fun refreshPlaces(circleId: String) {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }.ifBlank {
            LocaApplication.instance.circleRepository.currentCircle.value?.id ?: ""
        }
        val endpoint = if (targetCircleId.isNotBlank()) "/places?circleId=$targetCircleId" else "/places"
        try {
            val res = networkService.apiGet(endpoint)
            val arr = res.optJSONArray("places") ?: JSONArray()
            val list = mutableListOf<Place>()
            for (i in 0 until arr.length()) {
                list.add(parsePlace(arr.getJSONObject(i)))
            }
            _places.value = list
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh places: ${e.message}")
        }
    }

    override suspend fun addPlace(name: String, address: String, lat: Double, lng: Double, radius: Double): Place {
        val circleId = networkService.currentCircleId.ifBlank {
            LocaApplication.instance.circleRepository.currentCircle.value?.id ?: ""
        }
        val payload = JSONObject().apply {
            put("circleId", circleId)
            put("name", name)
            put("address", address)
            put("latitude", lat)
            put("longitude", lng)
            put("radius", radius)
            put("type", "OTHER")
        }
        val res = networkService.apiPost("/places", payload)
        val pObj = res.optJSONObject("place") ?: res
        val place = parsePlace(pObj)
        _places.value = listOf(place) + _places.value.filter { it.id != place.id }
        return place
    }

    override suspend fun updatePlace(placeId: String, name: String, address: String, radius: Double, enabled: Boolean): Place {
        val payload = JSONObject().apply {
            put("name", name)
            put("address", address)
            put("radius", radius)
        }
        val res = networkService.apiPatch("/places/$placeId", payload)
        val pObj = res.optJSONObject("place") ?: res
        val updated = parsePlace(pObj).copy(geofenceEnabled = enabled)
        _places.value = _places.value.map { if (it.id == placeId) updated else it }
        return updated
    }

    override suspend fun deletePlace(placeId: String): Boolean {
        return try {
            networkService.apiDelete("/places/$placeId")
            _places.value = _places.value.filter { it.id != placeId }
            true
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun toggleGeofence(placeId: String, enabled: Boolean) {
        _places.value = _places.value.map {
            if (it.id == placeId) it.copy(geofenceEnabled = enabled) else it
        }
    }

    override suspend fun getPlaceVisits(placeId: String, circleId: String): List<PlaceVisitItem> {
        val cId = circleId.ifBlank { networkService.currentCircleId }.ifBlank {
            LocaApplication.instance.circleRepository.currentCircle.value?.id ?: ""
        }
        if (cId.isBlank()) return emptyList()
        return try {
            val res = networkService.apiGet("/circles/$cId/visits?placeId=$placeId&limit=20")
            val arr = res.optJSONArray("visits") ?: JSONArray()
            val list = mutableListOf<PlaceVisitItem>()
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                list.add(
                    PlaceVisitItem(
                        id = v.optString("id"),
                        placeId = v.optString("placeId", placeId),
                        placeName = v.optString("placeName", ""),
                        userId = v.optString("userId"),
                        userName = v.optString("userName", "Member"),
                        arrivalAt = v.optString("arrivalAt"),
                        departureAt = if (v.has("departureAt") && !v.isNull("departureAt")) v.optString("departureAt") else null,
                        durationSeconds = if (v.has("durationSeconds") && !v.isNull("durationSeconds")) v.optLong("durationSeconds") else null,
                        visitStatus = v.optString("visitStatus", "ACTIVE")
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get place visits for $placeId: ${e.message}")
            emptyList()
        }
    }

    override fun clear() {
        _places.value = emptyList()
    }
}

class RealTimelineRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope? = null
) : TimelineRepository {
    private val _timelineEvents = MutableStateFlow<List<TimelineEvent>>(emptyList())
    override val timelineEvents: StateFlow<List<TimelineEvent>> = _timelineEvents.asStateFlow()

    init {
        networkService.onTimelineEventListener = { eventObj ->
            val event = parseTimelineEvent(eventObj)
            _timelineEvents.value = listOf(event) + _timelineEvents.value.filter { it.id != event.id }
        }
    }

    private fun parseTimelineEvent(obj: JSONObject): TimelineEvent {
        val metaObj = obj.optJSONObject("metadata")
        val metaMap = mutableMapOf<String, Any?>()
        if (metaObj != null) {
            val keys = metaObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                metaMap[k] = metaObj.opt(k)
            }
        }
        return TimelineEvent(
            id = obj.optString("id", java.util.UUID.randomUUID().toString()),
            circleId = obj.optString("circleId", ""),
            userId = obj.optString("userId", ""),
            userName = obj.optString("userName", "Member"),
            eventType = obj.optString("eventType", "EVENT"),
            title = obj.optString("title", ""),
            description = if (obj.has("description") && !obj.isNull("description")) obj.optString("description") else null,
            timestamp = obj.optString("timestamp", ""),
            source = obj.optString("source", "OBSERVED"),
            metadata = metaMap
        )
    }

    override suspend fun refreshTimeline(circleId: String, userId: String?) {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }.ifBlank {
            LocaApplication.instance.circleRepository.currentCircle.value?.id ?: ""
        }
        if (targetCircleId.isBlank()) return

        val userParam = if (!userId.isNullOrBlank()) "&userId=$userId" else ""
        try {
            val res = networkService.apiGet("/circles/$targetCircleId/timeline?limit=50$userParam")
            val arr = res.optJSONArray("events") ?: JSONArray()
            val list = mutableListOf<TimelineEvent>()
            for (i in 0 until arr.length()) {
                list.add(parseTimelineEvent(arr.getJSONObject(i)))
            }
            _timelineEvents.value = list
        } catch (e: Exception) {
            Log.w("RealTimelineRepository", "Failed to refresh timeline: ${e.message}")
        }
    }

    override suspend fun recordEvent(circleId: String, eventType: String, title: String, description: String?, metadata: Map<String, Any?>) {
        val payload = JSONObject().apply {
            put("eventType", eventType)
            put("title", title)
            if (description != null) put("description", description)
            put("metadata", JSONObject(metadata))
        }
        try {
            val res = networkService.apiPost("/circles/$circleId/timeline", payload)
            val eventObj = res.optJSONObject("data") ?: res
            val event = parseTimelineEvent(eventObj)
            _timelineEvents.value = listOf(event) + _timelineEvents.value.filter { it.id != event.id }
        } catch (e: Exception) {
            Log.w("RealTimelineRepository", "Failed to record timeline event: ${e.message}")
        }
    }

    override fun clear() {
        _timelineEvents.value = emptyList()
    }
}

class RealTripRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope? = null
) : TripRepository {
    private val _activeTrip = MutableStateFlow<Trip?>(null)
    override val activeTrip: StateFlow<Trip?> = _activeTrip.asStateFlow()

    private val _tripHistory = MutableStateFlow<List<Trip>>(emptyList())
    override val tripHistory: StateFlow<List<Trip>> = _tripHistory.asStateFlow()

    init {
        networkService.onTripUpdateListener = { _, eventType, tripData ->
            val trip = parseTrip(tripData)
            when (eventType.uppercase()) {
                "TRIP_STARTED" -> {
                    _activeTrip.value = trip.copy(isActive = true)
                }
                "TRIP_COMPLETED" -> {
                    _activeTrip.value = null
                    _tripHistory.value = listOf(trip.copy(isActive = false)) + _tripHistory.value.filter { it.id != trip.id }
                }
                else -> {
                    if (trip.isActive) {
                        _activeTrip.value = trip
                    }
                }
            }
        }
    }

    private fun parseTrip(tObj: JSONObject): Trip {
        val startLat = tObj.optDouble("startLatitude", tObj.optDouble("startLat", 0.0))
        val startLng = tObj.optDouble("startLongitude", tObj.optDouble("startLng", 0.0))
        val endLat = tObj.optDouble("endLatitude", tObj.optDouble("endLat", startLat))
        val endLng = tObj.optDouble("endLongitude", tObj.optDouble("endLng", startLng))
        val distMeters = tObj.optDouble("distanceMeters", 0.0)
        val distKm = String.format("%.1f km", distMeters / 1000.0)
        val maxSpeed = (tObj.optDouble("maxSpeed", tObj.optDouble("maxSpeedMps", 0.0)) * 3.6).toInt()
        val avgSpeed = (tObj.optDouble("averageSpeed", tObj.optDouble("avgSpeedMps", 0.0)) * 3.6).toInt()
        val curSpeed = (tObj.optDouble("currentSpeed", tObj.optDouble("currentSpeedMps", 0.0)) * 3.6).toInt()
        val status = tObj.optString("status", "COMPLETED")
        val isAct = status == "ACTIVE"

        val waypointsArr = tObj.optJSONArray("waypoints")
        val routePts = mutableListOf<RoutePoint>()
        if (waypointsArr != null && waypointsArr.length() > 0) {
            for (i in 0 until waypointsArr.length()) {
                val pt = waypointsArr.getJSONObject(i)
                val lat = pt.optDouble("latitude", 0.0)
                val lng = pt.optDouble("longitude", 0.0)
                val spd = (pt.optDouble("speed", 0.0) * 3.6).toInt()
                val ts = pt.optString("timestamp", "")
                val label = if (i == 0) "Start" else if (i == waypointsArr.length() - 1) "End" else null
                routePts.add(RoutePoint(lat, lng, spd, ts, label))
            }
        } else if (startLat != 0.0 && startLng != 0.0) {
            routePts.add(RoutePoint(startLat, startLng, 0, "Start", "Trip Start"))
            routePts.add(RoutePoint(endLat, endLng, curSpeed, "End", "Trip End"))
        }

        return Trip(
            id = tObj.optString("id", ""),
            title = tObj.optString("title", "Recorded Trip"),
            isActive = isAct,
            startTime = tObj.optString("startedAt", tObj.optString("startTime", "")),
            duration = tObj.optString("duration", "${tObj.optInt("durationSeconds", 0) / 60} min"),
            distance = distKm,
            currentSpeedKmh = curSpeed,
            maxSpeedKmh = maxSpeed,
            avgSpeedKmh = avgSpeed,
            safetyScore = tObj.optInt("safetyScore", 95),
            date = tObj.optString("createdAt", tObj.optString("date", "Today")),
            routePoints = routePts
        )
    }

    override suspend fun refreshTrips(circleId: String, userId: String) {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }
        try {
            val queryParams = mutableListOf<String>()
            if (targetCircleId.isNotBlank()) queryParams.add("circleId=$targetCircleId")
            if (userId.isNotBlank()) queryParams.add("userId=$userId")
            val q = if (queryParams.isNotEmpty()) "?" + queryParams.joinToString("&") else ""
            val res = networkService.apiGet("/trips$q")
            val arr = res.optJSONArray("trips") ?: JSONArray()
            val list = mutableListOf<Trip>()
            for (i in 0 until arr.length()) {
                list.add(parseTrip(arr.getJSONObject(i)))
            }
            _tripHistory.value = list

            try {
                val actRes = networkService.apiGet("/trips/active$q")
                val actObj = actRes.optJSONObject("trip")
                if (actObj != null) {
                    _activeTrip.value = parseTrip(actObj).copy(isActive = true)
                } else {
                    _activeTrip.value = null
                }
            } catch (_: Exception) {}
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh trips: ${e.message}")
        }
    }

    override suspend fun getTripById(tripId: String): Trip? {
        val found = _tripHistory.value.find { it.id == tripId && it.routePoints.size > 2 }
        if (found != null) return found
        return try {
            val res = networkService.apiGet("/trips/$tripId")
            val obj = res.optJSONObject("trip") ?: res
            parseTrip(obj)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getWeeklyReport(circleId: String, weekOffset: Int, userId: String): WeeklyDriveReport? {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }
        return try {
            val q = buildString {
                append("?circleId=").append(targetCircleId)
                append("&weekOffset=").append(weekOffset)
                if (userId.isNotBlank()) append("&userId=").append(userId)
            }
            val res = networkService.apiGet("/trips/weekly-report$q")
            val reportObj = res.optJSONObject("data") ?: res

            val trendsArr = reportObj.optJSONArray("trends") ?: JSONArray()
            val trendsList = mutableListOf<DailyTrend>()
            for (i in 0 until trendsArr.length()) {
                val tr = trendsArr.getJSONObject(i)
                trendsList.add(
                    DailyTrend(
                        day = tr.optString("day", ""),
                        date = tr.optString("date", ""),
                        trips = tr.optInt("trips", 0),
                        distanceKm = tr.optDouble("distanceKm", 0.0).toFloat()
                    )
                )
            }

            val eventsObj = reportObj.optJSONObject("events")
            val compObj = reportObj.optJSONObject("comparison")
            val distObj = reportObj.optJSONObject("distractedDriving")

            WeeklyDriveReport(
                status = reportObj.optString("status", "VALID"),
                weekOffset = reportObj.optInt("weekOffset", weekOffset),
                startDate = reportObj.optString("startDate", ""),
                endDate = reportObj.optString("endDate", ""),
                totalDistanceKm = reportObj.optDouble("totalDistanceKm", 0.0).toFloat(),
                totalDurationMinutes = reportObj.optInt("totalDurationMinutes", 0),
                tripCount = reportObj.optInt("tripCount", 0),
                avgSpeedKmh = reportObj.optDouble("avgSpeedKmh", 0.0).toFloat(),
                speedingCount = eventsObj?.optInt("speeding", 0) ?: 0,
                harshAccelerationCount = eventsObj?.optInt("harshAcceleration", 0) ?: 0,
                harshBrakingCount = eventsObj?.optInt("harshBraking", 0) ?: 0,
                sharpTurnsCount = eventsObj?.optInt("sharpTurns", 0) ?: 0,
                safetyScore = if (reportObj.has("safetyScore") && !reportObj.isNull("safetyScore")) reportObj.optInt("safetyScore") else null,
                scoreTier = if (reportObj.has("scoreTier") && !reportObj.isNull("scoreTier")) reportObj.optString("scoreTier") else null,
                distractedDrivingAvailable = distObj?.optBoolean("available", false) ?: false,
                distractedDrivingStatus = distObj?.optString("status", "UNAVAILABLE") ?: "UNAVAILABLE",
                distractedDrivingNote = distObj?.optString("note", "Unsupported without external vehicle telemetry/camera") ?: "Unsupported on device",
                distanceDeltaKm = compObj?.optDouble("distanceDeltaKm", 0.0)?.toFloat() ?: 0f,
                tripsDelta = compObj?.optInt("tripsDelta", 0) ?: 0,
                scoreDelta = compObj?.optInt("scoreDelta", 0) ?: 0,
                trends = trendsList
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load weekly report: ${e.message}")
            null
        }
    }

    override suspend fun getTripsForDate(circleId: String, dateIso: String, userId: String): List<Trip> {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }
        return try {
            val from = "${dateIso}T00:00:00.000Z"
            val to = "${dateIso}T23:59:59.999Z"
            val q = buildString {
                append("?circleId=").append(targetCircleId)
                append("&from=").append(from)
                append("&to=").append(to)
                if (userId.isNotBlank()) append("&userId=").append(userId)
            }
            val res = networkService.apiGet("/trips$q")
            val arr = res.optJSONArray("trips") ?: JSONArray()
            val list = mutableListOf<Trip>()
            for (i in 0 until arr.length()) {
                list.add(parseTrip(arr.getJSONObject(i)))
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch trips for date $dateIso: ${e.message}")
            emptyList()
        }
    }

    override suspend fun getDrivingEvents(circleId: String, from: String?, to: String?, type: String?, userId: String): List<DrivingSafetyEventDetail> {
        val targetUserId = userId.ifBlank { networkService.currentUserId } ?: return emptyList()
        return try {
            val params = mutableListOf<String>()
            if (circleId.isNotBlank()) params.add("circleId=$circleId")
            if (!from.isNullOrBlank()) params.add("from=$from")
            if (!to.isNullOrBlank()) params.add("to=$to")
            if (!type.isNullOrBlank()) params.add("type=$type")
            val q = if (params.isNotEmpty()) "?" + params.joinToString("&") else ""

            val res = networkService.apiGet("/users/$targetUserId/driving-events$q")
            val arr = res.optJSONArray("drivingEvents") ?: JSONArray()
            val list = mutableListOf<DrivingSafetyEventDetail>()
            for (i in 0 until arr.length()) {
                val ev = arr.getJSONObject(i)
                val evType = ev.optString("eventType", "DRIVING_EVENT")
                val sev = ev.optString("severity", "LOW")
                val value = ev.optString("value", "")
                val thresh = ev.optString("threshold", "")
                val ts = ev.optString("timestamp", "")
                val lat = ev.optDouble("latitude", 0.0)
                val lng = ev.optDouble("longitude", 0.0)

                val title = when (evType) {
                    "SPEEDING" -> "Speeding (${value} km/h)"
                    "HARSH_ACCELERATION" -> "Rapid Acceleration (+${value} m/s²)"
                    "HARSH_BRAKING" -> "Hard Braking (-${value} m/s²)"
                    "SHARP_TURN" -> "Sharp Turn (${value}°/s)"
                    else -> evType.replace("_", " ")
                }

                list.add(
                    DrivingSafetyEventDetail(
                        id = ev.optString("id", ""),
                        type = evType,
                        title = title,
                        timestamp = ts,
                        measuredValue = value,
                        thresholdText = thresh,
                        severity = sev,
                        location = if (lat != 0.0 && lng != 0.0) String.format("%.4f, %.4f", lat, lng) else "Recorded Route"
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch driving events: ${e.message}")
            emptyList()
        }
    }

    override fun clear() {
        _activeTrip.value = null
        _tripHistory.value = emptyList()
    }
}

class RealSafetyRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope? = null
) : SafetyRepository {
    private val _safetyScore = MutableStateFlow(SafetyScore(score = 100, status = "Excellent"))
    override val safetyScore: StateFlow<SafetyScore> = _safetyScore.asStateFlow()

    private val _accidentProtectionActive = MutableStateFlow(true)
    override val accidentProtectionActive: StateFlow<Boolean> = _accidentProtectionActive.asStateFlow()

    private val _sensitivity = MutableStateFlow(AccidentSensitivity.BALANCED)
    override val sensitivity: StateFlow<AccidentSensitivity> = _sensitivity.asStateFlow()

    private val _sosCountdownDuration = MutableStateFlow(10)
    override val sosCountdownDuration: StateFlow<Int> = _sosCountdownDuration.asStateFlow()

    init {
        networkService.onDrivingEventListener = { _, _ ->
            coroutineScope?.launch {
                refreshSafetyScore()
            }
        }
    }

    override suspend fun refreshSafetyScore(circleId: String) {
        val targetCircleId = circleId.ifBlank { networkService.currentCircleId }
        try {
            val res = if (targetCircleId.isNotBlank()) {
                networkService.apiGet("/circles/$targetCircleId/safety-score")
            } else if (networkService.currentUserId.isNotBlank()) {
                networkService.apiGet("/users/${networkService.currentUserId}/safety-score")
            } else return

            val scoreVal = res.optInt("score", res.optInt("circleScore", 95))
            val tier = res.optString("tier", res.optString("status", "Good")).lowercase().replaceFirstChar { it.uppercase() }

            val deductionsList = mutableListOf<ScoreDeduction>()
            val dedArray = res.optJSONArray("deductions")
            if (dedArray != null) {
                for (i in 0 until dedArray.length()) {
                    val d = dedArray.getJSONObject(i)
                    deductionsList.add(
                        ScoreDeduction(
                            name = d.optString("name", "Driving Event"),
                            points = d.optInt("penalty", d.optInt("points", 5)),
                            occurrences = d.optInt("count", d.optInt("occurrences", 1)),
                            icon = d.optString("icon", "warning")
                        )
                    )
                }
            }

            _safetyScore.value = SafetyScore(
                score = if (scoreVal in 0..100) scoreVal else 95,
                status = tier,
                deductions = deductionsList
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh safety score: ${e.message}")
        }
    }

    override suspend fun setAccidentProtection(enabled: Boolean) {
        _accidentProtectionActive.value = enabled
    }

    override suspend fun setSensitivity(sensitivity: AccidentSensitivity) {
        _sensitivity.value = sensitivity
    }

    override suspend fun setSosCountdownDuration(seconds: Int) {
        _sosCountdownDuration.value = seconds
    }

    override fun clear() {
        _safetyScore.value = SafetyScore()
    }
}

class RealEmergencyRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope,
    private val preferences: LocaPreferences? = null
) : EmergencyRepository {
    private val _emergencyStatus = MutableStateFlow(EmergencyStatus.RESOLVED)
    override val emergencyStatus: StateFlow<EmergencyStatus> = _emergencyStatus.asStateFlow()

    private val _activeEmergencyEvent = MutableStateFlow<EmergencyEvent?>(null)
    override val activeEmergencyEvent: StateFlow<EmergencyEvent?> = _activeEmergencyEvent.asStateFlow()

    private val _countdownRemaining = MutableStateFlow(10)
    override val countdownRemaining: StateFlow<Int> = _countdownRemaining.asStateFlow()

    private val _sosDeliveryStatus = MutableStateFlow("IDLE")
    override val sosDeliveryStatus: StateFlow<String> = _sosDeliveryStatus.asStateFlow()

    private val stateMutex = Mutex()
    private val cancelledOrResolvedEventIds = ConcurrentHashMap.newKeySet<String>()

    private var countdownJob: kotlinx.coroutines.Job? = null
    private var countdownDeadlineElapsedRealtime: Long = 0L
    private var countdownDeadlineWallClock: Long = 0L
    private var currentActiveEventId: String? = null

    init {
        networkService.onEmergencyAlertListener = { circleId, alertType, data ->
            val emObj = data.optJSONObject("emergency") ?: data.optJSONObject("accident") ?: data
            val emId = emObj.optString("id", emObj.optString("emergencyId", "em-${System.currentTimeMillis()}"))
            val initiator = emObj.optString("userName", emObj.optString("initiatedBy", "Circle Member"))
            val statusStr = emObj.optString("status", "ACTIVE")

            _activeEmergencyEvent.value = EmergencyEvent(
                id = emId,
                type = alertType,
                date = "Just now",
                initiatedBy = initiator,
                status = statusStr,
                location = "Current Location"
            )

            if (alertType.contains("COUNTDOWN", ignoreCase = true)) {
                _emergencyStatus.value = EmergencyStatus.COUNTDOWN
            } else if (statusStr == "ACKNOWLEDGED") {
                _emergencyStatus.value = EmergencyStatus.ACKNOWLEDGED
            } else {
                _emergencyStatus.value = EmergencyStatus.ACTIVE
            }
        }

        networkService.onEmergencyStatusListener = { _, status, _ ->
            when (status.uppercase()) {
                "RESOLVED", "CANCELLED" -> {
                    coroutineScope.launch {
                        stateMutex.withLock {
                            countdownJob?.cancel()
                            countdownJob = null
                            _countdownRemaining.value = 0
                            clearPersistedCountdown()
                            _emergencyStatus.value = EmergencyStatus.RESOLVED
                            _activeEmergencyEvent.value = null
                            _sosDeliveryStatus.value = "IDLE"
                        }
                    }
                }
                "ACKNOWLEDGED" -> {
                    _emergencyStatus.value = EmergencyStatus.ACKNOWLEDGED
                    _activeEmergencyEvent.value = _activeEmergencyEvent.value?.copy(status = "ACKNOWLEDGED")
                }
                "ACTIVE" -> {
                    _emergencyStatus.value = EmergencyStatus.ACTIVE
                    _activeEmergencyEvent.value = _activeEmergencyEvent.value?.copy(status = "ACTIVE")
                }
            }
        }

        // Recover active countdown if process was restarted during an emergency countdown
        coroutineScope.launch {
            recoverPersistedCountdownIfValid()
        }
    }

    private fun getPrefs(): LocaPreferences? {
        return preferences ?: try { LocaApplication.instance.locaPreferences } catch (_: Exception) { null }
    }

    private fun clearPersistedCountdown() {
        try {
            getPrefs()?.clearActiveCountdown()
        } catch (_: Exception) {}
    }

    private suspend fun recoverPersistedCountdownIfValid() {
        stateMutex.withLock {
            val saved = getPrefs()?.getActiveCountdown() ?: return@withLock
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()

            // Check if deadline passed or device rebooted (elapsedRealtime reset)
            if (nowWall >= saved.deadlineWallClockMillis || saved.deadlineElapsedRealtime > (nowElapsed + 60000L)) {
                Log.w(TAG, "Persisted countdown ${saved.eventId} expired while process was killed or device rebooted. Clearing state.")
                clearPersistedCountdown()
            } else {
                val remainingSec = ((saved.deadlineWallClockMillis - nowWall) / 1000.0).toInt().coerceAtLeast(1)
                Log.i(TAG, "Recovering active countdown for ${saved.eventId} with $remainingSec s remaining")
                startAccidentCountdownLocked(
                    assignedId = saved.eventId,
                    eventLabel = saved.eventTypeLabel,
                    peakAccel = saved.peakAccel,
                    durationSec = remainingSec,
                    event = null
                )
            }
        }
    }

    override suspend fun startAccidentCountdown(
        event: com.loca.app.core.detection.ImpactEvent?,
        durationSec: Int
    ) {
        val assignedId = event?.id ?: "acc-${System.currentTimeMillis()}"
        val eventLabel = event?.eventType?.label ?: "Suspected Accident"
        val peakAccel = event?.peakAcceleration ?: 0f

        stateMutex.withLock {
            startAccidentCountdownLocked(assignedId, eventLabel, peakAccel, durationSec, event)
        }
    }

    private suspend fun startAccidentCountdownLocked(
        assignedId: String,
        eventLabel: String,
        peakAccel: Float,
        durationSec: Int,
        event: com.loca.app.core.detection.ImpactEvent?
    ) {
        // Idempotency: Prevent cancelled or resolved events from restarting
        if (cancelledOrResolvedEventIds.contains(assignedId)) {
            Log.i(TAG, "Event $assignedId was previously cancelled/resolved. Suppressing duplicate countdown.")
            return
        }

        // Prevent restarting an active countdown for the same event ID
        if (_emergencyStatus.value == EmergencyStatus.COUNTDOWN && currentActiveEventId == assignedId) {
            Log.i(TAG, "Countdown already active for $assignedId. Ignoring duplicate trigger.")
            return
        }

        currentActiveEventId = assignedId

        // 1. Atomically create or retrieve unique emergency event
        _emergencyStatus.value = EmergencyStatus.COUNTDOWN
        _sosDeliveryStatus.value = "COUNTDOWN_ACTIVE"
        _activeEmergencyEvent.value = EmergencyEvent(
            id = assignedId,
            type = "ACCIDENT_COUNTDOWN",
            date = "Just now",
            initiatedBy = "Automatic Sensor Monitor",
            status = "COUNTDOWN",
            location = "Locating device..."
        )

        val totalSec = durationSec.coerceIn(5, 60)

        // 2. Start repeating emergency siren immediately
        try {
            LocaApplication.instance.alertAudioPlayer.startEmergencyAlarm(durationSec = totalSec, isTest = false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start emergency alarm: ${e.message}")
        }

        // 3. Start emergency vibration
        try {
            LocaApplication.instance.alertVibrator.vibrateEmergencyAlarm()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to trigger emergency vibration: ${e.message}")
        }

        // 4. Start countdown immediately using configured duration & persist
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        countdownDeadlineElapsedRealtime = nowElapsed + (totalSec * 1000L)
        countdownDeadlineWallClock = nowWall + (totalSec * 1000L)
        _countdownRemaining.value = totalSec

        try {
            getPrefs()?.saveActiveCountdown(
                eventId = assignedId,
                eventTypeLabel = eventLabel,
                peakAccel = peakAccel,
                deadlineElapsedRealtime = countdownDeadlineElapsedRealtime,
                deadlineWallClockMillis = countdownDeadlineWallClock
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist active countdown: ${e.message}")
        }

        val notifMemberName = event?.affectedUserName ?: event?.detectedByUserName
        val notifDeviceName = event?.detectedByDeviceName
        val notifSeverityLabel = event?.severity?.label ?: "High"
        val notifTimeFormatted = event?.detectedAtMillis?.let {
            java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(it))
        }
        val notifLocationText = if (event?.latitude != null && event.longitude != null) {
            String.format(java.util.Locale.US, "%.5f, %.5f", event.latitude, event.longitude)
        } else null
        val notifLocationAccuracy = event?.locationAccuracyM

        // 5. Post high-priority emergency notification with working I'M SAFE and SEND SOS NOW actions
        try {
            com.loca.app.core.notification.LocaNotificationHelper.showEmergencyCountdownNotification(
                context = LocaApplication.instance,
                eventId = assignedId,
                countdownRemainingSec = totalSec,
                eventTypeLabel = eventLabel,
                peakAccelMs2 = peakAccel,
                memberName = notifMemberName,
                deviceName = notifDeviceName,
                severityLabel = notifSeverityLabel,
                eventTimeFormatted = notifTimeFormatted,
                locationText = notifLocationText,
                locationAccuracyM = notifLocationAccuracy
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to display emergency countdown notification: ${e.message}")
        }

        // 6. Request supported full-screen emergency interface over other apps and lock screen
        try {
            com.loca.app.core.notification.LocaNotificationHelper.launchFullScreenCountdownIfPermitted(
                context = LocaApplication.instance,
                eventId = assignedId,
                countdownRemainingSec = totalSec,
                eventTypeLabel = eventLabel,
                peakAccelMs2 = peakAccel
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to request full-screen emergency interface: ${e.message}")
        }

        // Ticking loop for countdown
        countdownJob?.cancel()
        countdownJob = coroutineScope.launch {
            while (isActive && _emergencyStatus.value == EmergencyStatus.COUNTDOWN) {
                val curElapsed = SystemClock.elapsedRealtime()
                val remaining = kotlin.math.max(0, kotlin.math.ceil((countdownDeadlineElapsedRealtime - curElapsed) / 1000.0).toInt())
                _countdownRemaining.value = remaining

                // Update notification text every second
                try {
                    com.loca.app.core.notification.LocaNotificationHelper.showEmergencyCountdownNotification(
                        context = LocaApplication.instance,
                        eventId = assignedId,
                        countdownRemainingSec = remaining,
                        eventTypeLabel = eventLabel,
                        peakAccelMs2 = peakAccel,
                        memberName = notifMemberName,
                        deviceName = notifDeviceName,
                        severityLabel = notifSeverityLabel,
                        eventTimeFormatted = notifTimeFormatted,
                        locationText = notifLocationText,
                        locationAccuracyM = notifLocationAccuracy
                    )
                } catch (_: Exception) {}

                if (remaining <= 0) {
                    // Timer reached 0 without user cancellation -> Escalate SOS!
                    Log.w(TAG, "Emergency countdown reached 0! Escalating automatic SOS to Circle & emergency contacts...")
                    stateMutex.withLock {
                        clearPersistedCountdown()
                        _emergencyStatus.value = EmergencyStatus.ACTIVE
                        try {
                            com.loca.app.core.notification.LocaNotificationHelper.cancelEmergencyAlertNotification(LocaApplication.instance)
                            LocaApplication.instance.alertAudioPlayer.stopEmergencyAlarm()
                            LocaApplication.instance.alertVibrator.cancelVibration()
                        } catch (_: Exception) {}

                        escalateAccidentToEmergency(event, assignedId)
                    }
                    break
                }
                kotlinx.coroutines.delay(250L)
            }
        }
    }

    private suspend fun escalateAccidentToEmergency(event: com.loca.app.core.detection.ImpactEvent?, eventId: String) {
        val app = LocaApplication.instance
        val circleId = networkService.currentCircleId
        val curLoc = app.locationRepository.currentLocation.value

        val locationText = if (curLoc != null && curLoc.latitude != 0.0) {
            "${"%.4f".format(curLoc.latitude)}, ${"%.4f".format(curLoc.longitude)}"
        } else {
            "GPS Location Pending"
        }

        _activeEmergencyEvent.value = EmergencyEvent(
            id = eventId,
            type = "AUTOMATIC_ACCIDENT_SOS",
            date = "Just now",
            initiatedBy = "Automatic Sensor Monitor",
            status = "ACTIVE",
            location = locationText
        )

        _sosDeliveryStatus.value = "SENDING"

        val payload = JSONObject().apply {
            put("circleId", circleId)
            put("accidentId", eventId)
            put("source", "SENSOR_AUTOMATIC")
            put("severity", event?.severity?.name ?: "HIGH")
            put("peakAcceleration", event?.peakAcceleration ?: 0f)
            put("message", "🚨 CRITICAL: Possible accident detected for circle member! No response received during emergency countdown.")
            if (curLoc != null && curLoc.latitude != 0.0) {
                put("latitude", curLoc.latitude)
                put("longitude", curLoc.longitude)
                put("accuracy", curLoc.accuracy)
                put("timestamp", curLoc.timestamp)
            }
        }

        if (circleId.isNotBlank()) {
            try {
                networkService.apiPost("/emergency/sos", payload)
                Log.i(TAG, "Automatic SOS broadcast successfully sent to Circle $circleId")
                _sosDeliveryStatus.value = "DELIVERED"
            } catch (e: Exception) {
                Log.w(TAG, "Failed to broadcast automatic SOS online (offline queue retained): ${e.message}")
                _sosDeliveryStatus.value = "QUEUED_OFFLINE"
                enqueueOfflineSos(circleId, eventId, payload)
            }
        } else {
            _sosDeliveryStatus.value = "QUEUED_OFFLINE"
            enqueueOfflineSos(circleId, eventId, payload)
        }

        // 2. High-priority persistent SOS alert notification
        try {
            com.loca.app.core.notification.LocaNotificationHelper.showEmergencyAlert(
                context = app,
                notificationId = 10098,
                title = "🚨 EMERGENCY SOS BROADCASTED",
                body = "Emergency alert was broadcasted to your Circle. Last reported location: $locationText"
            )
        } catch (_: Exception) {}
    }

    private fun enqueueOfflineSos(circleId: String, eventId: String, payload: JSONObject) {
        try {
            val userId = networkService.currentUserId
            OfflineQueueDbHelper.getInstance(LocaApplication.instance).enqueue(
                userId = userId,
                eventType = "EMERGENCY_SOS",
                payloadJson = payload.toString(),
                idempotencyKey = "sos-$eventId"
            )
            Log.i(TAG, "SOS successfully persisted in OfflineQueueDbHelper with key sos-$eventId")
        } catch (dbEx: Exception) {
            Log.e(TAG, "Failed to enqueue SOS in offline DB: ${dbEx.message}")
        }
    }

    override suspend fun triggerSOS(initiator: String) {
        stateMutex.withLock {
            countdownJob?.cancel()
            countdownJob = null
            _countdownRemaining.value = 0
            clearPersistedCountdown()

            try {
                com.loca.app.core.notification.LocaNotificationHelper.cancelEmergencyAlertNotification(LocaApplication.instance)
                LocaApplication.instance.alertAudioPlayer.stopEmergencyAlarm()
                LocaApplication.instance.alertVibrator.cancelVibration()
            } catch (_: Exception) {}

            val circleId = networkService.currentCircleId
            var assignedId = "sos-${System.currentTimeMillis()}"
            val curLoc = LocaApplication.instance.locationRepository.currentLocation.value

            _emergencyStatus.value = EmergencyStatus.ACTIVE
            _sosDeliveryStatus.value = "SENDING"

            val payload = JSONObject().apply {
                put("circleId", circleId)
                put("message", "Emergency SOS triggered by $initiator")
                if (curLoc != null && curLoc.latitude != 0.0) {
                    put("latitude", curLoc.latitude)
                    put("longitude", curLoc.longitude)
                    put("accuracy", curLoc.accuracy)
                }
            }

            if (circleId.isNotBlank()) {
                try {
                    val res = networkService.apiPost("/emergency/sos", payload)
                    val emObj = res.optJSONObject("emergency") ?: res
                    assignedId = emObj.optString("id", assignedId)
                    _sosDeliveryStatus.value = "DELIVERED"
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to post SOS: ${e.message}")
                    _sosDeliveryStatus.value = "QUEUED_OFFLINE"
                    enqueueOfflineSos(circleId, assignedId, payload)
                }
            } else {
                _sosDeliveryStatus.value = "QUEUED_OFFLINE"
                enqueueOfflineSos(circleId, assignedId, payload)
            }

            _activeEmergencyEvent.value = EmergencyEvent(
                id = assignedId,
                type = "MANUAL_SOS",
                date = "Just now",
                initiatedBy = initiator,
                status = "ACTIVE",
                location = if (curLoc != null) "${"%.4f".format(curLoc.latitude)}, ${"%.4f".format(curLoc.longitude)}" else "Current Location"
            )
        }
    }

    override suspend fun simulateAccident() {
        startAccidentCountdown(durationSec = 10)
    }

    override suspend fun markSafe() {
        stateMutex.withLock {
            countdownJob?.cancel()
            countdownJob = null
            _countdownRemaining.value = 0
            clearPersistedCountdown()

            val eventId = _activeEmergencyEvent.value?.id ?: currentActiveEventId
            if (!eventId.isNullOrBlank()) {
                cancelledOrResolvedEventIds.add(eventId)
                try {
                    networkService.apiPost("/accidents/$eventId/cancel", JSONObject().put("reason", "False alarm - user safe"))
                } catch (_: Exception) {}
            }

            try {
                com.loca.app.core.notification.LocaNotificationHelper.cancelEmergencyAlertNotification(LocaApplication.instance)
                LocaApplication.instance.alertAudioPlayer.stopEmergencyAlarm()
                LocaApplication.instance.alertVibrator.cancelVibration()
            } catch (_: Exception) {}

            _emergencyStatus.value = EmergencyStatus.RESOLVED
            _activeEmergencyEvent.value = null
            _sosDeliveryStatus.value = "IDLE"
            currentActiveEventId = null
        }
    }

    override suspend fun acknowledgeEmergency() {
        val eventId = _activeEmergencyEvent.value?.id
        if (!eventId.isNullOrBlank()) {
            try {
                networkService.apiPost("/emergency/$eventId/acknowledge", JSONObject())
            } catch (_: Exception) {}
        }
        _emergencyStatus.value = EmergencyStatus.ACKNOWLEDGED
        _activeEmergencyEvent.value = _activeEmergencyEvent.value?.copy(status = "ACKNOWLEDGED")
    }

    override suspend fun resolveEmergency() {
        stateMutex.withLock {
            countdownJob?.cancel()
            countdownJob = null
            _countdownRemaining.value = 0
            clearPersistedCountdown()

            val eventId = _activeEmergencyEvent.value?.id ?: currentActiveEventId
            if (!eventId.isNullOrBlank()) {
                cancelledOrResolvedEventIds.add(eventId)
                try {
                    networkService.apiPost("/emergency/$eventId/resolve", JSONObject())
                } catch (_: Exception) {}
            }
            try {
                com.loca.app.core.notification.LocaNotificationHelper.cancelEmergencyAlertNotification(LocaApplication.instance)
                LocaApplication.instance.alertAudioPlayer.stopEmergencyAlarm()
                LocaApplication.instance.alertVibrator.cancelVibration()
            } catch (_: Exception) {}

            _emergencyStatus.value = EmergencyStatus.RESOLVED
            _activeEmergencyEvent.value = null
            _sosDeliveryStatus.value = "IDLE"
            currentActiveEventId = null
        }
    }

    override fun clear() {
        coroutineScope.launch {
            stateMutex.withLock {
                countdownJob?.cancel()
                countdownJob = null
                clearPersistedCountdown()
                _emergencyStatus.value = EmergencyStatus.RESOLVED
                _activeEmergencyEvent.value = null
                _countdownRemaining.value = 0
                _sosDeliveryStatus.value = "IDLE"
                currentActiveEventId = null
            }
        }
    }
}

class RealNotificationRepository(
    private val networkService: LocaNetworkService,
    private val coroutineScope: CoroutineScope? = null
) : NotificationRepository {
    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    override val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    init {
        networkService.onNotificationListener = { notifObj ->
            val item = parseNotification(notifObj)
            val updated = listOf(item) + _notifications.value.filter { it.id != item.id && (item.eventId.isNullOrBlank() || it.eventId != item.eventId) }
            _notifications.value = sortNotifications(updated)
        }
    }

    private fun sortNotifications(list: List<NotificationItem>): List<NotificationItem> {
        return list.sortedWith(
            compareByDescending<NotificationItem> { it.priority == NotificationPriority.CRITICAL && it.unread }
                .thenBy { it.priority.ordinal }
                .thenByDescending { it.createdAtMillis }
                .thenByDescending { it.id }
        )
    }

    private fun parseNotification(nObj: JSONObject): NotificationItem {
        val rawType = nObj.optString("type", "general").trim()
        val typeLower = rawType.lowercase()

        val category = when {
            typeLower.contains("emergency") || typeLower.contains("sos") -> NotificationCategory.EMERGENCY
            typeLower.contains("accident") || typeLower.contains("impact") || typeLower.contains("fall") || typeLower.contains("drop") -> NotificationCategory.IMPACT
            typeLower.contains("place") || typeLower.contains("geofence") || typeLower.contains("trip") || typeLower.contains("driving") -> NotificationCategory.LOCATION_TRIP
            typeLower.contains("member") || typeLower.contains("battery") || typeLower.contains("circle") || typeLower.contains("join") -> NotificationCategory.MEMBER_ACTIVITY
            else -> NotificationCategory.SYSTEM
        }

        val priority = when (category) {
            NotificationCategory.EMERGENCY -> NotificationPriority.CRITICAL
            NotificationCategory.IMPACT -> NotificationPriority.HIGH
            NotificationCategory.LOCATION_TRIP -> NotificationPriority.NORMAL
            NotificationCategory.MEMBER_ACTIVITY -> NotificationPriority.NORMAL
            NotificationCategory.SYSTEM -> NotificationPriority.LOW
            NotificationCategory.ALL -> NotificationPriority.NORMAL
        }

        val createdAtRaw = nObj.optString("createdAt", nObj.optString("timestamp", ""))
        val createdAtMillis = runCatching {
            if (createdAtRaw.toLongOrNull() != null) {
                val t = createdAtRaw.toLong()
                if (t < 100_000_000_000L) t * 1000L else t
            } else if (createdAtRaw.isNotBlank()) {
                java.time.Instant.parse(createdAtRaw).toEpochMilli()
            } else System.currentTimeMillis()
        }.getOrDefault(System.currentTimeMillis())

        val timeFormatted = runCatching {
            val date = java.util.Date(createdAtMillis)
            val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
            sdf.format(date)
        }.getOrDefault("Just now")

        val targetDest = when (category) {
            NotificationCategory.EMERGENCY -> "safety"
            NotificationCategory.IMPACT -> "safety"
            NotificationCategory.LOCATION_TRIP -> if (typeLower.contains("trip")) "driving" else "places"
            NotificationCategory.MEMBER_ACTIVITY -> "members"
            else -> "home"
        }

        val metadataObj = nObj.optJSONObject("metadata")
        val metaMap = mutableMapOf<String, Any?>()
        if (metadataObj != null) {
            val keys = metadataObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                metaMap[k] = metadataObj.opt(k)
            }
        }

        return NotificationItem(
            id = nObj.optString("id", java.util.UUID.randomUUID().toString()),
            title = nObj.optString("title", "Notification"),
            description = nObj.optString("body", nObj.optString("description", "")),
            time = timeFormatted,
            type = rawType,
            unread = !nObj.optBoolean("isRead", false),
            targetDestination = targetDest,
            category = category,
            priority = priority,
            circleId = nObj.optString("circleId").takeIf { it.isNotBlank() },
            actorUserId = nObj.optString("userId").takeIf { it.isNotBlank() },
            actorUserName = nObj.optString("userName").takeIf { it.isNotBlank() },
            affectedUserId = nObj.optString("affectedUserId").takeIf { it.isNotBlank() },
            affectedUserName = nObj.optString("affectedUserName").takeIf { it.isNotBlank() },
            deviceId = nObj.optString("deviceId").takeIf { it.isNotBlank() },
            deviceName = nObj.optString("deviceName").takeIf { it.isNotBlank() },
            eventId = nObj.optString("entityId", nObj.optString("eventId")).takeIf { it.isNotBlank() },
            createdAtMillis = createdAtMillis,
            readAtMillis = if (nObj.has("readAt") && !nObj.isNull("readAt")) createdAtMillis else null,
            deliveryStatus = nObj.optString("deliveryStatus", "DELIVERED"),
            metadata = metaMap
        )
    }

    override suspend fun refreshNotifications() {
        try {
            val res = networkService.apiGet("/notifications")
            val arr = res.optJSONArray("notifications") ?: org.json.JSONArray()
            val list = mutableListOf<NotificationItem>()
            for (i in 0 until arr.length()) {
                list.add(parseNotification(arr.getJSONObject(i)))
            }
            _notifications.value = sortNotifications(list)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh notifications: ${e.message}")
        }
    }

    override suspend fun markAllAsRead() {
        _notifications.value = _notifications.value.map { it.copy(unread = false) }
        try {
            networkService.apiPatch("/notifications/read-all", JSONObject())
        } catch (_: Exception) {}
    }

    override suspend fun markAsRead(id: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == id) it.copy(unread = false) else it
        }
        try {
            networkService.apiPatch("/notifications/$id/read", JSONObject())
        } catch (_: Exception) {}
    }

    override suspend fun dismissNotification(id: String) {
        // Preserve active unresolved SOS events even if ordinary notifications are dismissed
        _notifications.value = _notifications.value.filterNot {
            it.id == id && !(it.priority == NotificationPriority.CRITICAL && it.unread)
        }
        try {
            networkService.apiDelete("/notifications/$id")
        } catch (_: Exception) {}
    }

    override fun clear() {
        // Clear ordinary notifications, preserve active critical emergencies
        _notifications.value = _notifications.value.filter { it.priority == NotificationPriority.CRITICAL && it.unread }
    }
}
