package com.loca.app.data.network

import android.content.Context
import android.util.Log
import com.loca.app.LocaApplication
import com.loca.app.core.location.LocaLocationService
import com.loca.app.data.model.ActivityState
import com.loca.app.data.model.LocationState
import com.loca.app.data.model.Member
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class LocaNetworkService(
    private val coroutineScope: CoroutineScope,
    var tokenProvider: (() -> String?)? = null,
    var refreshTokenProvider: (() -> String?)? = null,
    var onTokenRefreshed: ((accessToken: String, refreshToken: String) -> Unit)? = null,
    var onAuthExpired: ((reason: String) -> Unit)? = null
) {
    companion object {
        private const val TAG = "LocaNetworkService"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val refreshMutex = Mutex()

    private val _serverConnectionState = kotlinx.coroutines.flow.MutableStateFlow(com.loca.app.data.model.ServerConnectionState.DISCONNECTED)
    val serverConnectionState: kotlinx.coroutines.flow.StateFlow<com.loca.app.data.model.ServerConnectionState> = _serverConnectionState.asStateFlow()

    @Volatile
    var lastServerContactTimestamp: Long = 0L
        private set

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    var isConnected = false
        private set

    @Volatile
    private var isConnecting = false

    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var stabilityJob: Job? = null

    private var currentBackoffMs = 1000L
    private val MAX_BACKOFF_MS = 30000L
    private val HEARTBEAT_INTERVAL_MS = 25000L

    @Volatile
    var currentCircleId: String = ""
        private set

    @Volatile
    var currentUserId: String = ""
        private set

    @Volatile
    var authToken: String? = null
        private set

    var onLocationUpdateListener: ((memberId: String, lat: Double, lng: Double, accuracy: Float?, speed: Int?, bearing: Float?, battery: Int?, activity: ActivityState?, timestamp: Long) -> Unit)? = null
    var onCircleMembersSyncListener: ((circleId: String, members: List<Member>) -> Unit)? = null
    var onMemberPresenceListener: ((memberId: String, online: Boolean, onlineState: String, presenceTimestamp: Long) -> Unit)? = null
    var onReconnectedListener: (() -> Unit)? = null
    var onCircleUpdateListener: ((circleId: String, eventType: String, data: JSONObject) -> Unit)? = null
    var onPlaceUpdateListener: ((circleId: String, action: String, placeData: JSONObject) -> Unit)? = null
    var onGeofenceEventListener: ((circleId: String, eventType: String, data: JSONObject) -> Unit)? = null
    var onTripUpdateListener: ((circleId: String, eventType: String, tripData: JSONObject) -> Unit)? = null
    var onDrivingEventListener: ((circleId: String, eventData: JSONObject) -> Unit)? = null
    var onEmergencyAlertListener: ((circleId: String, alertType: String, data: JSONObject) -> Unit)? = null
    var onEmergencyStatusListener: ((circleId: String, status: String, emergencyId: String) -> Unit)? = null
    var onNotificationListener: ((data: JSONObject) -> Unit)? = null
    var onMemberProfileUpdatedListener: ((memberData: JSONObject) -> Unit)? = null
    var onTimelineEventListener: ((data: JSONObject) -> Unit)? = null

    init {
        coroutineScope.launch(Dispatchers.IO) {
            probeReachableHost()
        }
    }

    suspend fun probeReachableHost() {
        if (NetworkConfig.isCloud) {
            try {
                val testUrl = "${NetworkConfig.CLOUD_BASE_URL.trimEnd('/')}/health"
                val request = Request.Builder().url(testUrl).build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    Log.i(TAG, "Reachable cloud backend verified at: ${NetworkConfig.CLOUD_BASE_URL}")
                }
                response.close()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud backend ping note: ${e.message}")
            }
            return
        }

        for (host in NetworkConfig.CANDIDATE_HOSTS) {
            try {
                val testUrl = "http://$host:${NetworkConfig.PORT}/health"
                val request = Request.Builder().url(testUrl).build()
                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    NetworkConfig.activeHost = host
                    Log.i(TAG, "Reachable backend found at: $host")
                    response.close()
                    return
                }
                response.close()
            } catch (_: Exception) {
                // Try next candidate
            }
        }
        Log.w(TAG, "Using default host: ${NetworkConfig.activeHost}")
    }

    fun setAuth(userId: String?, token: String?) {
        val wasAuthenticated = !authToken.isNullOrBlank()
        val isNowAuthenticated = !token.isNullOrBlank()

        currentUserId = userId ?: ""
        authToken = token

        if (isNowAuthenticated) {
            coroutineScope.launch(Dispatchers.IO) {
                probeReachableHost()
                connectWebSocket()
            }
        } else if (wasAuthenticated) {
            disconnectWebSocket()
            currentCircleId = ""
        }
    }

    @Synchronized
    fun connectWebSocket() {
        val token = authToken ?: tokenProvider?.invoke()
        if (token.isNullOrBlank()) {
            Log.d(TAG, "Cannot connect WebSocket: User is not authenticated")
            _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.DISCONNECTED
            return
        }

        // Single connection manager guard: avoid duplicate sockets and reconnection flapping
        if (isConnected || isConnecting) {
            Log.d(TAG, "WebSocket is already connected or actively connecting. Skipping duplicate request.")
            return
        }

        isConnecting = true
        _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.RECONNECTING

        try {
            webSocket?.cancel()
        } catch (_: Exception) {}
        webSocket = null

        val url = "${NetworkConfig.wsUrl}/ws?token=$token"
        Log.i(TAG, "Connecting managed WebSocket to: $url")

        val request = Request.Builder()
            .url(url)
            .build()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (ws !== webSocket) {
                    Log.d(TAG, "Ignoring onOpen from obsolete WebSocket instance")
                    try { ws.close(1000, "Obsolete socket") } catch (_: Exception) {}
                    return
                }
                reconnectJob?.cancel()
                reconnectJob = null
                Log.i(TAG, "WebSocket Connected successfully to Loca backend")
                isConnected = true
                isConnecting = false
                _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.CONNECTED
                lastServerContactTimestamp = System.currentTimeMillis()

                // Stable connection timer: if connection persists 30s, reset backoff delay
                stabilityJob?.cancel()
                stabilityJob = coroutineScope.launch(Dispatchers.IO) {
                    delay(30000L)
                    if (isConnected) {
                        currentBackoffMs = 1000L
                        Log.d(TAG, "WebSocket connection stable. Backoff delay reset to 1000ms.")
                    }
                }

                // Start active application-level heartbeat
                startHeartbeat(ws)

                if (currentCircleId.isNotBlank()) {
                    subscribeToCircle(currentCircleId)
                }
                syncOfflineQueue(LocaApplication.instance.applicationContext)
                coroutineScope.launch(Dispatchers.Main) {
                    onReconnectedListener?.invoke()
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (ws !== webSocket) return
                lastServerContactTimestamp = System.currentTimeMillis()
                handleIncomingMessage(text)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (ws !== webSocket) {
                    Log.d(TAG, "Ignoring onFailure from obsolete WebSocket instance")
                    return
                }
                Log.w(TAG, "WebSocket connection failed: ${t.message} (HTTP ${response?.code})")
                isConnected = false
                isConnecting = false
                stopHeartbeat()
                stabilityJob?.cancel()

                if (response?.code == 401) {
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.DISCONNECTED
                    handleWebSocketAuthFailure()
                } else {
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.RECONNECTING
                    scheduleReconnect()
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (ws !== webSocket) {
                    Log.d(TAG, "Ignoring onClosed from obsolete WebSocket instance")
                    return
                }
                Log.i(TAG, "WebSocket closed ($code: $reason)")
                isConnected = false
                isConnecting = false
                stopHeartbeat()
                stabilityJob?.cancel()

                if (code == 4401 || reason.contains("Unauthorized", ignoreCase = true)) {
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.DISCONNECTED
                    handleWebSocketAuthFailure()
                } else if (!authToken.isNullOrBlank() || tokenProvider?.invoke() != null) {
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.RECONNECTING
                    scheduleReconnect()
                } else {
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.DISCONNECTED
                }
            }
        })
    }

    private fun handleWebSocketAuthFailure() {
        coroutineScope.launch(Dispatchers.IO) {
            val rToken = refreshTokenProvider?.invoke()
            if (!rToken.isNullOrBlank()) {
                val refreshed = performTokenRefresh(rToken)
                if (refreshed != null) {
                    val (newAccess, newRefresh) = refreshed
                    authToken = newAccess
                    onTokenRefreshed?.invoke(newAccess, newRefresh)
                    connectWebSocket()
                    return@launch
                }
            }
            withContext(Dispatchers.Main) {
                onAuthExpired?.invoke("WebSocket authentication failed. Please log in again.")
            }
        }
    }

    fun disconnectWebSocket() {
        reconnectJob?.cancel()
        reconnectJob = null
        stopHeartbeat()
        stabilityJob?.cancel()
        stabilityJob = null
        isConnecting = false
        isConnected = false
        _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.DISCONNECTED

        try {
            webSocket?.close(1000, "Client disconnect / logout")
        } catch (_: Exception) {}
        webSocket = null
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        val token = authToken ?: tokenProvider?.invoke()
        if (token.isNullOrBlank()) return

        val jitter = kotlin.random.Random.nextLong(0, 1000)
        val delayMs = currentBackoffMs + jitter
        currentBackoffMs = (currentBackoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)

        Log.d(TAG, "Scheduling WebSocket reconnect in ${delayMs}ms (next backoff: ${currentBackoffMs}ms)")

        reconnectJob = coroutineScope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (!isConnected && !isConnecting && (!authToken.isNullOrBlank() || tokenProvider?.invoke() != null)) {
                connectWebSocket()
            }
        }
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = coroutineScope.launch(Dispatchers.IO) {
            while (isActive && isConnected) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (!isConnected) break
                val pingMsg = JSONObject().apply {
                    put("type", "PING")
                    if (currentCircleId.isNotBlank()) put("circleId", currentCircleId)
                    put("timestamp", System.currentTimeMillis())
                }.toString()
                val sent = try { ws.send(pingMsg) } catch (_: Exception) { false }
                if (!sent) {
                    Log.w(TAG, "Failed to send heartbeat ping; socket dead.")
                    ws.cancel()
                    isConnected = false
                    _serverConnectionState.value = com.loca.app.data.model.ServerConnectionState.RECONNECTING
                    scheduleReconnect()
                    break
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun handleIncomingMessage(text: String) {
        try {
            val json = JSONObject(text)
            when (json.optString("type")) {
                "ERROR" -> {
                    Log.w(TAG, "WebSocket ERROR received: code=${json.optString("code")}, message=${json.optString("message")}")
                    if (json.optString("code") == "UNAUTHORIZED") {
                        handleWebSocketAuthFailure()
                    }
                }

                "LOCATION_ACK" -> {
                    val ackCircleId = json.optString("circleId")
                    val ackTs = json.optLong("timestamp", System.currentTimeMillis())
                    val prevConfirmed = LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp
                    val now = System.currentTimeMillis()
                    val elapsedMs = if (prevConfirmed > 0L) now - prevConfirmed else -1L

                    LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp = now
                    LocaApplication.instance.locaPreferences.lastTrackingError = ""
                    LocaLocationService.recordSuccessfulUpload(now)

                    Log.d(
                        TAG,
                        "Server-confirmed upload SUCCESS (WS ACK): elapsedMs=$elapsedMs, circleId=$ackCircleId, timestamp=$ackTs"
                    )
                }

                "LOCATION_UPDATE" -> {
                    val memberId = json.optString("memberId")
                    if (memberId.isNotEmpty() && json.has("latitude") && json.has("longitude")) {
                        val lat = json.getDouble("latitude")
                        val lng = json.getDouble("longitude")
                        val accuracy = if (json.has("accuracy") && !json.isNull("accuracy")) json.getDouble("accuracy").toFloat() else null
                        val speed = if (json.has("speed") && !json.isNull("speed")) json.getInt("speed") else null
                        val bearing = if (json.has("bearing") && !json.isNull("bearing")) json.getDouble("bearing").toFloat() else null
                        val battery = if (json.has("battery") && !json.isNull("battery")) json.getInt("battery") else null
                        val activityStr = json.optString("activity", "UNKNOWN").uppercase()
                        val activity = runCatching { ActivityState.valueOf(activityStr) }.getOrDefault(ActivityState.UNKNOWN)
                        val timestamp = json.optLong("timestamp", System.currentTimeMillis())

                        coroutineScope.launch(Dispatchers.Main) {
                            onLocationUpdateListener?.invoke(memberId, lat, lng, accuracy, speed, bearing, battery, activity, timestamp)
                        }
                    }
                }

                "MEMBER_PRESENCE" -> {
                    val memberId = json.optString("memberId")
                    val online = json.optBoolean("online", true)
                    val onlineState = json.optString("onlineState", "LIVE")
                    val presTs = if (json.has("presenceTimestamp") && !json.isNull("presenceTimestamp")) {
                        val p = json.optLong("presenceTimestamp")
                        if (p > 0L) (if (p < 100_000_000_000L) p * 1000L else p) else System.currentTimeMillis()
                    } else if (json.has("timestamp") && !json.isNull("timestamp")) {
                        val t = json.optLong("timestamp")
                        if (t > 0L) (if (t < 100_000_000_000L) t * 1000L else t) else System.currentTimeMillis()
                    } else {
                        val lastUp = json.optString("lastUpdated")
                        if (lastUp.isNotBlank()) {
                            runCatching { java.time.Instant.parse(lastUp).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
                        } else System.currentTimeMillis()
                    }
                    if (memberId.isNotBlank()) {
                        coroutineScope.launch(Dispatchers.Main) {
                            onMemberPresenceListener?.invoke(memberId, online, onlineState, presTs)
                        }
                    }
                }

                "CIRCLE_MEMBERS_SYNC" -> {
                    val circleId = json.optString("circleId", currentCircleId)
                    val membersArray = json.optJSONArray("members")
                    if (membersArray != null) {
                        val parsedMembers = mutableListOf<Member>()
                        val nowMs = System.currentTimeMillis()
                        val staleThresholdMs = 5 * 60 * 1000L

                        for (i in 0 until membersArray.length()) {
                            val mObj = membersArray.getJSONObject(i)
                            val mId = mObj.optString("id", mObj.optString("userId"))
                            val hasLat = mObj.has("latitude") && !mObj.isNull("latitude")
                            val hasLng = mObj.has("longitude") && !mObj.isNull("longitude")
                            val lat = if (hasLat) mObj.getDouble("latitude") else null
                            val lng = if (hasLng) mObj.getDouble("longitude") else null
                            val isUser = mId == currentUserId

                            val rawGpsTs = if (mObj.has("timestamp") && !mObj.isNull("timestamp")) {
                                val tVal = mObj.optLong("timestamp")
                                if (tVal > 0L) {
                                    if (tVal < 100_000_000_000L) tVal * 1000L else tVal
                                } else {
                                    val tsStr = mObj.optString("timestamp")
                                    if (tsStr.isNotBlank()) {
                                        runCatching { java.time.Instant.parse(tsStr).toEpochMilli() }.getOrNull()
                                    } else null
                                }
                            } else null

                            val rawPresTs = if (mObj.has("presenceTimestamp") && !mObj.isNull("presenceTimestamp")) {
                                val pVal = mObj.optLong("presenceTimestamp")
                                if (pVal > 0L) {
                                    if (pVal < 100_000_000_000L) pVal * 1000L else pVal
                                } else null
                            } else {
                                val lastUp = mObj.optString("lastUpdated")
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

                            val activityStr = mObj.optString("activity", "UNKNOWN").uppercase()
                            val activity = runCatching { ActivityState.valueOf(activityStr) }.getOrDefault(ActivityState.UNKNOWN)
                            val phone = mObj.optString("phone").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: ""
                            val email = mObj.optString("email").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: ""
                            val role = mObj.optString("role", "MEMBER")
                            val avatarUrl = mObj.optString("avatarUrl").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

                            parsedMembers.add(
                                Member(
                                    id = mId,
                                    name = mObj.optString("name", "Member"),
                                    initials = mObj.optString("initials", mObj.optString("name", "M").take(2).uppercase()),
                                    phone = phone,
                                    email = email,
                                    role = role,
                                    avatarUrl = avatarUrl,
                                    latitude = lat,
                                    longitude = lng,
                                    battery = mObj.optInt("battery", 100),
                                    batteryCharging = mObj.optBoolean("batteryCharging", false),
                                    online = mObj.optBoolean("online", false) ||
                                        mObj.optString("onlineState", "").equals("LIVE", ignoreCase = true) ||
                                        (isUser && isConnected),
                                    activity = activity,
                                    speedKmh = mObj.optInt("speed", 0),
                                    lastUpdatedText = timeAgoText,
                                    address = mObj.optString("address", ""),
                                    isCurrentUser = isUser,
                                    locationState = locState,
                                    accuracy = if (mObj.has("accuracy") && !mObj.isNull("accuracy")) mObj.getDouble("accuracy").toFloat() else null,
                                    bearing = if (mObj.has("bearing") && !mObj.isNull("bearing")) mObj.getDouble("bearing").toFloat() else null,
                                    timestamp = rawGpsTs,
                                    presenceTimestamp = rawPresTs
                                )
                            )
                        }

                        coroutineScope.launch(Dispatchers.Main) {
                            onCircleMembersSyncListener?.invoke(circleId, parsedMembers)
                        }
                    }
                }

                "CIRCLE_UPDATED", "CIRCLE_CREATED", "CIRCLE_DELETED", "MEMBER_JOIN_REQUESTED",
                "MEMBER_JOIN_APPROVED", "MEMBER_JOIN_REJECTED", "MEMBER_ADDED", "MEMBER_REMOVED", "INVITATION_UPDATED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val eventType = json.optString("type")
                    coroutineScope.launch(Dispatchers.Main) {
                        onCircleUpdateListener?.invoke(cId, eventType, json)
                    }
                }

                "PLACE_UPDATED", "PLACE_CREATED", "PLACE_DELETED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val action = json.optString("action", json.optString("type"))
                    coroutineScope.launch(Dispatchers.Main) {
                        onPlaceUpdateListener?.invoke(cId, action, json)
                    }
                }

                "PLACE_ALERT", "GEOFENCE_ENTERED", "GEOFENCE_EXITED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val eventType = json.optString("event", json.optString("type"))
                    coroutineScope.launch(Dispatchers.Main) {
                        onGeofenceEventListener?.invoke(cId, eventType, json)
                    }
                }

                "TRIP_UPDATE", "TRIP_UPDATED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val eventType = json.optString("event", "UPDATE")
                    val tripObj = json.optJSONObject("trip") ?: json
                    coroutineScope.launch(Dispatchers.Main) {
                        onTripUpdateListener?.invoke(cId, eventType, tripObj)
                    }
                }

                "DRIVING_EVENT", "DRIVING_EVENT_CREATED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val eventObj = json.optJSONObject("event") ?: json
                    coroutineScope.launch(Dispatchers.Main) {
                        onDrivingEventListener?.invoke(cId, eventObj)
                    }
                }

                "ACCIDENT_DETECTED", "ACCIDENT_ACTIVATED", "ACCIDENT_CANCELLED", "ACCIDENT_EVENT_UPDATED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val type = json.optString("type")
                    val status = json.optString("status", type)
                    val accidentId = json.optString("accidentId", "")
                    coroutineScope.launch(Dispatchers.Main) {
                        onEmergencyAlertListener?.invoke(cId, type, json)
                        if (type == "ACCIDENT_CANCELLED" || status == "CANCELLED") {
                            onEmergencyStatusListener?.invoke(cId, "CANCELLED", accidentId)
                        } else if (type == "ACCIDENT_ACTIVATED" || status == "ACTIVE") {
                            onEmergencyStatusListener?.invoke(cId, "ACTIVE", accidentId)
                        }
                    }
                }

                "EMERGENCY_ALERT", "EMERGENCY_SOS", "SOS_CREATED", "IMPACT_ALERT" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val type = json.optString("type")
                    val alertType = json.optString("eventType", json.optString("event", "MANUAL_SOS"))
                    if (type == "IMPACT_ALERT") {
                        runCatching {
                            com.loca.app.core.notification.LocaNotificationHelper.showGeneralAlert(
                                context = LocaApplication.instance,
                                notificationId = (System.currentTimeMillis() % 100000).toInt() + 3000,
                                title = "Family Impact Alert",
                                body = json.optString("message", "A family member's device detected an impact.")
                            )
                        }
                    }
                    coroutineScope.launch(Dispatchers.Main) {
                        onEmergencyAlertListener?.invoke(cId, alertType, json)
                        if (type != "IMPACT_ALERT") {
                            onEmergencyStatusListener?.invoke(cId, "ACTIVE", json.optString("emergencyId", ""))
                        }
                    }
                }

                "EMERGENCY_STATUS_UPDATED", "EMERGENCY_RESOLVED" -> {
                    val cId = json.optString("circleId", currentCircleId)
                    val status = json.optString("status", "RESOLVED")
                    val emergencyId = json.optString("emergencyId", "")
                    coroutineScope.launch(Dispatchers.Main) {
                        onEmergencyStatusListener?.invoke(cId, status, emergencyId)
                    }
                }

                "NOTIFICATION_CREATED" -> {
                    val notifObj = json.optJSONObject("notification") ?: json
                    coroutineScope.launch(Dispatchers.Main) {
                        onNotificationListener?.invoke(notifObj)
                    }
                }

                "MEMBER_PROFILE_UPDATED" -> {
                    val memberObj = json.optJSONObject("member") ?: json
                    coroutineScope.launch(Dispatchers.Main) {
                        onMemberProfileUpdatedListener?.invoke(memberObj)
                    }
                }

                "PONG", "HEARTBEAT_ACK" -> {
                    lastServerContactTimestamp = System.currentTimeMillis()
                    Log.v(TAG, "Heartbeat PONG received from server")
                }

                "TIMELINE_EVENT" -> {
                    val eventObj = json.optJSONObject("event") ?: json
                    coroutineScope.launch(Dispatchers.Main) {
                        onTimelineEventListener?.invoke(eventObj)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing incoming WebSocket message: ${e.message}")
        }
    }

    fun subscribeToCircle(circleId: String) {
        if (circleId.isBlank()) return
        currentCircleId = circleId
        val payload = JSONObject().apply {
            put("type", "SUBSCRIBE_CIRCLE")
            put("circleId", circleId)
        }
        val sent = webSocket?.send(payload.toString()) ?: false
        if (!sent) {
            Log.d(TAG, "Queued subscribeToCircle for $circleId")
        }
    }

    fun unsubscribeFromCircle(circleId: String) {
        if (circleId.isBlank()) return
        val payload = JSONObject().apply {
            put("type", "UNSUBSCRIBE_CIRCLE")
            put("circleId", circleId)
        }
        webSocket?.send(payload.toString())
    }

    fun sendRealLocationUpdate(
        latitude: Double,
        longitude: Double,
        accuracy: Float? = null,
        speedKmh: Int? = null,
        bearing: Float? = null,
        battery: Int? = null,
        activity: String = "STATIONARY",
        circleId: String = currentCircleId
    ) {
        val token = authToken ?: tokenProvider?.invoke()
        if (token.isNullOrBlank()) {
            Log.w(TAG, "sendRealLocationUpdate aborted: User is not authenticated (missing authToken)")
            return
        }
        if (circleId.isBlank()) {
            Log.w(TAG, "sendRealLocationUpdate aborted: No active circle selected (missing circleId)")
            return
        }

        val timestamp = System.currentTimeMillis()

        // 1. Authoritative primary transport: WebSocket if actively connected
        val wsConnected = isConnected && webSocket != null
        var sentOverWs = false

        if (wsConnected) {
            val wsPayload = JSONObject().apply {
                put("type", "LOCATION_UPDATE")
                put("circleId", circleId)
                put("memberId", currentUserId)
                put("latitude", latitude)
                put("longitude", longitude)
                put("accuracy", accuracy?.toDouble())
                put("speed", speedKmh ?: 0)
                put("bearing", bearing?.toDouble())
                put("battery", battery ?: 100)
                put("activity", activity)
                put("timestamp", timestamp)
            }
            try {
                sentOverWs = webSocket?.send(wsPayload.toString()) ?: false
            } catch (e: Exception) {
                Log.w(TAG, "WebSocket send failed: ${e.message}; will fallback to HTTP")
                sentOverWs = false
            }
            Log.d(TAG, "WebSocket send: enqueued=$sentOverWs, isConnected=$wsConnected, state=${_serverConnectionState.value}")
        }

        // If successfully enqueued over WebSocket, do NOT send duplicate HTTP request
        if (sentOverWs) {
            return
        }

        // 2. Reliable fallback transport: HTTP REST endpoint
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val httpPayload = JSONObject().apply {
                    put("circleId", circleId)
                    put("latitude", latitude)
                    put("longitude", longitude)
                    put("accuracy", accuracy?.toDouble())
                    put("speed", speedKmh ?: 0)
                    put("bearing", bearing?.toDouble())
                    put("battery", battery ?: 100)
                    put("activity", activity)
                    put("timestamp", timestamp)
                }

                val body = httpPayload.toString().toRequestBody(JSON_MEDIA_TYPE)
                val request = Request.Builder()
                    .url("${NetworkConfig.httpBaseUrl}/locations/update")
                    .header("Authorization", "Bearer $token")
                    .post(body)
                    .build()

                val response = httpClient.newCall(request).execute()
                val isSuccess = response.isSuccessful
                val responseCode = response.code
                response.close()

                Log.d(TAG, "HTTP response status: code=$responseCode, isSuccess=$isSuccess, lat=$latitude, lng=$longitude")

                if (isSuccess) {
                    val prevConfirmed = LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp
                    val now = System.currentTimeMillis()
                    val elapsedMs = if (prevConfirmed > 0L) now - prevConfirmed else -1L

                    LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp = now
                    LocaApplication.instance.locaPreferences.lastTrackingError = ""
                    LocaLocationService.recordSuccessfulUpload(now)

                    Log.d(
                        TAG,
                        "Server-confirmed upload SUCCESS (HTTP): elapsedMs=$elapsedMs, code=$responseCode, lat=$latitude, lng=$longitude"
                    )
                } else {
                    LocaApplication.instance.locaPreferences.lastTrackingError = "HTTP Upload status: $responseCode"
                    Log.w(
                        TAG,
                        "Server-confirmed upload FAILED (HTTP): code=$responseCode, lat=$latitude, lng=$longitude"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "HTTP upload network error: ${e.message}, lat=$latitude, lng=$longitude")
                LocaApplication.instance.locaPreferences.lastTrackingError = e.message ?: "Network error"
            }
        }
    }

    /**
     * Refreshes presence / last-seen status on backend for stationary devices
     * without fabricating coordinates or faking movement.
     */
    fun sendPresenceHeartbeat(circleId: String, batteryPct: Int? = null) {
        val token = authToken ?: tokenProvider?.invoke()
        if (token.isNullOrBlank() || circleId.isBlank()) return

        if (isConnected && webSocket != null) {
            val pingMsg = JSONObject().apply {
                put("type", "HEARTBEAT")
                put("circleId", circleId)
                if (batteryPct != null) put("battery", batteryPct)
                put("timestamp", System.currentTimeMillis())
            }.toString()
            val sent = try { webSocket?.send(pingMsg) ?: false } catch (_: Exception) { false }
            if (sent) {
                Log.d(TAG, "Stationary presence heartbeat sent via WebSocket (circle: $circleId)")
                return
            }
        }

        coroutineScope.launch(Dispatchers.IO) {
            try {
                val bodyJson = JSONObject().apply {
                    put("circleId", circleId)
                    if (batteryPct != null) put("battery", batteryPct)
                }
                val body = bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE)
                val request = Request.Builder()
                    .url("${NetworkConfig.httpBaseUrl}/locations/heartbeat")
                    .header("Authorization", "Bearer $token")
                    .post(body)
                    .build()
                val response = httpClient.newCall(request).execute()
                val success = response.isSuccessful
                response.close()
                Log.d(TAG, "Stationary presence heartbeat sent via HTTP REST (success: $success)")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send stationary presence heartbeat via REST: ${e.message}")
            }
        }
    }

    fun sendCheckIn(circleId: String, latitude: Double, longitude: Double, address: String = "") {
        val token = authToken ?: tokenProvider?.invoke() ?: return
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("circleId", circleId)
                    put("latitude", latitude)
                    put("longitude", longitude)
                    put("accuracy", 5.0)
                    put("speed", 0.0)
                    put("battery", 100)
                    put("motionState", "STATIONARY")
                    put("onlineState", "LIVE")
                    put("address", address)
                }
                val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
                val request = Request.Builder()
                    .url("${NetworkConfig.httpBaseUrl}/locations/update")
                    .header("Authorization", "Bearer $token")
                    .post(body)
                    .build()

                val resp = httpClient.newCall(request).execute()
                if (resp.isSuccessful) {
                    val now = System.currentTimeMillis()
                    LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp = now
                    LocaApplication.instance.locaPreferences.lastTrackingError = ""
                }
                resp.close()
            } catch (e: Exception) {
                Log.w(TAG, "Check-in failed: ${e.message}")
            }
        }
    }

    /**
     * Phase 5 & 20: Batch synchronizes pending offline events with the backend.
     * Uses idempotent server ingestion and preserves queue ordering.
     */
    fun syncOfflineQueue(context: Context) {
        val userId = currentUserId
        val token = authToken ?: tokenProvider?.invoke()
        if (token.isNullOrBlank() || userId.isBlank()) return

        coroutineScope.launch(Dispatchers.IO) {
            val dbHelper = com.loca.app.data.local.OfflineQueueDbHelper.getInstance(context)
            val pending = dbHelper.getPendingItems(userId = userId, limit = 50)
            if (pending.isEmpty()) return@launch

            val localIds = pending.map { it.localId }
            dbHelper.markSyncing(localIds)

            try {
                val itemsArray = org.json.JSONArray()
                for (item in pending) {
                    val itemObj = JSONObject().apply {
                        put("localId", item.localId)
                        put("idempotencyKey", item.idempotencyKey)
                        put("eventType", item.eventType)
                        put("payload", JSONObject(item.payload))
                    }
                    itemsArray.put(itemObj)
                }

                val syncPayload = JSONObject().apply {
                    put("items", itemsArray)
                }

                val body = syncPayload.toString().toRequestBody(JSON_MEDIA_TYPE)
                val request = Request.Builder()
                    .url("${NetworkConfig.apiBaseUrl}/sync")
                    .header("Authorization", "Bearer $token")
                    .post(body)
                    .build()

                val response = httpClient.newCall(request).execute()
                val responseStr = response.body?.string() ?: ""
                response.close()

                if (response.isSuccessful) {
                    val respJson = JSONObject(responseStr)
                    val results = respJson.optJSONArray("results")
                    val ackIds = mutableListOf<String>()
                    if (results != null) {
                        for (i in 0 until results.length()) {
                            val r = results.getJSONObject(i)
                            val status = r.optString("status")
                            val id = r.optString("localId")
                            if (status == "PROCESSED" || status == "ALREADY_PROCESSED") {
                                ackIds.add(id)
                            } else {
                                dbHelper.markError(id)
                            }
                        }
                    }
                    dbHelper.removeAcknowledged(ackIds)
                    if (ackIds.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        LocaApplication.instance.locaPreferences.lastSuccessfulUploadTimestamp = now
                        LocaApplication.instance.locaPreferences.lastTrackingError = ""
                    }
                    Log.i(TAG, "Offline sync complete: ${ackIds.size}/${pending.size} items acknowledged")
                } else {
                    Log.w(TAG, "Offline sync server returned ${response.code}")
                    LocaApplication.instance.locaPreferences.lastTrackingError = "Sync error: HTTP ${response.code}"
                    dbHelper.resetSyncingToPending(localIds)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Offline sync network exception: ${e.message}")
                LocaApplication.instance.locaPreferences.lastTrackingError = e.message ?: "Sync connection error"
                dbHelper.resetSyncingToPending(localIds)
            }
        }
    }

    // --- GENERIC AUTHENTICATED REST API HELPERS WITH AUTO REFRESH ---

    private fun parseErrorMessage(bodyStr: String, statusCode: Int): String {
        return try {
            val json = JSONObject(bodyStr)
            val errObj = json.optJSONObject("error")
            val fromErrorObj = errObj?.optString("message")?.takeIf { it.isNotBlank() }
            val fromTopLevel = json.optString("message").takeIf { it.isNotBlank() }
            val fromErrorStr = json.optString("error").takeIf { it.isNotBlank() }
            fromErrorObj ?: fromTopLevel ?: fromErrorStr ?: "HTTP error $statusCode"
        } catch (_: Exception) {
            if (bodyStr.isNotBlank()) bodyStr.take(120) else "HTTP error $statusCode"
        }
    }

    private fun performTokenRefresh(refreshToken: String): Pair<String, String>? {
        return try {
            val payload = JSONObject().apply {
                put("refreshToken", refreshToken)
            }
            val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
            val refreshUrl = "${NetworkConfig.apiBaseUrl}/auth/refresh"
            val request = Request.Builder()
                .url(refreshUrl)
                .post(requestBody)
                .build()

            val response = httpClient.newCall(request).execute()
            val bodyStr = response.body?.string() ?: ""
            val code = response.code
            response.close()

            if (code == 200) {
                val json = JSONObject(bodyStr)
                val dataObj = json.optJSONObject("data") ?: json
                val newAccess = dataObj.getString("accessToken")
                val newRefresh = dataObj.optString("refreshToken", refreshToken)
                Log.i(TAG, "Access token refreshed successfully via /auth/refresh")
                Pair(newAccess, newRefresh)
            } else {
                Log.w(TAG, "Refresh token request failed with HTTP $code: $bodyStr")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error executing token refresh: ${e.message}")
            null
        }
    }

    private suspend fun executeRequest(
        buildRequest: (token: String?) -> Request,
        isRetry: Boolean = false
    ): Response = withContext(Dispatchers.IO) {
        val currentToken = authToken ?: tokenProvider?.invoke()
        val request = buildRequest(currentToken)
        val response = httpClient.newCall(request).execute()

        val isAuthEndpoint = request.url.encodedPath.contains("/auth/login") ||
                request.url.encodedPath.contains("/auth/register") ||
                request.url.encodedPath.contains("/auth/refresh")

        if (response.code == 401 && !isAuthEndpoint) {
            val bodyStr = response.body?.string() ?: ""
            response.close()

            if (isRetry) {
                Log.w(TAG, "Request failed with 401 after token refresh retry: ${request.url}")
                withContext(Dispatchers.Main) {
                    onAuthExpired?.invoke("Session expired. Please log in again.")
                }
                throw IOException(parseErrorMessage(bodyStr, 401))
            }

            // Single-flight refresh protected by Mutex
            val refreshSuccess = refreshMutex.withLock {
                val latestToken = authToken ?: tokenProvider?.invoke()
                if (!latestToken.isNullOrBlank() && latestToken != currentToken) {
                    // Token was already refreshed by another concurrent flight!
                    Log.d(TAG, "Token already refreshed by concurrent request. Retrying directly.")
                    true
                } else {
                    val rToken = refreshTokenProvider?.invoke()
                    if (rToken.isNullOrBlank()) {
                        Log.w(TAG, "No refresh token available to refresh session.")
                        withContext(Dispatchers.Main) {
                            onAuthExpired?.invoke("Session expired. Please log in again.")
                        }
                        false
                    } else {
                        val refreshed = performTokenRefresh(rToken)
                        if (refreshed != null) {
                            val (newAccess, newRefresh) = refreshed
                            authToken = newAccess
                            onTokenRefreshed?.invoke(newAccess, newRefresh)
                            connectWebSocket()
                            true
                        } else {
                            withContext(Dispatchers.Main) {
                                onAuthExpired?.invoke("Session expired. Please log in again.")
                            }
                            false
                        }
                    }
                }
            }

            if (refreshSuccess) {
                return@withContext executeRequest(buildRequest, isRetry = true)
            } else {
                throw IOException("Access token expired")
            }
        }

        response
    }

    suspend fun apiGet(path: String): JSONObject = withContext(Dispatchers.IO) {
        val url = if (path.startsWith("http")) path else "${NetworkConfig.apiBaseUrl}$path"
        val response = executeRequest({ token ->
            val builder = Request.Builder().url(url).get()
            token?.let { builder.header("Authorization", "Bearer $it") }
            builder.build()
        })

        val bodyStr = response.body?.string() ?: ""
        val code = response.code
        response.close()

        if (!response.isSuccessful) {
            throw IOException(parseErrorMessage(bodyStr, code))
        }

        val json = JSONObject(bodyStr)
        if (json.has("data") && !json.isNull("data")) {
            val dataObj = json.optJSONObject("data")
            if (dataObj != null) return@withContext dataObj
        }
        json
    }

    suspend fun apiPost(path: String, body: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val url = if (path.startsWith("http")) path else "${NetworkConfig.apiBaseUrl}$path"
        val requestBody = body.toString().toRequestBody(JSON_MEDIA_TYPE)
        val response = executeRequest({ token ->
            val builder = Request.Builder().url(url).post(requestBody)
            token?.let { builder.header("Authorization", "Bearer $it") }
            builder.build()
        })

        val bodyStr = response.body?.string() ?: ""
        val code = response.code
        response.close()

        if (!response.isSuccessful) {
            throw IOException(parseErrorMessage(bodyStr, code))
        }

        val json = JSONObject(bodyStr)
        if (json.has("data") && !json.isNull("data")) {
            val dataObj = json.optJSONObject("data")
            if (dataObj != null) return@withContext dataObj
        }
        json
    }

    suspend fun apiPatch(path: String, body: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val url = if (path.startsWith("http")) path else "${NetworkConfig.apiBaseUrl}$path"
        val requestBody = body.toString().toRequestBody(JSON_MEDIA_TYPE)
        val response = executeRequest({ token ->
            val builder = Request.Builder().url(url).patch(requestBody)
            token?.let { builder.header("Authorization", "Bearer $it") }
            builder.build()
        })

        val bodyStr = response.body?.string() ?: ""
        val code = response.code
        response.close()

        if (!response.isSuccessful) {
            throw IOException(parseErrorMessage(bodyStr, code))
        }

        val json = JSONObject(bodyStr)
        if (json.has("data") && !json.isNull("data")) {
            val dataObj = json.optJSONObject("data")
            if (dataObj != null) return@withContext dataObj
        }
        json
    }

    suspend fun apiDelete(path: String): JSONObject = withContext(Dispatchers.IO) {
        val url = if (path.startsWith("http")) path else "${NetworkConfig.apiBaseUrl}$path"
        val response = executeRequest({ token ->
            val builder = Request.Builder().url(url).delete()
            token?.let { builder.header("Authorization", "Bearer $it") }
            builder.build()
        })

        val bodyStr = response.body?.string() ?: ""
        val code = response.code
        response.close()

        if (!response.isSuccessful) {
            throw IOException(parseErrorMessage(bodyStr, code))
        }

        if (bodyStr.isBlank()) {
            JSONObject().put("success", true)
        } else {
            JSONObject(bodyStr)
        }
    }
}
